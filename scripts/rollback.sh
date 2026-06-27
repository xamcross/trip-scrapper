#!/usr/bin/env bash
# =============================================================================
# scripts/rollback.sh — Roll back backend (fly.io) and/or frontend (CF Pages)
#
# Prerequisites:
#   fly.io rollback:
#     - flyctl installed and authenticated  (fly auth login)
#     - FLY_API_TOKEN exported OR fly CLI already authenticated
#
#   Cloudflare Pages rollback:
#     - curl installed
#     - CLOUDFLARE_API_TOKEN exported  (CF API token with Pages:Edit)
#     - CLOUDFLARE_ACCOUNT_ID exported
#     - CF Pages project name set in CF_PAGES_PROJECT below
#
# Usage:
#   chmod +x scripts/rollback.sh
#   ./scripts/rollback.sh            # rolls back both
#   ./scripts/rollback.sh --backend  # fly.io only
#   ./scripts/rollback.sh --frontend # Cloudflare Pages only
#   ./scripts/rollback.sh --list     # print releases/deployments without acting
#
# How it works:
#   BACKEND:
#     `fly releases` lists all image releases for the app.  This script shows
#     the list and re-deploys the second-most-recent release image digest via
#     `fly deploy --image`, which is the standard fly.io rollback path.
#
#   FRONTEND:
#     Cloudflare Pages keeps every build as an immutable deployment.  This
#     script calls the CF REST API to list deployments, identifies the one
#     immediately before the current production deployment, and re-promotes it
#     via the "rollback deployment" endpoint.
# =============================================================================

set -euo pipefail

# ---- Configuration ----------------------------------------------------------
FLY_APP="tripscrapper-api"
CF_PAGES_PROJECT="tripscrapper"   # CF Pages project name (matches --project-name in deploy workflow)

# ---- Argument parsing -------------------------------------------------------
ROLLBACK_BACKEND=true
ROLLBACK_FRONTEND=true
LIST_ONLY=false

for arg in "$@"; do
  case "$arg" in
    --backend)  ROLLBACK_FRONTEND=false ;;
    --frontend) ROLLBACK_BACKEND=false  ;;
    --list)     LIST_ONLY=true          ;;
    --help|-h)
      echo "Usage: $0 [--backend|--frontend|--list]"
      exit 0
      ;;
    *)
      echo "Unknown argument: $arg"
      exit 1
      ;;
  esac
done

# ---- Prerequisite checks ----------------------------------------------------
if $ROLLBACK_BACKEND && ! command -v flyctl &>/dev/null && ! command -v fly &>/dev/null; then
  echo "ERROR: flyctl not found.  Install from https://fly.io/docs/flyctl/install/"
  exit 1
fi
FLY_CMD=$(command -v flyctl 2>/dev/null || command -v fly)

if $ROLLBACK_FRONTEND; then
  if ! command -v curl &>/dev/null; then
    echo "ERROR: curl not found."
    exit 1
  fi
  if [[ -z "${CLOUDFLARE_API_TOKEN:-}" ]]; then
    echo "ERROR: CLOUDFLARE_API_TOKEN is not set."
    exit 1
  fi
  if [[ -z "${CLOUDFLARE_ACCOUNT_ID:-}" ]]; then
    echo "ERROR: CLOUDFLARE_ACCOUNT_ID is not set."
    exit 1
  fi
fi

# =============================================================================
# BACKEND ROLLBACK — fly.io
# =============================================================================
if $ROLLBACK_BACKEND; then
  echo ""
  echo "==> fly.io releases for '$FLY_APP':"
  echo ""
  $FLY_CMD releases --app "$FLY_APP" --json 2>/dev/null \
    | python3 -c "
import json, sys
releases = json.load(sys.stdin)
for i, r in enumerate(releases[:10]):
    marker = '<-- CURRENT' if i == 0 else ('<-- PREVIOUS (rollback target)' if i == 1 else '')
    print(f\"  [{i}] version={r.get('Version')}  image={r.get('ImageRef','?')}  created={r.get('CreatedAt','?')}  {marker}\")
" 2>/dev/null || {
    echo "(python3 not available for pretty-print — raw output:)"
    $FLY_CMD releases --app "$FLY_APP"
  }

  if $LIST_ONLY; then
    echo ""
    echo "(--list mode: no changes made)"
  else
    # Extract the image reference of the previous (second) release.
    PREV_IMAGE=$($FLY_CMD releases --app "$FLY_APP" --json 2>/dev/null \
      | python3 -c "import json,sys; rs=json.load(sys.stdin); print(rs[1]['ImageRef'])" 2>/dev/null || true)

    if [[ -z "$PREV_IMAGE" ]]; then
      echo ""
      echo "ERROR: Could not determine previous image.  Run with --list to inspect"
      echo "  releases, then roll back manually:"
      echo "    fly deploy --image <IMAGE_REF> --app $FLY_APP --ha=false"
      exit 1
    fi

    echo ""
    echo "==> Rolling back to: $PREV_IMAGE"
    $FLY_CMD deploy \
      --image "$PREV_IMAGE" \
      --app "$FLY_APP" \
      --ha=false \
      --config infra/fly/fly.toml \
      --wait-timeout 120
    echo "==> Backend rollback complete."
  fi
fi

# =============================================================================
# FRONTEND ROLLBACK — Cloudflare Pages
# =============================================================================
if $ROLLBACK_FRONTEND; then
  echo ""
  echo "==> Cloudflare Pages deployments for '$CF_PAGES_PROJECT':"
  echo ""

  # Fetch the last 10 deployments (production environment).
  CF_RESPONSE=$(curl -s \
    -H "Authorization: Bearer ${CLOUDFLARE_API_TOKEN}" \
    -H "Content-Type: application/json" \
    "https://api.cloudflare.com/client/v4/accounts/${CLOUDFLARE_ACCOUNT_ID}/pages/projects/${CF_PAGES_PROJECT}/deployments?env=production&per_page=10")

  # Pretty-print the deployments list.
  echo "$CF_RESPONSE" | python3 -c "
import json, sys
resp = json.load(sys.stdin)
if not resp.get('success'):
    print('ERROR from CF API:', resp.get('errors'))
    sys.exit(1)
deploys = resp['result']
for i, d in enumerate(deploys):
    marker = '<-- CURRENT' if i == 0 else ('<-- PREVIOUS (rollback target)' if i == 1 else '')
    print(f\"  [{i}] id={d['id'][:12]}...  created={d.get('created_on','?')[:19]}  {marker}\")
" 2>/dev/null || {
    echo "(python3 not available — raw response:)"
    echo "$CF_RESPONSE"
  }

  if $LIST_ONLY; then
    echo ""
    echo "(--list mode: no changes made)"
  else
    # Extract the deployment ID of the previous (second-most-recent) deployment.
    PREV_DEPLOY_ID=$(echo "$CF_RESPONSE" | python3 -c "
import json, sys
resp = json.load(sys.stdin)
deploys = resp['result']
if len(deploys) < 2:
    print('')
else:
    print(deploys[1]['id'])
" 2>/dev/null || true)

    if [[ -z "$PREV_DEPLOY_ID" ]]; then
      echo ""
      echo "ERROR: Could not determine previous CF Pages deployment."
      echo "  Check the Cloudflare Pages dashboard and re-promote manually:"
      echo "    https://dash.cloudflare.com/<ACCOUNT_ID>/pages/view/${CF_PAGES_PROJECT}"
      exit 1
    fi

    echo ""
    echo "==> Rolling back CF Pages to deployment: $PREV_DEPLOY_ID"

    # Re-promote (rollback) the previous deployment to production.
    # CF API: POST /accounts/{id}/pages/projects/{name}/deployments/{id}/retry
    ROLLBACK_RESP=$(curl -s -X POST \
      -H "Authorization: Bearer ${CLOUDFLARE_API_TOKEN}" \
      -H "Content-Type: application/json" \
      "https://api.cloudflare.com/client/v4/accounts/${CLOUDFLARE_ACCOUNT_ID}/pages/projects/${CF_PAGES_PROJECT}/deployments/${PREV_DEPLOY_ID}/retry")

    echo "$ROLLBACK_RESP" | python3 -c "
import json, sys
resp = json.load(sys.stdin)
if resp.get('success'):
    print('  Rollback triggered successfully.')
    new_id = resp.get('result', {}).get('id', '?')
    print(f'  New deployment id: {new_id}')
else:
    print('  ERROR:', resp.get('errors'))
    sys.exit(1)
" 2>/dev/null || echo "$ROLLBACK_RESP"

    echo "==> Frontend rollback complete."
    echo "    Monitor progress at:"
    echo "    https://dash.cloudflare.com/${CLOUDFLARE_ACCOUNT_ID}/pages/view/${CF_PAGES_PROJECT}"
  fi
fi

echo ""
echo "==> rollback.sh finished."
