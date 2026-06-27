# TripScrapper

Daily aggregator of discounted **weekend "Getaway" deals** from booking.com for 10 major European
destinations, with a public dashboard to browse and filter them by date / price / destination.

> **MVP, minimal cost.** Frontend on Cloudflare Pages (free), backend on fly.io (scale-to-zero,
> ~$0–2/mo), database on MongoDB Atlas M0 (free). The ≤4-hour daily scrape runs on a free GitHub
> Actions runner and writes to Atlas directly, so the backend stays suspended.

## Repository layout

| Path | What |
|---|---|
| `backend/` | Java 25 / Spring Boot 4.1 read API (serves `/api/deals`, `/api/facets`). |
| `scraper/` | Ingestion job (DealSource port + adapters, dedup/upsert, run on the GH runner). |
| `frontend/` | Angular 22 dashboard (static build → Cloudflare Pages). |
| `infra/fly/` | Cheapest fly.io provisioning (`fly.toml` + deploy script). |
| `.github/workflows/` | CI/CD + the daily scrape cron. |
| `scripts/` | Run-it-yourself helper scripts. |
| `docs/` | `API-CONTRACT.md`, runbook, etc. |
| `BACKLOG.md`, `SPRINT-PLAN.md`, `SPIKE-TS-001-data-source.md` | Planning artifacts. |

## Architecture (one picture)

```
 GitHub Actions cron (≤4h, slow)        fly.io (suspended read-API)        Cloudflare
   └ scraper → writes ──► MongoDB Atlas ◄── /api/deals, /api/facets ◄── Pages (Angular) + edge cache
```

## Quickstart (local)

```bash
# Backend (needs JDK 25 + Maven + a MongoDB; see scripts/)
cd backend && ./mvnw spring-boot:run

# Frontend (needs Node 20.19+/22.12+)
cd frontend && npm ci && npm start        # http://localhost:4200

# Scraper (one run, writes to MongoDB)
cd scraper && ./mvnw -q exec:java         # or: npm start  (depending on TS-001 outcome)
```

See `docs/RUNBOOK.md` for deployment and `BACKLOG.md` for the full plan.

## Status

Data-source approach is decided by the **TS-001 feasibility spike** (see `SPIKE-TS-001-data-source.md`).
Until then the scraper ships with a **fixture `DealSource`** so the whole pipeline runs end-to-end.

## Tech versions (current — June 2026)

Angular 22 · Java 25 LTS · Spring Boot 4.1 · MongoDB Atlas M0 · fly.io · Cloudflare Pages.
