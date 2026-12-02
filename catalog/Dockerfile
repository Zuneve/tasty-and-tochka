# syntax=docker/dockerfile:1

# 1. Build the jar. A glibc image is required: Gradle downloads protoc, which does not run on musl (Alpine).
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
# Gradle needs every project from settings.gradle.kts, but only this service's sources:
# changes in ordering do not invalidate the catalog build.
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
COPY app/build.gradle.kts app/
COPY ordering/build.gradle.kts ordering/
COPY contracts contracts
COPY http-common http-common
COPY catalog catalog
RUN --mount=type=cache,id=tasty-gradle,target=/root/.gradle,sharing=locked \
    ./gradlew :catalog:bootJar --no-daemon
# Split the jar into layers: libraries change rarely, the application code changes often.
RUN java -Djarmode=tools -jar catalog/build/libs/catalog.jar extract --layers --destination /extracted

# 2. Build a minimal Java runtime with only the modules the service uses. Alpine JDK, so the runtime targets musl.
FROM eclipse-temurin:21-jdk-alpine AS jre
COPY --from=build /extracted /extracted
RUN mkdir /app && cp -r /extracted/*/. /app \
    && jdeps --ignore-missing-deps --recursive --multi-release 21 --print-module-deps \
        --class-path '/app/lib/*' /app/catalog.jar > /modules.txt \
    && jlink --add-modules "$(cat /modules.txt)" \
        --strip-debug --no-header-files --no-man-pages --compress=zip-6 --output /jre

# 3. Runtime: plain Alpine + runtime + app layers. No JDK, no Gradle, no sources.
FROM alpine:3.22
RUN adduser -D -u 10001 app
COPY --from=jre /jre /opt/java
ENV PATH="/opt/java/bin:${PATH}"
WORKDIR /app
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
USER 10001
EXPOSE 8080 9090
ENTRYPOINT ["java", "-jar", "catalog.jar"]
