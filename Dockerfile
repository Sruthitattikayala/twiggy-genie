
# Stage 1: Build the Spring Boot application
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /app

COPY pom.xml .
COPY src ./src

RUN mvn -B -DskipTests package

# Stage 2: Run the application
FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=build /app/target/*.jar app.jar
COPY data ./data

ENV SERVER_PORT=8080
ENV APP_DATASET_DIR=/app/data
ENV APP_DATASET_IMPORT_ON_STARTUP=true

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
