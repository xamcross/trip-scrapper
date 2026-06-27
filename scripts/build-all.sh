#!/usr/bin/env bash
# =============================================================================
# scripts/build-all.sh — Build backend + frontend from the repo root.
#
# Prerequisites:
#   - Java 25 JDK on PATH  (e.g. brew install --cask temurin@25)
#   - Maven 3.9+ on PATH   (e.g. brew install maven  OR  sdk install maven)
#   - Node.js 22+ on PATH  (e.g. brew install node@22 OR nvm use 22)
#   - npm 10+
#
# Usage:
#   chmod +x scripts/build-all.sh
#   ./scripts/build-all.sh            # build both
#   ./scripts/build-all.sh --backend  # backend only
#   ./scripts/build-all.sh --frontend # frontend only
# =============================================================================

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

# ---- Argument parsing -------------------------------------------------------
BUILD_BACKEND=true
BUILD_FRONTEND=true

for arg in "$@"; do
  case "$arg" in
    --backend)  BUILD_FRONTEND=false ;;
    --frontend) BUILD_BACKEND=false  ;;
    --help|-h)
      echo "Usage: $0 [--backend|--frontend]"
      exit 0
      ;;
    *)
      echo "Unknown argument: $arg"
      exit 1
      ;;
  esac
done

# ---- Prerequisite checks ----------------------------------------------------
check_cmd() {
  if ! command -v "$1" &>/dev/null; then
    echo "ERROR: '$1' not found on PATH. Install it and try again."
    echo "  Java 25:  https://adoptium.net/temurin/releases/?version=25"
    echo "  Maven:    https://maven.apache.org/download.cgi"
    echo "  Node 22:  https://nodejs.org/"
    exit 1
  fi
}

if $BUILD_BACKEND; then
  check_cmd java
  check_cmd mvn
fi
if $BUILD_FRONTEND; then
  check_cmd node
  check_cmd npm
fi

# ---- Build backend ----------------------------------------------------------
if $BUILD_BACKEND; then
  echo ""
  echo "==> Building backend (Maven)..."
  cd "$REPO_ROOT/backend"
  mvn -B clean package -DskipTests
  JAR=$(ls target/*.jar 2>/dev/null | head -1)
  echo "    Built: $JAR"
fi

# ---- Build frontend ---------------------------------------------------------
if $BUILD_FRONTEND; then
  echo ""
  echo "==> Building frontend (Angular)..."
  cd "$REPO_ROOT/frontend"
  npm ci
  npm run build
  echo "    Output: $REPO_ROOT/frontend/dist/"
fi

echo ""
echo "==> Done."
