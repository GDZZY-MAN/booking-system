FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY maven-settings.xml /root/.m2/settings.xml
COPY pom.xml .
RUN mvn -s /root/.m2/settings.xml -B -ntp dependency:go-offline
COPY src src
RUN mvn -s /root/.m2/settings.xml -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-jammy
RUN set -eux; \
    for sources in /etc/apt/sources.list /etc/apt/sources.list.d/*.list /etc/apt/sources.list.d/*.sources; do \
        if [ -f "$sources" ]; then \
            sed -i \
                -e 's#http://archive[.]ubuntu[.]com/ubuntu#https://mirrors.aliyun.com/ubuntu#g' \
                -e 's#https://archive[.]ubuntu[.]com/ubuntu#https://mirrors.aliyun.com/ubuntu#g' \
                -e 's#http://security[.]ubuntu[.]com/ubuntu#https://mirrors.aliyun.com/ubuntu#g' \
                -e 's#https://security[.]ubuntu[.]com/ubuntu#https://mirrors.aliyun.com/ubuntu#g' \
                "$sources"; \
        fi; \
    done; \
    apt-get -o Acquire::Retries=3 -o Acquire::https::Timeout=30 update \
    && apt-get -o Acquire::Retries=3 -o Acquire::https::Timeout=30 install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /app/target/shop-booking-1.0.0.jar /app/app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "/app/app.jar"]
