# 部署与维护

本指南适用于将时宜部署到 Linux 云服务器，以及更新已经运行的实例。本地容器启动与开发环境见 [README](../README.md)。

## 部署前准备

- 安装 Docker Engine、Docker Compose 2.24.4 或更高版本、Git，以及支持目标证书类型的 Certbot。
- 准备固定公网 IP 或域名，在安全组与主机防火墙中允许 80、443 端口。
- 数据库、Java 和 OCR 服务保持在容器网络内，不单独开放公网端口。
- 将源码放在服务器固定目录，以下示例使用 `/home/admin/booking-system`，仓库当前分支为 `main`。
- 复制 `.env.example` 为 `.env`，设置数据库强密码与初始管理员凭据；真实 `.env`、私钥和备份不提交到 Git。
- 为更新过程预留至少 8 GiB 可用磁盘空间，部署脚本会检查这一条件。

在中国内地节点提供服务时，按服务商要求完成适用的备案流程。

## 首次启用 HTTPS

在 `.env` 中配置以下变量，`PUBLIC_HOST` 只填 IP 或域名，不带协议和路径：

```dotenv
PUBLIC_HOST=example.com
ACME_WEBROOT=/var/www/youyue-acme
TLS_CERT_DIR=/etc/letsencrypt
```

HTTPS 配置会读取 `/etc/letsencrypt/live/<PUBLIC_HOST>/fullchain.pem` 和 `privkey.pem`。证书名称须与 `PUBLIC_HOST` 一致；使用其他证书目录时，相应调整宿主机挂载路径并保留这一目录结构。

### 申请证书

先确保宿主机 80 端口未被占用。以下以域名 `example.com` 为例，执行前替换为自己的域名，并确认 DNS 已指向服务器：

```bash
sudo mkdir -p /var/www/youyue-acme
sudo certbot certonly --standalone --cert-name example.com -d example.com
```

如果使用公网 IP，需要 Certbot 5.4 或更高版本以及支持 IP 证书的 ACME 服务。将申请参数换为 `--preferred-profile shortlived --ip-address <公网IP> --cert-name <公网IP>`，不再使用 `-d`。

取得证书后，在项目目录启动：

```bash
docker compose -f compose.yml -f compose.https.yml up -d --build
docker compose -f compose.yml -f compose.https.yml ps
```

HTTPS 覆盖配置将 Web 端口绑定到 80、443，并启用 Secure 会话 Cookie。首次构建会下载 OCR 依赖与模型；低配置服务器建议先在构建环境准备镜像，再通过 GHCR 拉取，避免服务器同时承担构建和业务负载。

### 配置续期

服务启动后，80 端口由 Nginx 接管，后续使用 webroot 验证续期。替换下面的证书名称和项目绝对路径：

```bash
sudo certbot reconfigure --cert-name example.com --webroot -w /var/www/youyue-acme \
  --deploy-hook 'docker compose --project-directory /home/admin/booking-system -f /home/admin/booking-system/compose.yml -f /home/admin/booking-system/compose.https.yml exec -T web nginx -s reload'
sudo certbot renew --dry-run --run-deploy-hooks
```

确认 Certbot 安装提供的定时续期任务已启用。IP 短期证书尤其依赖自动续期；仅申请一次证书不足以保持网站长期可访问。

## 使用预构建镜像更新

`.github/workflows/publish-images.yml` 在 `main` 推送后构建并发布三个应用镜像：

- `ghcr.io/gdzzy-man/booking-system-web:<完整提交SHA>`
- `ghcr.io/gdzzy-man/booking-system-backend:<完整提交SHA>`
- `ghcr.io/gdzzy-man/booking-system-ocr:<完整提交SHA>`

以下按当前仓库配置说明。首次使用时，在 GitHub Packages 中将对应容器包设为 Public，供服务器匿名拉取；私有包需要额外配置有读取权限的镜像仓库登录。

确认目标提交的三个构建任务全部成功，再更新服务器。以下命令不会自动选取最新提交，需明确填写要发布的完整 40 位 SHA：

```bash
cd /home/admin/booking-system
git fetch origin main
REVISION='替换为目标版本的完整40位提交SHA'
sudo env COMPOSE_PARALLEL_LIMIT=1 bash scripts/deploy-server.sh "$PWD" "$REVISION"
```

`COMPOSE_PARALLEL_LIMIT=1` 将 Compose 层面的服务操作限制为顺序执行，降低多个镜像同时拉取带来的压力；单个镜像内部仍可能并行下载多个层。

脚本要求服务器仓库处于 `main` 分支，已跟踪文件无本地修改，且目标版本可以快进合并。遇到历史分叉时先核对分支和差异，不要直接用 `reset --hard` 覆盖服务器改动。

### 后台执行

下载较慢或需要断开终端时，可使用后台方式。先运行 `sudo -v` 验证 sudo，再执行以下命令；不要与前台部署同时运行：

```bash
cd /home/admin/booking-system
git fetch origin main
REVISION='替换为目标版本的完整40位提交SHA'
sudo -v
nohup sudo -n env COMPOSE_PARALLEL_LIMIT=1 bash scripts/deploy-server.sh "$PWD" "$REVISION" \
  > /tmp/youyue-deploy.log 2>&1 < /dev/null &
```

查看进度：

```bash
tail -f /tmp/youyue-deploy.log
```

`Ctrl+C` 只会退出日志查看。部署任务在服务器后台运行，电脑休眠、断网或刷新 Workbench 不会主动中断它。日志出现 `DEPLOY SUCCESS` 才表示脚本验收完成；`DEPLOY FAILED` 或进程退出都需要查看具体错误。

脚本使用部署锁阻止同一项目并行更新。内存较少的服务器应监控可用内存、负载和交换空间，顺序拉取不能替代容量评估。

## 更新过程与验收

更新脚本依次完成：

1. 备份数据库，并为当前应用镜像保留本地回滚标签。
2. 将服务器源码快进到指定版本。
3. 拉取指定 SHA 的预构建镜像，此时旧应用仍运行。
4. 替换 OCR、后端和 Web 容器，等待健康检查。
5. 检查公网 HTTPS、首页、健康接口、CSRF、OCR 就绪状态和最新 Flyway 迁移。

备份和回滚引用保存在 `backups/release-<时间戳>-<进程号>/`。替换应用后若出现错误，脚本尝试恢复旧应用镜像；数据库不会自动回灌，源码也不会自动回退。应用回滚失败或迁移不兼容时，需结合日志与备份人工处理。

脚本通过后，再使用手机流量完成一次学生登录、座位预约、取消预约和组队确认，检查已有数据与分享链接。研讨间按座位预约，不表示整间房独占。

## 备份与恢复验证

在项目目录运行，Docker 需要提权时使用 `sudo`：

```bash
sudo sh scripts/backup.sh
BACKUP='backups/替换为实际备份文件名.dump'
sudo sh scripts/verify-backup.sh "$BACKUP"
```

`backup.sh` 使用 PostgreSQL 自定义格式导出数据库。`verify-backup.sh` 将备份恢复到同一数据库服务中的独立临时库，核对座位预约、小组记录和座位冲突约束，再删除临时库；不会替换业务库。

建议设置每日备份，并将副本保存到独立存储。真正恢复业务时，先恢复到新库，核对记录与约束后再切换连接。保留数据库备份和已验证的回滚镜像，避免清理镜像时失去恢复条件。

## 常用排查

```bash
docker compose -f compose.yml -f compose.https.yml ps
docker compose -f compose.yml -f compose.https.yml logs --tail=100 backend
sudo journalctl -u docker --since "20 minutes ago" --no-pager -n 50
free -h
df -h /
swapon --show
uptime
```

镜像下载长时间没有字节进展时，检查服务器到 GHCR 的连接及 Docker 日志；同时关注内存、磁盘、解压耗时和健康检查超时。不要只依据进度条判断服务故障，也不要反复启动部署或直接重启 Docker。
