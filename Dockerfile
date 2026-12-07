# --- Estágio 1: Build ---
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /build

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

COPY src src
RUN ./mvnw package -DskipTests -B

# --- Estágio 2: Runtime ---
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

ENV SPRING_PROFILES_ACTIVE=docker
ENV HERRCHT_CORS_ALLOWED_ORIGINS=https://herrcht.github.io

RUN addgroup -S herrcht && adduser -S herrcht -G herrcht \
    && mkdir -p /app/docs \
    && chown -R herrcht:herrcht /app

COPY --from=builder /build/target/*.jar app.jar

USER herrcht

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]