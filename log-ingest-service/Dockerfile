# syntax=docker/dockerfile:1.7
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
ENV GRADLE_USER_HOME=/root/.gradle

COPY log-ingest-service/gradlew ./log-ingest-service/gradlew
COPY log-ingest-service/gradle ./log-ingest-service/gradle
COPY log-ingest-service/build.gradle ./log-ingest-service/build.gradle
COPY log-ingest-service/settings.gradle ./log-ingest-service/settings.gradle
COPY log-ingest-service/gradle.properties ./log-ingest-service/gradle.properties

WORKDIR /workspace/log-ingest-service
RUN chmod +x gradlew
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --version --no-daemon
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew dependencies --no-daemon || true

COPY log-ingest-service/src ./src

RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew bootJar --no-daemon \
    && cp "$(find build/libs -maxdepth 1 -name '*.jar' ! -name '*plain.jar' | head -n 1)" /tmp/log-ingest-service.jar

FROM eclipse-temurin:21-jre
WORKDIR /app

COPY --from=build /tmp/log-ingest-service.jar /app/log-ingest-service.jar

ENTRYPOINT ["java", "-jar", "/app/log-ingest-service.jar"]
