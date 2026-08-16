# syntax=docker/dockerfile:1

# ---------- build ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY pom.xml .
COPY src ./src

# The local repository lives in a BuildKit cache mount rather than an image
# layer, so a source change recompiles without re-downloading the dependency
# tree, and none of it is carried into the final image.
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -q package -DskipTests

# Split the fat jar along Spring Boot's layer boundaries. Dependencies change
# rarely and application classes change constantly, so keeping them in separate
# image layers means a code change reships kilobytes rather than the whole
# classpath.
RUN java -Djarmode=tools -jar target/*.jar extract --layers --launcher --destination extracted

# ---------- runtime ----------
FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Nothing here needs root.
RUN addgroup -S spring && adduser -S -G spring spring
USER spring

# Ordered least- to most-frequently changed, matching the layer split above.
COPY --from=build --chown=spring:spring /build/extracted/dependencies/ ./
COPY --from=build --chown=spring:spring /build/extracted/spring-boot-loader/ ./
COPY --from=build --chown=spring:spring /build/extracted/snapshot-dependencies/ ./
COPY --from=build --chown=spring:spring /build/extracted/application/ ./

EXPOSE 8080

# Size the heap from the container's limit, not the host's total memory.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0"

# No profile is baked in: the image is the same artifact everywhere, and
# SPRING_PROFILES_ACTIVE decides. Without an OAuth2 issuer or the dev profile
# it will refuse to start, which is intended.
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
