#!/usr/bin/env bash
# =============================================================================
# github-setup.sh — create the GitHub repo, push the FULL history, set secrets.
# Run on YOUR machine (Git Bash on Windows is fine). Operates on a CLEAN clone
# of the bundle, so it can never disturb any other repo on your disk.
#
# Prereqs:
#   1. GitHub CLI:  https://cli.github.com/   then:  gh auth login
#   2. The full-history bundle next to this script's run dir
#      (default: tripscrapper-latest.bundle).
#   3. Optional — export the secrets you have ready (any subset):
#        export MONGODB_URI=... FLY_API_TOKEN=... \
#               CLOUDFLARE_API_TOKEN=... CLOUDFLARE_ACCOUNT_ID=...
#
# Usage (from the folder that contains the bundle, e.g. C:\Users\xamcr\TripScrapper):
#   bash scripts/github-setup.sh <owner>/<repo>
#   e.g.  bash scripts/github-setup.sh xamcross/tripscrapper
#
# PUBLIC by default: the ~4h daily scrape would exhaust a PRIVATE repo's free
# 2,000 Actions-minutes/month in ~9 days. Use VISIBILITY=--private only with a
# self-hosted runner or a paid plan.
# =============================================================================
set -euo pipefail

REPO_SLUG="${1:?Usage: github-setup.sh <owner>/<repo>}"
BUNDLE="${BUNDLE:-tripscrapper-latest.bundle}"
WORKDIR="${WORKDIR:-tripscrapper-push}"
VISIBILITY="${VISIBILITY:---public}"

command -v git >/dev/null || { echo "ERROR: git not found"; exit 1; }
command -v gh  >/dev/null || { echo "ERROR: GitHub CLI 'gh' not found — https://cli.github.com/"; exit 1; }
gh auth status >/dev/null 2>&1 || { echo "ERROR: run 'gh auth login' first"; exit 1; }
[ -f "$BUNDLE" ] || { echo "ERROR: bundle '$BUNDLE' not found in $(pwd)"; exit 1; }

echo ">> Verifying bundle"
git bundle verify "$BUNDLE"

echo ">> Cloning full history from the bundle into ./$WORKDIR (clean, isolated)"
rm -rf "$WORKDIR"
git clone "$BUNDLE" "$WORKDIR"
cd "$WORKDIR"

echo ">> Creating GitHub repo $REPO_SLUG ($VISIBILITY) and pushing"
# --source=. uses this clone; --push pushes the current branch; sets 'origin'.
gh repo create "$REPO_SLUG" "$VISIBILITY" --source=. --remote=origin --push

echo ">> Registering Actions secrets (only those you've provided)"
set_secret() {  # name value
  if [ -n "${2:-}" ]; then
    printf '%s' "$2" | gh secret set "$1" --repo "$REPO_SLUG" --body - && echo "   set $1"
  else
    echo "   skipped $1 (not provided — set later: gh secret set $1 --repo $REPO_SLUG)"
  fi
}
set_secret MONGODB_URI            "${MONGODB_URI:-}"
set_secret FLY_API_TOKEN          "${FLY_API_TOKEN:-}"
set_secret CLOUDFLARE_API_TOKEN   "${CLOUDFLARE_API_TOKEN:-}"
set_secret CLOUDFLARE_ACCOUNT_ID  "${CLOUDFLARE_ACCOUNT_ID:-}"

cat <<DONE

Done.
  Repo:    https://github.com/$REPO_SLUG
  Clone:   ./$WORKDIR  (working copy with full history; or re-clone from GitHub)
  Next:    the CI workflow runs on this first push — it's the first real backend
           compile, so watch the Actions tab and fix anything it surfaces.
  Secrets needed before deploys/scrape: MONGODB_URI, FLY_API_TOKEN,
           CLOUDFLARE_API_TOKEN, CLOUDFLARE_ACCOUNT_ID (set any you skipped).
DONE
