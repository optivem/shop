# syntax=docker/dockerfile:1.4
FROM eclipse-temurin:25-jdk-alpine@sha256:22edbb1021420ae6e248519d1af07577742314d67d4c60fcbb2e285b7e47fa78 AS build
WORKDIR /app
COPY gradlew .
COPY gradle gradle
COPY build.gradle .
COPY settings.gradle .
COPY src src
COPY config config
# Retry the wrapper's distribution download and bootJar's dependency resolution — a transient
# 429/5xx from the Gradle CDN or Maven Central otherwise kills the build (mirrors
# npm_config_fetch_retries in the TS images).
RUN --mount=type=cache,target=/root/.gradle \
    chmod +x gradlew && \
    for i in 1 2 3; do \
      ./gradlew --version --no-daemon && break; \
      [ "$i" = 3 ] && { echo "Gradle wrapper download failed after 3 attempts"; exit 1; }; \
      echo "Gradle wrapper download failed (attempt $i/3), retrying in 10s..."; sleep 10; \
    done && \
    for i in 1 2 3; do \
      ./gradlew bootJar --no-daemon && break; \
      [ "$i" = 3 ] && { echo "Gradle bootJar failed after 3 attempts"; exit 1; }; \
      echo "Gradle bootJar failed (attempt $i/3), retrying in 10s..."; sleep 10; \
    done

FROM eclipse-temurin:25-jre-alpine@sha256:69c2a26e9894016e274c880fa542956d005b3755f84db765145185e87405bd89
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
COPY --from=build --chown=app:app /app/build/libs/*.jar app.jar
USER app
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=5 \
  CMD wget -qO- http://localhost:8080/livez || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
