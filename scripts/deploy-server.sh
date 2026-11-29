#!/usr/bin/env bash
# Run as root: bash scripts/deploy-server.sh /home/admin/booking-system <full-commit-sha>
set -Eeuo pipefail
umask 077
project=${1:?Project directory required}
revision=${2:?Full commit SHA required}
[[ $EUID == 0 ]] || { echo 'Run this script with sudo.'; exit 1; }
[[ $revision =~ ^[0-9a-f]{40}$ ]] || { echo 'A full commit SHA is required.'; exit 1; }
cd -- "$project"
project=$(pwd -P)
repo_owner=$(stat -c %U .git)
# Preserve repository ownership when the Docker operations run through sudo.
g() { runuser -u "$repo_owner" -- git -c safe.directory="$project" "$@"; }
exec 9>.deploy.lock
flock -n 9 || { echo 'Another deployment is already running.'; exit 1; }
dc() { docker compose -f compose.yml -f compose.https.yml "$@"; }
test -f .env
test "$(g branch --show-current)" = main
g diff --quiet && g diff --cached --quiet || { echo 'Tracked server files have local edits; deployment stopped.'; exit 1; }
g cat-file -e "$revision^{commit}"
dc config --quiet
dc exec -T db pg_isready -U shopbooking -d shopbooking
test "$(df -Pk . | awk 'NR==2 {print $4}')" -ge 8388608 || { echo 'At least 8 GiB of free disk space is required.'; exit 1; }
if [[ -f /swap-youyue ]] && ! swapon --show=NAME --noheadings | grep -Fxq /swap-youyue; then
    swapon /swap-youyue
fi
stamp=$(date -u +%Y%m%dT%H%M%SZ)-$$
release_dir="$project/backups/release-$stamp"
mkdir -p -- "$release_dir"
previous=$(g rev-parse HEAD)
printf '%s\n' "$previous" > "$release_dir/previous-commit"
printf '%s\n' "$revision" > "$release_dir/target-commit"
rollback="$release_dir/rollback.yml"
printf 'services:\n' > "$rollback"
for service in backend web; do
    container=$(dc ps -q "$service")
    test -n "$container"
    old_image=$(docker inspect --format '{{.Image}}' "$container")
    tag="youyue-rollback-$service:$stamp"
    docker tag "$old_image" "$tag"
    printf '  %s:\n    image: "%s"\n' "$service" "$tag" >> "$rollback"
done
had_ocr=$(dc ps -q ocr 2>/dev/null || true)
if [[ -n $had_ocr ]]; then
    old_image=$(docker inspect --format '{{.Image}}' "$had_ocr")
    tag="youyue-rollback-ocr:$stamp"
    docker tag "$old_image" "$tag"
    printf '  ocr:\n    image: "%s"\n' "$tag" >> "$rollback"
fi
switched=0
ocr_started=0
rollback_on_error() {
    code=$?
    trap - ERR
    set +e
    echo "DEPLOY FAILED (exit $code). Backup: $release_dir"
    if (( switched )); then
        # Application rollback only: never overwrite the database with a backup.
        services=(backend web)
        [[ -z $had_ocr ]] || services+=(ocr)
        if docker compose -f compose.yml -f compose.https.yml -f "$rollback" up -d --no-build --pull never --wait --wait-timeout 180 "${services[@]}"; then
            echo 'Previous application images restored; database and new records preserved.'
        else
            echo "ROLLBACK FAILED. Inspect containers and $rollback before continuing."
        fi
    fi
    if (( ocr_started )) && [[ -z $had_ocr ]]; then dc stop ocr; fi
    echo "Source before update: $previous; requested: $revision"
    exit "$code"
}
trap rollback_on_error ERR
echo "[1/5] Backing up database to $release_dir/database.dump"
dc exec -T db pg_dump -U shopbooking -d shopbooking -Fc --no-owner --no-acl > "$release_dir/database.dump.partial"
test -s "$release_dir/database.dump.partial"
dc exec -T db pg_restore -l < "$release_dir/database.dump.partial" > /dev/null
mv -- "$release_dir/database.dump.partial" "$release_dir/database.dump"
echo '[2/5] Updating source to the requested revision'
g merge --ff-only "$revision"
test "$(g rev-parse HEAD)" = "$revision"
dc config --quiet
with_ocr=0
if dc config --services | grep -Fxq ocr; then with_ocr=1; fi
echo '[3/5] Building images sequentially; current website stays running'
images=(maven:3.9-eclipse-temurin-21 eclipse-temurin:21-jre-jammy node:22-alpine nginx:alpine)
(( ! with_ocr )) || images+=(python:3.11-slim)
for image in "${images[@]}"; do
    if ! docker image inspect "$image" > /dev/null 2>&1; then
        timeout 600 docker pull "docker.m.daocloud.io/library/$image"
        docker tag "docker.m.daocloud.io/library/$image" "$image"
    fi
done
timeout 1800 docker compose -f compose.yml -f compose.https.yml build backend
timeout 1200 docker compose -f compose.yml -f compose.https.yml build web
if (( with_ocr )); then
    timeout 2400 docker compose -f compose.yml -f compose.https.yml build --build-arg PIP_INDEX_URL=https://mirrors.aliyun.com/pypi/simple/ ocr
fi
echo '[4/5] Replacing application containers'
switched=1
if (( with_ocr )); then
    ocr_started=1
    dc up -d --no-deps --no-build --pull never --wait --wait-timeout 300 ocr
fi
dc up -d --no-build --pull never --wait --wait-timeout 180 backend web
echo '[5/5] Checking HTTPS, health, CSRF and migrations'
host=$(dc exec -T web printenv PUBLIC_HOST)
[[ $host =~ ^[a-zA-Z0-9.-]+$ ]]
curl --retry 4 --retry-delay 3 --connect-timeout 10 --max-time 30 -fsS -o /dev/null "https://$host/"
curl --connect-timeout 10 --max-time 30 -fsS "https://$host/health" | grep -q '"status":"UP"'
curl --connect-timeout 10 --max-time 30 -fsS -o /dev/null "https://$host/api/v1/auth/csrf"
if (( with_ocr )); then
    dc exec -T ocr python -c 'import json,urllib.request; assert json.load(urllib.request.urlopen("http://127.0.0.1:8091/health", timeout=5))["ready"]'
fi
latest=$(find backend/src/main/resources/db/migration -name 'V*__*.sql' -printf '%f\n' | sort -V | tail -n 1)
version=${latest#V}; version=${version%%__*}
[[ $version =~ ^[0-9]+$ ]]
test "$(dc exec -T db psql -At -U shopbooking -d shopbooking -c "select count(*) from flyway_schema_history where version='$version' and success")" = 1
dc ps
echo "DEPLOY SUCCESS: $revision https://$host/"
echo "Database backup and rollback image references: $release_dir"
