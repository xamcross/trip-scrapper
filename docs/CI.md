# CI/CD — TripScrapper

Short reference for the GitHub Actions workflows, required secrets, deploy order, and common ops tasks.

---

## Workflows

| File | Trigger | What it does |
|---|---|---|
| `ci.yml` | PR + push to `main` | Compile + test backend (Maven / Java 25); build + headless-test frontend (Node 22 / Angular 22); secret scan (gitleaks). Cancels superseded runs. |
| `deploy-backend.yml` | Push to `main` touching `backend/**` or `infra/fly/**` | Builds the Docker image remotely on fly.io and deploys the backend to `tripscrapper-api` with `--ha=false`. |
| `deploy-frontend.yml` | Push to `main` touching `frontend/**` | Runs `npm ci && npm run build`, then deploys the Angular dist to Cloudflare Pages via wrangler-action. MVP URL: `*.pages.dev`. |
| `scrape-daily.yml` | `cron: '0 2 * * *'` (02:00 UTC ≈ 03:00 CET / 04:00 CEST) + `workflow_dispatch` | Builds the backend jar (no tests), runs it with `--spring.profiles.active=scrape`, writes deals directly to MongoDB Atlas. **The fly machine is never woken.** Timeout: 300 min. |

---

## Required GitHub secrets

Set all four with `scripts/set-secrets.sh` or via `gh secret set`.

| Secret | Used by | How to get it |
|---|---|---|
| `MONGODB_URI` | `deploy-backend.yml` (fly staging), `scrape-daily.yml` (runner) | Atlas dashboard → Connect → Drivers. Append `?maxPoolSize=5&minPoolSize=0&maxIdleTimeMS=60000`. |
| `FLY_API_TOKEN` | `deploy-backend.yml` | `fly tokens create deploy --app tripscrapper-api` |
| `CLOUDFLARE_API_TOKEN` | `deploy-frontend.yml` | CF dashboard → My Profile → API Tokens → Create Token → Pages:Edit |
| `CLOUDFLARE_ACCOUNT_ID` | `deploy-frontend.yml` | CF dashboard → any zone → right sidebar, or Account overview URL |

`GITHUB_TOKEN` (auto-provided by Actions) is used only by gitleaks for PR comment access — no manual setup required.

---

## Deploy order

Always deploy in this order to avoid a frontend pointing at a broken API:

```
1. Atlas (provisioned once — see infra/fly/README.md and BACKLOG.md §TS-503)
2. Backend  → deploy-backend.yml  (fly deploy, health-checked)
3. Frontend → deploy-frontend.yml (CF Pages, served from static assets)
```

On a normal push to `main` that touches both `backend/` and `frontend/`, both workflows fire in parallel. This is safe: the frontend only calls the API at runtime in the browser, so a brief window where the new frontend hits the old backend is acceptable for this MVP. If you need strict sequencing, add a `needs: [deploy-backend]` dependency in `deploy-frontend.yml` and combine them into one workflow.

---

## Manual scrape (run now)

**From the GitHub UI:**
1. Actions → "Daily scrape" → Run workflow → Run workflow.

**Locally** (writes to Atlas directly):
```bash
export MONGODB_URI="mongodb+srv://..."
./scripts/scrape-once.sh
```

The run-lock (Mongo `findAndModify` lease — TS-207) prevents a duplicate concurrent fire from double-scraping. If the lock is held, the new JVM exits cleanly.

---

## Rollback

### Backend (fly.io) — redeploy previous image

```bash
# List releases and identify the previous image digest:
./scripts/rollback.sh --list

# Roll back (re-deploys the second-most-recent image):
./scripts/rollback.sh --backend
```

Manual equivalent:
```bash
fly releases --app tripscrapper-api     # find previous ImageRef
fly deploy --image <IMAGE_REF> \
  --app tripscrapper-api \
  --ha=false \
  --config infra/fly/fly.toml
```

### Frontend (Cloudflare Pages) — re-promote previous deployment

```bash
export CLOUDFLARE_API_TOKEN="..."
export CLOUDFLARE_ACCOUNT_ID="..."

# List deployments:
./scripts/rollback.sh --list

# Roll back (re-promotes the previous production deployment):
./scripts/rollback.sh --frontend
```

Manual equivalent via CF API:
```bash
# List deployments
curl -s -H "Authorization: Bearer $CLOUDFLARE_API_TOKEN" \
  "https://api.cloudflare.com/client/v4/accounts/$CLOUDFLARE_ACCOUNT_ID/pages/projects/tripscrapper/deployments?env=production&per_page=5"

# Re-promote a specific deployment (replace DEPLOY_ID)
curl -s -X POST \
  -H "Authorization: Bearer $CLOUDFLARE_API_TOKEN" \
  -H "Content-Type: application/json" \
  "https://api.cloudflare.com/client/v4/accounts/$CLOUDFLARE_ACCOUNT_ID/pages/projects/tripscrapper/deployments/DEPLOY_ID/retry"
```

Or use the Cloudflare Pages dashboard: Deployments tab → click a previous deployment → "Rollback to this deployment".

---

## Cron schedule note (DST)

GitHub Actions cron is UTC. `0 2 * * *` fires at:
- **02:00 UTC = 03:00 CET** (winter, Oct–Mar)
- **02:00 UTC = 04:00 CEST** (summer, Mar–Oct)

The run still lands in the early morning in either season. If exact 03:00 CEST is required in summer, add a second cron entry (`0 1 * * *`) and gate on the month, or use a `workflow_dispatch` with a scheduled external trigger.

---

## Action versions used

Verified against GitHub Marketplace and Docker Hub, June 2026:

| Action | Version | Notes |
|---|---|---|
| `actions/checkout` | `v7` | Latest major. Blocks unsafe fork PR checkouts by default. |
| `actions/setup-java` | `v5` | Latest major (v5.2.0). Supports Temurin 25. |
| `actions/setup-node` | `v4` | Latest stable major. Node 24-compatible runtime. |
| `actions/cache` | `v4` | Latest major. Uses new cache-service v2 API. |
| `gitleaks/gitleaks-action` | `v3` | Latest major. Node 24 runtime; no input/output changes vs v2. |
| `superfly/flyctl-actions/setup-flyctl` | `master` | No versioned major tag; `master` is the official recommended ref per fly.io docs. Consider pinning to a SHA for reproducibility. |
| `cloudflare/wrangler-action` | `v4` | Latest major (released May 2026). Defaults to Wrangler v4. |
| Docker `maven` | `3.9-eclipse-temurin-25` | Verified on Docker Hub June 2026. |
| Docker `eclipse-temurin` | `25-jre-alpine` | Verified on Docker Hub June 2026. Swap to `25-jre-noble` if glibc is required. |
