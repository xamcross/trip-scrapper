#!/usr/bin/env bash
# =============================================================================
# scripts/set-secrets.sh — Set all required secrets for TripScrapper.
#
# Run this ONCE after provisioning Atlas, fly.io, and Cloudflare Pages.
# It sets secrets in two places:
#   1. fly.io  (via `fly secrets set`)
#   2. GitHub  (via `gh secret set`)
#
# Prerequisites:
#   - flyctl installed + authenticated  (fly auth login)
#   - GitHub CLI installed + authenticated  (gh auth login)
#     → Install: https://cli.github.com/
#   - The values below filled in (see comments for where to get each one).
#
# Usage:
#   chmod +x scripts/set-secrets.sh
#   # Fill in the values, then:
#   ./scripts/set-secrets.sh
#
# SECURITY:
#   - Never commit this file with real values.
#   - Run in a terminal session; the values will appear in your shell history
#     unless you prefix the invocation with a space (bash/zsh history trick)
#     or clear history after: `history -c` / `history -w /dev/null`.
#   - Rotate secrets via the same commands — fly and GitHub will overwrite.
# =============================================================================

set -euo pipefail

# ---- Configuration — FILL THESE IN before running --------------------------

# MongoDB Atlas M0 connection string.
# Format: mongodb+srv://USER:PASS@CLUSTER.mongodb.net/tripscrapper?...
# Add pool params to protect the M0 connection limit (max 500 shared):
#   ?retryWrites=true&w=majority&maxPoolSize=5&minPoolSize=0&maxIdleTimeMS=60000
# Get from: Atlas dashboard → Database → Connect → Drivers → Copy URI
MONGODB_URI=""

# fly.io deploy token (least-privilege — NOT your personal token).
# Create with: fly tokens create deploy --app tripscrapper-api
# This is intentionally scoped to deploy-only; don't use `fly auth token`.
FLY_API_TOKEN=""

# Cloudflare API token with "Cloudflare Pages: Edit" permission.
# Create at: https://dash.cloudflare.com/profile/api-tokens
#   → Create Token → Use "Edit Cloudflare Workers" template → scope to Pages
# The token needs: Account > Cloudflare Pages > Edit
CLOUDFLARE_API_TOKEN=""

# Your Cloudflare Account ID.
# Find it: CF Dashboard → any zone → right sidebar "Account ID"
# OR: https://dash.cloudflare.com/ → Overview → Account ID
CLOUDFLARE_ACCOUNT_ID=""

# GitHub repository in "owner/repo" format, e.g. "acme/tripscrapper"
GITHUB_REPO=""

# fly.io app name (must match fly.toml and the deploy workflow)
FLY_APP="tripscrapper-api"

# =============================================================================
# Validation
# =============================================================================

ERRORS=0
require_value() {
  local name="$1" value="$2"
  if [[ -z "$value" ]]; then
    echo "ERROR: $name is empty — fill it in at the top of this script."
    ERRORS=$((ERRORS + 1))
  fi
}

require_value "MONGODB_URI"           "$MONGODB_URI"
require_value "FLY_API_TOKEN"         "$FLY_API_TOKEN"
require_value "CLOUDFLARE_API_TOKEN"  "$CLOUDFLARE_API_TOKEN"
require_value "CLOUDFLARE_ACCOUNT_ID" "$CLOUDFLARE_ACCOUNT_ID"
require_value "GITHUB_REPO"           "$GITHUB_REPO"

if [[ $ERRORS -gt 0 ]]; then
  echo ""
  echo "$ERRORS value(s) missing.  Edit this script and retry."
  exit 1
fi

# ---- Prerequisite checks ----------------------------------------------------
FLY_CMD=$(command -v flyctl 2>/dev/null || command -v fly 2>/dev/null || true)
if [[ -z "$FLY_CMD" ]]; then
  echo "ERROR: flyctl not found.  Install: https://fly.io/docs/flyctl/install/"
  exit 1
fi
if ! command -v gh &>/dev/null; then
  echo "ERROR: GitHub CLI not found.  Install: https://cli.github.com/"
  exit 1
fi

# =============================================================================
# 1. fly.io secrets
#    Only MONGODB_URI needs to live in fly secrets — the fly deploy token is
#    a GitHub secret, not a fly one.
# =============================================================================
echo ""
echo "==> Setting fly.io secrets for app '$FLY_APP'..."

$FLY_CMD secrets set \
  MONGODB_URI="$MONGODB_URI" \
  --app "$FLY_APP" \
  --stage    # --stage: stage the secret; it takes effect on the next deploy
             # Remove --stage to apply immediately (triggers a machine restart).

echo "    MONGODB_URI staged (will apply on next 'fly deploy')."
echo "    To apply now (restarts the machine): fly secrets deploy --app $FLY_APP"

# =============================================================================
# 2. GitHub Actions secrets
#    All four are needed by the CI/CD workflows.
# =============================================================================
echo ""
echo "==> Setting GitHub Actions secrets for repo '$GITHUB_REPO'..."

gh secret set MONGODB_URI           --body "$MONGODB_URI"           --repo "$GITHUB_REPO"
gh secret set FLY_API_TOKEN         --body "$FLY_API_TOKEN"         --repo "$GITHUB_REPO"
gh secret set CLOUDFLARE_API_TOKEN  --body "$CLOUDFLARE_API_TOKEN"  --repo "$GITHUB_REPO"
gh secret set CLOUDFLARE_ACCOUNT_ID --body "$CLOUDFLARE_ACCOUNT_ID" --repo "$GITHUB_REPO"

echo "    Secrets set: MONGODB_URI, FLY_API_TOKEN, CLOUDFLARE_API_TOKEN, CLOUDFLARE_ACCOUNT_ID"

# =============================================================================
# Summary
# =============================================================================
echo ""
echo "==> All secrets configured."
echo ""
echo "    fly.io  : MONGODB_URI staged (run 'fly secrets deploy --app $FLY_APP' to apply)"
echo "    GitHub  : MONGODB_URI, FLY_API_TOKEN, CLOUDFLARE_API_TOKEN, CLOUDFLARE_ACCOUNT_ID"
echo ""
echo "Rotation:"
echo "  - fly:    fly secrets set MONGODB_URI=\"new-value\" --app $FLY_APP"
echo "  - GitHub: gh secret set MONGODB_URI --body \"new-value\" --repo $GITHUB_REPO"
echo ""
echo "Verify fly secrets are set (values are redacted):"
echo "  fly secrets list --app $FLY_APP"
echo ""
echo "Verify GitHub secrets are set:"
echo "  gh secret list --repo $GITHUB_REPO"
