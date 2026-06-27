# TripScrapper — Launch Runbook

End-to-end deploy of the MVP at minimal cost. Order matters: **Database → Backend → Frontend → Scrape cron**.

## 0. Prerequisites
- Accounts: MongoDB Atlas, fly.io, Cloudflare, GitHub (repo pushed).
- Local tools: `flyctl`, `gh` CLI, `node 22`, `JDK 25` + `mvn`, `docker` (optional, for local image test).
- Decide the **TS-001 data source** before enabling the live scrape (until then the `fixture` source runs end-to-end).

## 1. Database — MongoDB Atlas M0 (free)
1. Create a free **M0** cluster in an **EU region** (e.g. Frankfurt) — co-locate with fly `cdg`.
2. Create a DB user + password; allow network access `0.0.0.0/0` (M0 has no static egress; accepted risk).
3. Build the connection string and **append pool caps**:
   `mongodb+srv://USER:PASS@CLUSTER/tripscrapper?retryWrites=true&w=majority&maxPoolSize=5&minPoolSize=0&maxIdleTimeMS=60000`

## 2. Backend — fly.io (scale-to-zero, ~$0–2/mo)
```bash
export MONGODB_URI="mongodb+srv://...as above..."
infra/fly/provision-and-deploy.sh        # creates app, free shared IPv4, sets secret, deploys --ha=false
fly status --app tripscrapper-api          # confirm it SUSPENDS when idle
```
Note the hostname `tripscrapper-api.fly.dev` for the next step.

## 3. Frontend — Cloudflare Pages (free)
1. **Set the API base URL**: edit `frontend/src/environments/environment.ts` → `apiBaseUrl` = your backend origin
   (the Cloudflare-fronted hostname, or `https://tripscrapper-api.fly.dev` directly). *(Review follow-up FU-6.)*
2. Create a Pages project named **`tripscrapper`** (or connect the repo in the CF dashboard).
3. Put the API behind Cloudflare (SSL mode **Full/Strict**, **Always Use HTTPS**) so cached reads don't wake fly.
4. Deploys happen automatically via `.github/workflows/deploy-frontend.yml` on push to `main` (publishes `frontend/dist/frontend/browser`).

## 4. Secrets (fly + GitHub)
```bash
scripts/set-secrets.sh        # guided: FLY_API_TOKEN, MONGODB_URI, CLOUDFLARE_API_TOKEN, CLOUDFLARE_ACCOUNT_ID
```
Use a **deploy-scoped** fly token (`fly tokens create deploy`).

## 5. Scrape cron
- `.github/workflows/scrape-daily.yml` runs daily (02:00 UTC), ≤4h, on the GitHub runner, writing to Atlas. The fly machine is never woken for scraping.
- Manual run: GitHub → Actions → "scrape-daily" → *Run workflow*, or `scripts/scrape-once.sh` locally.
- Public repo recommended (unlimited Actions minutes for a ~4h/day job) or use a self-hosted runner.

## 6. Go-live checklist
- [ ] `fly status` shows the machine **suspended** when idle; `fly ips list` shows a **shared** v4 (no dedicated $ charge).
- [ ] `GET https://<api>/actuator/health` → `{"status":"UP"}` (wakes machine, then re-suspends).
- [ ] `GET https://<api>/api/facets` returns destinations + `lastSuccessfulScrapeAt`.
- [ ] Dashboard loads on `*.pages.dev`, filters by date/price/destination, links out to booking.com.
- [ ] First scrape run completed (Actions green; deals visible).
- [ ] Set a fly **spend alert**; wire a **dead-man's-switch** on Atlas data freshness (no successful ScrapeRun in ~26h) — NOT an HTTP ping to fly (TS-605).
- [ ] Footer attribution/disclaimer present (legal).

## 7. Rollback
```bash
scripts/rollback.sh --backend     # redeploy previous fly release image
scripts/rollback.sh --frontend    # re-promote previous Cloudflare Pages deployment
```
(See review follow-up FU-8 re: the CF Pages rollback endpoint.)

## 8. What to watch
- Daily scrape success + per-destination counts (ScrapeRun); 0-deal or no-run alerts.
- Atlas storage vs the 512 MB M0 cap (TTL prunes deals + ScrapeRun).
- **Getaway Deals is seasonal (ends ~Sep 30 2026)** — see SPIKE-TS-001 §10 for the off-season plan.
