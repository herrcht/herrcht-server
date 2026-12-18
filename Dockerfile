# syntax=docker/dockerfile:1
# --- Estágio 1: Build ---
FROM eclipse-temurin:25-jdk-alpine AS builder
WORKDIR /build

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN --mount=type=secret,id=maven_settings,target=/tmp/settings.xml \
    chmod +x mvnw && ./mvnw -s /tmp/settings.xml dependency:go-offline -B

COPY src src
RUN --mount=type=secret,id=maven_settings,target=/tmp/settings.xml \
    ./mvnw package -DskipTests -B

# --- Estágio 2: Runtime ---
FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

ENV SPRING_PROFILES_ACTIVE=docker
ENV HERRCHT_CORS_ALLOWED_ORIGINS=https://herrcht.fgd-sys.site
ENV HERRCHT_LOG_DIR=./logs
ENV HERRCHT_LOG_FORMAT=text
ENV HERRCHT_PLUGINS_DIR=/app/plugins
ENV HERRCHT_TEMPLATES_DIR=/app/templates
ENV HERRCHT_SWAGGER_ENABLED=false

RUN addgroup -g 1000 herrcht && adduser -D -u 1000 -G herrcht herrcht \
    && mkdir -p /app/docs /app/plugins /app/templates /app/logs \
    && chown -R 1000:1000 /app

COPY --from=builder --chown=1000:1000 /build/target/*.jar app.jar

USER herrcht

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]