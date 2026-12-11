# syntax=docker/dockerfile:1

# ---------- Build stage ----------
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app

# Copy only the pom first so the dependency layer is cached until pom.xml changes.
COPY pom.xml .

# Maven Central sometimes answers 429 to shared CI IPs (GitHub runners).
# Retry the download with a growing pause; fail the build if every attempt fails.
RUN --mount=type=cache,target=/root/.m2 \
    for attempt in 1 2 3 4; do \
      mvn dependency:go-offline -B && break; \
      if [ "$attempt" -eq 4 ]; then \
        echo "Dependency download failed after $attempt attempts"; \
        exit 1; \
      fi; \
      echo "Dependency download failed (attempt $attempt), retrying in $((attempt * 30))s..."; \
      sleep $((attempt * 30)); \
    done

COPY src ./src

# Reuses the same Maven cache; also retried, since plugins may still be fetched here.
RUN --mount=type=cache,target=/root/.m2 \
    for attempt in 1 2 3 4; do \
      mvn clean package -DskipTests -B && break; \
      if [ "$attempt" -eq 4 ]; then \
        echo "Maven package failed after $attempt attempts"; \
        exit 1; \
      fi; \
      echo "Maven package failed (attempt $attempt), retrying in $((attempt * 30))s..."; \
      sleep $((attempt * 30)); \
    done

# ---------- Runtime stage ----------
# Same Java version the project is built and tested with (pom + CI): 21 LTS.
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Run as an unprivileged user.
RUN addgroup -S finpay && adduser -S finpay -G finpay
COPY --from=build --chown=finpay:finpay /app/target/*.jar app.jar
USER finpay

EXPOSE 8080

# Size the heap from the container limit instead of the host's RAM.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

HEALTHCHECK --interval=15s --timeout=5s --start-period=40s --retries=5 \
  CMD wget -qO- "http://localhost:${PORT:-8080}/api/actuator/health" | grep -q '"status":"UP"' || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
