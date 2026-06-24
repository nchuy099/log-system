FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
ENV GRADLE_USER_HOME=/tmp/gradle-home

COPY log-ingest-service/ ./log-ingest-service/

WORKDIR /workspace/log-ingest-service
RUN chmod +x gradlew \
    && ./gradlew bootJar --no-daemon \
    && cp "$(find build/libs -maxdepth 1 -name '*.jar' ! -name '*plain.jar' | head -n 1)" /tmp/log-ingest-service.jar

FROM eclipse-temurin:21-jre
WORKDIR /app

COPY --from=build /tmp/log-ingest-service.jar /app/log-ingest-service.jar

ENTRYPOINT ["java", "-jar", "/app/log-ingest-service.jar"]
