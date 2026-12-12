# Packages the jar that CI built and tested (locally: ./gradlew bootJar); the image never runs Gradle,
# so the image and the tested build cannot drift apart.
FROM eclipse-temurin:25-jre-alpine

# fixed uid/gid, so an orchestrator securityContext can reference the same numbers
RUN addgroup -S -g 10001 app && adduser -S -D -H -u 10001 -G app app

WORKDIR /app
COPY --chown=10001:10001 build/libs/app.jar app.jar
USER 10001:10001

EXPOSE 8080

# used by docker run and compose; Kubernetes and cloud runtimes use their own probes
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=10 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health/readiness || exit 1

# exec form keeps the JVM as PID 1, so SIGTERM reaches it and the graceful shutdown runs
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
