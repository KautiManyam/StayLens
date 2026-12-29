# syntax=docker/dockerfile:1
# Multi-stage build for the StayLens backend.
#   docker compose --profile app up -d --build
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package && cp target/staylens-backend-*.jar /src/app.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 staylens
COPY --from=build /src/app.jar /app/app.jar
USER staylens
EXPOSE 8080
# DB_URL / DB_USER / DB_PASSWORD / OPENAI_API_KEY come from the environment (see application.yml).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
