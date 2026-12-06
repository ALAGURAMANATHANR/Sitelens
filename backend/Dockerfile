# Multi-stage build for the Spring Boot API.
# Build context must be the repository root (see docker-compose.yml) so
# database/migrations/ can be packaged onto the Flyway classpath.
FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /workspace
COPY backend/pom.xml backend/pom.xml
COPY database/migrations database/migrations
WORKDIR /workspace/backend
# Resolve dependencies before copying sources so routine source changes reuse this layer.
RUN mvn -B -ntp -q dependency:go-offline

COPY backend/src ./src
RUN mvn -B -ntp -q -DskipTests package

FROM eclipse-temurin:21-jre-jammy

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --home-dir /app app

WORKDIR /app
COPY --from=build /workspace/backend/target/*.jar /app/app.jar
RUN chown -R app:app /app

USER app
EXPOSE 8081

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD curl -fsS http://127.0.0.1:8081/api/health >/dev/null || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
