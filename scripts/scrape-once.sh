#!/usr/bin/env bash
# =============================================================================
# scripts/scrape-once.sh — Run one scrape cycle locally / on demand.
#
# This is the manual equivalent of the `scrape-daily` GitHub Actions workflow
# (TS-505 / TS-606).  It builds the backend jar (if not already built) and
# runs it with --spring.profiles.active=scrape, writing deals directly to
# MongoDB Atlas.
#
# Prerequisites:
#   - Java 25 JDK on PATH
#   - Maven 3.9+ on PATH
#   - MONGODB_URI exported in the environment (or passed inline):
#       export MONGODB_URI="mongodb+srv://USER:PASS@CLUSTER/tripscrapper?..."
#
# Usage:
#   export MONGODB_URI="mongodb+srv://..."
#   chmod +x scripts/scrape-once.sh
#   ./scripts/scrape-once.sh
#
#   # Or inline (MONGODB_URI is masked from shell history if prefixed with space):
#    MONGODB_URI="mongodb+srv://..." ./scripts/scrape-once.sh
#
# Notes:
# - The run-lock (TS-207) prevents concurrent runs against the same database.
#   If another scrape is already running, this invocation exits cleanly.
# - The scraper is intentionally slow (polite rate limiting — TS-206).
#   Budget up to ~4 hours for a full run.
# =============================================================================

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

# ---- Prerequisite checks ----------------------------------------------------
for cmd in java mvn; do
  if ! command -v "$cmd" &>/dev/null; then
    echo "ERROR: '$cmd' not found. Install Java 25 + Maven 3.9 and retry."
    exit 1
  fi
done

if [[ -z "${MONGODB_URI:-}" ]]; then
  echo "ERROR: MONGODB_URI is not set."
  echo ""
  echo "  export MONGODB_URI=\"mongodb+srv://USER:PASS@CLUSTER/tripscrapper?retryWrites=true&w=majority&maxPoolSize=5&minPoolSize=0&maxIdleTimeMS=60000\""
  echo ""
  echo "  Then re-run this script."
  exit 1
fi

# ---- Build if jar is missing or source is newer -----------------------------
JAR_GLOB="$REPO_ROOT/backend/target/*.jar"
EXISTING_JAR=$(ls $JAR_GLOB 2>/dev/null | head -1 || true)

if [[ -z "$EXISTING_JAR" ]]; then
  echo "==> No jar found — building..."
  cd "$REPO_ROOT/backend"
  mvn -B -q -DskipTests package
  EXISTING_JAR=$(ls target/*.jar | head -1)
else
  echo "==> Using existing jar: $EXISTING_JAR"
  echo "    (Run 'scripts/build-all.sh --backend' to rebuild after source changes.)"
fi

# ---- Run the scraper --------------------------------------------------------
echo ""
echo "==> Starting scrape run..."
echo "    Profile: scrape"
echo "    Target:  Atlas (MONGODB_URI from environment)"
echo "    This run may take up to ~4 hours.  Ctrl-C to abort."
echo ""

java \
  -XX:MaxRAMPercentage=75 \
  -XX:+UseSerialGC \
  -XX:+ExitOnOutOfMemoryError \
  -Djava.security.egd=file:/dev/./urandom \
  -jar "$EXISTING_JAR" \
  --spring.profiles.active=scrape

echo ""
echo "==> Scrape run completed."
