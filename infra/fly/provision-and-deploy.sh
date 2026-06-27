#!/usr/bin/env bash
# ============================================================================
# TripScrapper backend — provision & deploy to fly.io (CHEAPEST config)
# Run this yourself: the assistant can't access your fly.io account.
#
# Prerequisites
#   1. Install flyctl:   https://fly.io/docs/flyctl/install/
#   2. fly auth login
#   3. backend/Dockerfile exists (TS-501)
#   4. Have your MongoDB Atlas connection string ready.
#
# Usage  (from anywhere; the script cd's to the repo root itself)
#   export MONGODB_URI="mongodb+srv://USER:PASS@CLUSTER/tripscrapper?retryWrites=true&w=majority&maxPoolSize=5&minPoolSize=0&maxIdleTimeMS=60000"
#   infra/fly/provision-and-deploy.sh
# ============================================================================
set -euo pipefail

APP_NAME="tripscrapper-api"      # must match fly.toml `app`

# --- guards ----------------------------------------------------------------
command -v fly >/dev/null 2>&1 || {
  echo "ERROR: flyctl not found. Install: https://fly.io/docs/flyctl/install/" >&2; exit 1; }
: "${MONGODB_URI:?ERROR: set MONGODB_URI first (export MONGODB_URI=...)}"

# Run from the repo root so the Docker build context includes backend/ + sources.
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
cd "$REPO_ROOT"
echo ">> Repo root / build context: $REPO_ROOT"

# --- 1) create the app (no deploy yet) -------------------------------------
if ! fly status --app "$APP_NAME" >/dev/null 2>&1; then
  echo ">> Creating app $APP_NAME"
  fly apps create "$APP_NAME"
else
  echo ">> App $APP_NAME already exists"
fi

# --- 2) COST GUARD: shared IPv4 (free); never a dedicated v4 (~\$2/mo) ------
# A shared IPv4 + dedicated IPv6 are free and are all we need behind Cloudflare.
echo ">> Ensuring free shared IPv4 + IPv6"
fly ips allocate-v6 --app "$APP_NAME"            2>/dev/null || true
fly ips allocate-v4 --shared --app "$APP_NAME"   2>/dev/null || true
# If a dedicated v4 was ever allocated, release it to stop the charge:
#   fly ips list --app "$APP_NAME"
#   fly ips release <DEDICATED_V4> --app "$APP_NAME"

# --- 3) secret, STAGED so it applies on the next deploy (no extra restart) --
echo ">> Staging MONGODB_URI secret"
fly secrets set MONGODB_URI="$MONGODB_URI" --app "$APP_NAME" --stage

# --- 4) deploy: SINGLE machine, explicit Dockerfile, cheapest fly.toml ------
echo ">> Deploying (single machine, scale-to-zero)"
fly deploy --app "$APP_NAME" \
  --config infra/fly/fly.toml \
  --dockerfile backend/Dockerfile \
  --ha=false                       # one machine, no standby clone (cheapest)

# --- 5) verify -------------------------------------------------------------
cat <<EOF

Done.
  • Verify it scales to zero after a few idle minutes:
        fly status --app $APP_NAME      # STATE should become 'suspended' (or 'stopped')
  • Confirm you are NOT paying for a dedicated IPv4:
        fly ips list --app $APP_NAME    # the v4 should be 'shared'
  • Cloudflare origin hostname (set CF SSL to Full/Strict, point cache here):
        $APP_NAME.fly.dev
EOF
