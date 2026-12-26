# The image of customer-service: a jar that is already built, on a Java 17 runtime.
#   ./gradlew bootJar && docker build -t oms/customer-service:local .
# The jar is built outside, so no GitHub Packages token gets near an image and a local build uses ../oms-core (ADR 0005).
# No profile is active by default. The jar carries local defaults for the database: they are used silently when not set. The others stop the start.
# A real environment must set (and pin a fuller tag than 17-jre):
#   DB_URL, DB_USER, DB_PASSWORD
#   OMS_SECURITY_ISSUER_URI, OMS_SECURITY_JWK_SET_URI

FROM eclipse-temurin:17-jre AS layers
WORKDIR /work
# Fails when more than one jar is there (an old version): run ./gradlew clean bootJar.
COPY build/libs/*.jar app.jar
RUN java -Djarmode=layertools -jar app.jar extract

FROM eclipse-temurin:17-jre
RUN useradd --system --uid 10001 --no-create-home app
WORKDIR /app
# From the layer that changes least to the one that changes with every build.
COPY --from=layers /work/dependencies/ ./
COPY --from=layers /work/spring-boot-loader/ ./
COPY --from=layers /work/snapshot-dependencies/ ./
COPY --from=layers /work/application/ ./
USER 10001
# The heap follows the container's memory limit; the rest is for threads, classes and buffers.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError"
# 8098 API; 9098 actuator, never on a public network.
EXPOSE 8098 9098
# Exec form: java gets the stop signal itself.
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
