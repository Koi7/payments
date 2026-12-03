# syntax=docker/dockerfile:1

# Этап сборки: Java 11 + Maven 3.9
FROM maven:3.9-eclipse-temurin-11 AS build
WORKDIR /workspace

COPY pom.xml ./
RUN mvn -B -q -DskipTests dependency:go-offline

COPY src ./src
RUN mvn -B -q -DskipTests package

# Этап выполнения: только Temurin 11 JRE
FROM eclipse-temurin:11-jre

RUN useradd --system --create-home --uid 10001 appuser
WORKDIR /app

COPY --from=build /workspace/target/banking-user-service.jar app.jar

USER appuser
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
