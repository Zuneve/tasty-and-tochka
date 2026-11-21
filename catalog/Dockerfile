# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,id=tasty-gradle,target=/root/.gradle,sharing=locked ./gradlew :catalog:bootJar --no-daemon

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D -u 10001 app
WORKDIR /app
COPY --from=build /workspace/catalog/build/libs/catalog.jar app.jar
USER 10001
EXPOSE 8080 9090
ENTRYPOINT ["java", "-jar", "app.jar"]
