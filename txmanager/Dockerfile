FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
# Download dependencies first (layer cache)
RUN mvn dependency:go-offline -q
COPY src ./src
RUN mvn package -q -DskipTests

# ── Runtime image ────────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN mkdir -p /var/lib/narayana/ObjectStore

COPY --from=build /app/target/txmanager-1.0.0-jar-with-dependencies.jar txmanager.jar

ENV NARAYANA_OBJECT_STORE_DIR=/var/lib/narayana/ObjectStore \
    RECOVERY_PERIOD_SECONDS=120 \
    RECOVERY_BACKOFF_PERIOD_SECONDS=10 \
    DB_SERVER=db \
    DB_PORT=5432 \
    DB_NAME=txdemo \
    DB_USER=txuser \
    DB_PASSWORD=txpass \
    BROKER_URL=tcp://broker:61616 \
    BROKER_USER=admin \
    BROKER_PASSWORD=admin

EXPOSE 4712

ENTRYPOINT ["java", "-jar", "txmanager.jar"]
