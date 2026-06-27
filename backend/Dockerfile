# =============================================================================
# TripScrapper — backend Dockerfile
# Multi-stage build.  Build context = repo root (set in fly.toml / CI).
#
# Stage 1 (builder): maven:3.9-eclipse-temurin-25 (verified on Docker Hub,
#   tag exists as of June 2026).  Compiles the jar.
# Stage 2 (runtime): eclipse-temurin:25-jre-alpine — smallest verifiable
#   official JRE-25 image (confirmed on Docker Hub June 2026).
#   NOTE: if your platform requires glibc (e.g. some native Mongo drivers),
#   swap to eclipse-temurin:25-jre-noble instead; the build is otherwise
#   identical.
#
# Build (from repo root):
#   docker build -f backend/Dockerfile -t tripscrapper-api:local .
# =============================================================================

# ---------------------------------------------------------------------------
# Stage 1 — build
# ---------------------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-25 AS builder

WORKDIR /build

# Copy only the POM first so Maven dependency layer is cached independently
# of source changes.
COPY backend/pom.xml ./pom.xml

# Pre-download dependencies (layer cached as long as pom.xml doesn't change).
# -B = batch/non-interactive; -q = quiet; dependency:go-offline tolerates
# multi-module poms that don't have a parent yet.
RUN mvn -B -q dependency:go-offline || true

# Now copy the rest of backend source and build.
COPY backend/src ./src

RUN mvn -B -q -DskipTests package

# ---------------------------------------------------------------------------
# Stage 2 — runtime
# ---------------------------------------------------------------------------
FROM eclipse-temurin:25-jre-alpine AS runtime

# Non-root user — principle of least privilege.
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

WORKDIR /app

# Copy the fat jar produced by the builder stage.
COPY --from=builder /build/target/*.jar app.jar

# Ownership: only appuser needs to read the jar; nothing needs to write here.
RUN chown appuser:appgroup app.jar

USER appuser

EXPOSE 8080

# JVM flags:
#   -XX:MaxRAMPercentage=75    — inside the container, use most of the cgroup
#                                limit (fly.toml pins to 512 MB).
#   -XX:+UseSerialGC           — lowest overhead for a small, low-concurrency
#                                API (virtual threads don't need G1 stop-the-
#                                world tuning at this scale).
#   -XX:+ExitOnOutOfMemoryError — crash fast rather than limp; fly will restart.
#   -Djava.security.egd=...    — faster SecureRandom on Linux (Tomcat/TLS).
ENTRYPOINT ["java", \
  "-XX:MaxRAMPercentage=75", \
  "-XX:+UseSerialGC", \
  "-XX:+ExitOnOutOfMemoryError", \
  "-Djava.security.egd=file:/dev/./urandom", \
  "-jar", "app.jar"]
