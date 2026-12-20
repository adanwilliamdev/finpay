# syntax=docker/dockerfile:1

# ---------- Build stage ----------
# Base images are pinned by digest (reproducible builds); Dependabot bumps tag and digest together.
FROM maven:3-eclipse-temurin-21@sha256:cb4a3b073836d89b4d9d5589abac7d3d4bf1fc68fb748a8aae5c5b31ae877f9c AS build
WORKDIR /app

# Maven Central rate-limits shared CI IPs (HTTP 429), sometimes for minutes at a time.
# Artifacts are fetched from this mirror first and from Maven Central only as a fallback.
# Override with: --build-arg MAVEN_MIRROR_URL=https://your-proxy/maven2
ARG MAVEN_MIRROR_URL=https://maven-central.storage-download.googleapis.com/maven2

RUN printf '%s\n' '<settings><mirrors><mirror><id>central-mirror</id><mirrorOf>central</mirrorOf><url>'"$MAVEN_MIRROR_URL"'</url></mirror></mirrors></settings>' > /root/mirror-settings.xml

# Runs mvn against the mirror, then against Maven Central, repeated up to 3 rounds with a growing pause.
COPY --chmod=755 <<'EOF' /usr/local/bin/mvn-retry
#!/bin/sh
for attempt in 1 2 3; do
  echo ">>> mvn $* (attempt $attempt, mirror)"
  mvn -B -s /root/mirror-settings.xml "$@" && exit 0
  echo ">>> mvn $* (attempt $attempt, Maven Central)"
  mvn -B "$@" && exit 0
  if [ "$attempt" -lt 3 ]; then
    echo ">>> failed, retrying in $((attempt * 20))s..."
    sleep $((attempt * 20))
  fi
done
echo ">>> mvn $* failed after 3 rounds"
exit 1
EOF

# Copy only the pom first so the dependency layer is cached until pom.xml changes.
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn-retry dependency:go-offline

COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn-retry clean package -DskipTests

# ---------- Runtime stage ----------
# Same Java version the project is built and tested with (pom + CI): 21 LTS.
FROM eclipse-temurin:21-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70
WORKDIR /app

# Pull in Alpine security fixes published after the base image was built
# (busybox, openssl, sqlite-libs flagged by Trivy).
RUN apk upgrade --no-cache

# Run as an unprivileged user.
RUN addgroup -S finpay && adduser -S finpay -G finpay
COPY --from=build --chown=finpay:finpay /app/target/*.jar app.jar
USER finpay

EXPOSE 8080

# Size the heap from the container limit instead of the host's RAM.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

# One JSON object per log line (with correlationId / userId), for log collectors. Spring Boot reads this as
# logging.structured.format.console; use "ecs" for Elastic Common Schema. Local runs keep plain-text logs.
ENV LOGGING_STRUCTURED_FORMAT_CONSOLE=logstash

HEALTHCHECK --interval=15s --timeout=5s --start-period=40s --retries=5 \
  CMD wget -qO- "http://localhost:${PORT:-8080}/api/actuator/health" | grep -q '"status":"UP"' || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
