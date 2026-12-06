FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN ./gradlew --no-daemon --quiet dependencies > /dev/null
COPY src/main src/main
RUN ./gradlew --no-daemon --quiet bootJar

FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 --no-create-home lume
WORKDIR /app
COPY --from=build /src/build/libs/lume-api.jar lume-api.jar
USER 10001
ARG REVISION
ENV SENTRY_RELEASE=$REVISION \
    LOGGING_STRUCTURED_FORMAT_CONSOLE=logstash
EXPOSE 8080 8081
ENTRYPOINT ["java", "-jar", "/app/lume-api.jar"]
