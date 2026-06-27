# TripScrapper — MVP Delivery Backlog

**Product:** Daily booking.com "Getaway" deal aggregator + public dashboard
**Document owner:** Delivery Manager
**Version:** 1.2 (reviewed + client answers + 4h-job fly provisioning)
**Date:** 2026-06-27
**Status:** Reviewed by 3 role sub-agents (Business Analyst, Backend/Architecture Lead, DevOps/QA); feedback incorporated — see §13. Client decisions folded in: **no affiliate account** (API path closed for MVP → scraping), **`*.pages.dev`** URL (no custom domain), agent team of 8. **4-hour scrape runs off-machine on the runner → fly is a suspended read-API (~$0–2/mo); provisioning in `infra/fly/`.** Dated sprint plan: see `SPRINT-PLAN.md`.

---

## 1. Product summary

TripScrapper runs once a day, queries booking.com for **weekend (Fri–Sun) "Getaway" deals** across **10 major European destinations**, keeps **only discounted offers**, and stores their links + metadata in MongoDB. A public Angular dashboard lets anyone browse and filter those deals by **date, price, and destination**.

The MVP must be **fully functional** (the end-to-end flow works), **minimal scale/cost** (single small machine, free tiers where possible), and **easy to extend** with new deal categories (e.g. mobile-only deals), trip lengths (e.g. week-long trips), and destinations.

---

## 2. MVP scope

**In scope**

- Daily automated ingestion of discounted weekend Getaway deals for 10 destinations.
- Deduplicated persistence of deals with a working link back to booking.com.
- Public REST API to list/filter deals.
- Public Angular dashboard (no login) with date / price / destination filters.
- Minimal-cost deployment: Cloudflare Pages (frontend), fly.io (backend), MongoDB Atlas M0 (database).
- Failure detection (scrape-run logging, drift canary, dead-man's-switch) and a launch runbook.

**Out of scope (designed-for, built later)**

- User accounts, saved searches, favourites.
- Email / push deal alerts (architecture leaves a clean seam — TS-209).
- Mobile-only deals, week-long / multi-night trips, non-European destinations.
- Price-history charts, analytics dashboards, affiliate-revenue tracking.
- Native mobile apps.

**Default assumptions (override if you disagree)**

- **10 destinations:** Paris, Rome, Barcelona, Amsterdam, Prague, Vienna, Lisbon, Berlin, Venice, Budapest.
- **"Weekend"** = check-in Friday, check-out Sunday (2 nights), rolling next ~8 weekends.
- **"Discounted"** = booking.com shows a price reduction AND `discountPct ≥ a configurable threshold` (default 10%), with a computed baseline as fallback (TS-003). Whether "0 discounted deals today" is normal or an incident is defined there.
- **Currency & locale:** scrape pinned to a fixed locale/currency (**EUR**); all stored prices normalized to **EUR, total stay, integer minor units (cents)**, tax/fee inclusivity asserted (TS-210).
- **Canonical timezone:** **Europe/Brussels** governs the daily run time, weekend-window generation, "check-in passed", and the UI's notion of "today".

---

## 3. Target architecture & stack (verified current — June 2026)

| Layer | Choice | Version (current) | Why / cost |
|---|---|---|---|
| Frontend | Angular (standalone, zoneless, Signals) | **22.x** | Latest stable (Jun 2026), LTS path to 2028. Builds to static assets. |
| Frontend host | Cloudflare Pages | — | Free tier: unlimited bandwidth, 500 builds/mo, auto-deploy from GitHub. **$0**. |
| API edge cache | Cloudflare (in front of `/api`) | — | Caches public read responses at the edge so the backend can stay asleep. **$0**. |
| Backend | Java + Spring Boot | **Java 25 LTS**, **Spring Boot 4.1.x** | Both current. SB 4.1 supports Java 17–26; Java 25 is the newest LTS. Use virtual threads + `RestClient` (not `RestTemplate`). |
| Backend host | fly.io (1× shared-cpu-1x, 512 MB, **scale-to-zero via `suspend`**, single machine, **shared IPv4**, single EU region near Atlas) | — | No free tier for new accounts; **~$0–2/mo** — the machine is suspended whenever idle and the 4h scrape runs off-machine. Provisioned in `infra/fly/`. |
| Database | MongoDB Atlas **M0** (EU region) | — | Free forever, 512 MB, shared. **$0** (upgrade path: Flex $8–30/mo). |
| Scraper runtime | **Decided in E0 (TS-001).** The **≤4-hour** scrape runs on the **GitHub Actions runner** (free, ≤6h job limit) and **writes to Atlas directly**; the fly machine is API-only and never woken for scraping. In-backend Playwright is *not* viable on 512 MB. | — | Keeps the backend tiny + suspended; the long job lives on a free runner. |
| Scheduler | External cron (GitHub Actions, free) **runs the ≤4h scrape job on the runner → writes to Atlas** | — | No fly wake needed for ingestion. **$0**. |
| CI/CD | GitHub Actions (assume public repo, or budget 2000 private min/mo) | — | Build, test, deploy FE + BE; secret scanning. |

**Why an external cron instead of Spring `@Scheduled`:** a suspended fly machine isn't running at 03:00, so an in-process scheduler wouldn't fire. A free GitHub Actions cron drives the daily run. Because the job may take **up to ~4 hours** (deliberately slow to dodge rate-based anti-bot), it runs **on the runner** and writes straight to Atlas — keeping the fly machine suspended throughout. (A long job on the fly machine would keep it awake ~4h/day and dominate the bill, so it is explicitly kept off-machine — see `infra/fly/README.md`.)

---

## 4. Cost model (steady-state MVP)

| Item | Monthly |
|---|---|
| Cloudflare Pages + edge cache | $0 |
| MongoDB Atlas M0 | $0 |
| GitHub (repo + Actions CI + cron + scrape worker) | $0 (public repo) |
| fly.io backend (512 MB, **suspended/scale-to-zero**, shared IPv4) | ~$0–2 |
| Custom domain | $0 — MVP uses the free `*.pages.dev` URL |
| **Total** | **≈ $0–3 / month** |

**Cost guardrails (so "minimal" stays minimal):**

- Assert `auto_stop_machines="suspend"` + `min_machines_running=0` + **shared IPv4** + single machine (`--ha=false`) in `fly.toml`, and set a fly **spend alert** — a wedged machine that fails to suspend is the main overrun risk (TS-502; provisioned in `infra/fly/`).
- TTL/prune **both** expired deals **and** old `ScrapeRun` docs/indexes so M0 never silently hits 512 MB (TS-208).
- Keep scraping on the free GitHub runner; private-repo Actions minutes (2000/mo) are the other watch-item.
- GraalVM native image is **not** a free lever here — it conflicts with Playwright and reflection-heavy Mongo mapping. Drop from consideration unless E0 picks the pure-API path.

---

## 5. Key risks & decisions

| # | Risk / decision | Mitigation (where in backlog) |
|---|---|---|
| R1 | **booking.com prohibits scraping in its ToS and actively blocks bots.** Selectors also drift. | **E0 gate (TS-001/002)** decides scrape vs official affiliate/Demand API before any build. If scraping: headless browser on the free runner, polite rate limits, retries/backoff, a thin swappable extraction layer, **and a drift canary (TS-211)** that alerts before the daily run silently returns 0 deals. |
| R2 | **No booking.com affiliate/partner account is held**, so the official affiliate/Demand API is effectively unavailable for the MVP (and may not expose "Getaway" discount detail anyway). | E0 (TS-001) therefore targets **scraping on the free GitHub runner** as the primary path; it separately notes whether pursuing a partner account is worthwhile post-MVP (compliance + affiliate revenue). |
| R3 | Atlas M0 = 512 MB, no backups, no static IP. | Small volume; integer-cents storage; expire deals + prune ScrapeRun (TS-208). Network access is `0.0.0.0/0` + strong creds (accepted risk, TS-503). Document Flex upgrade trigger. |
| R4 | fly.io has no free tier for new accounts; an un-stopped machine bills 24/7. | Auto-stop + external cron; `auto_stop` asserted in config; spend alert (TS-502). |
| R5 | Legal exposure of republishing third-party deal data. | ToS/attribution review (TS-002); **link out** to booking.com, never re-host content; footer disclaimer (TS-407). |
| R6 | **Cold start of the read API** — only affects a cache-missed dashboard read, since the scrape now runs off-machine on the runner. | `suspend` (sub-second resume) + Cloudflare edge cache absorb it. The daily scrape never touches the fly machine, so it can't be falsely failed by a cold start (TS-505). |
| R7 | Anti-bot escalation / silent breakage of ingestion. | Drift canary (TS-211); per-profile "0 deals" alert + **dead-man's-switch** that fires if no successful run in ~26h (TS-605); manual-run script (TS-606). |
| R8 | Concurrent/duplicate cron fires; best-effort GH cron may skip. | Mongo-based **run lock** (lease via `findAndModify`), idempotent trigger, dead-man's-switch as backstop (TS-207/TS-605). |

**Decision gate:** E0 must close with a written one-pager choosing the data source **and** the scraper runtime location (runner vs backend). No ingestion work (E2) starts until that gate passes.

---

## 6. Extensibility principles (first-class requirement)

The MVP is built so the listed future features are **config/enum additions, not rewrites**:

1. **`SearchProfile` abstraction.** A profile = `{destination, stayPattern, category, channel}`. The daily run iterates over *enabled* profiles. Adding **week-long trips** = new `stayPattern=WEEK_LONG`; **mobile-only deals** = new `channel=MOBILE`; a **destination** = one new profile row. No scheduler code change.
2. **Enum-driven taxonomy, stored as strings.** `category`, `stayPattern`, `channel` are open enums persisted as strings — new values need no migration.
3. **Generic filter contract.** The API filters on `dateFrom/dateTo`, `priceMin/priceMax`, `destinationId`, `category`, `stayPattern` — new categories surface automatically.
4. **Facet-driven frontend.** Filter controls render from facets returned by the API, so a new category/destination appears in the UI with zero frontend change.
5. **Swappable ingestion port.** `DealSource` interface abstracts acquisition; an API source or a new site drops in without touching persistence or the API.
6. **Notification seam.** Persisting a *new* deal (correctly keyed — see §7) emits a domain event (initially no-op). Email/push alerts later subscribe to it with no rework of ingestion.

These are encoded as acceptance criteria in E1/E2/E3/E4, not left as aspiration.

---

## 7. Initial data model

- **Destination** `{ _id, name, country, bookingDestId, slug, enabled }`
- **SearchProfile** `{ _id, destinationId, stayPattern, category, channel, enabled }`
- **Deal** `{ _id, dedupKey, destinationId, category, stayPattern, channel, checkIn, checkOut, nights, propertyName, priceCents:long, originalPriceCents:long, discountPct, currency:"EUR", bookingUrl, scrapedAt, firstSeenAt, lastSeenAt, checkoutDate, staleAfter }`
- **ScrapeRun** `{ _id, startedAt, finishedAt, status, profilesRun, dealsFound, dealsNew, perProfileCounts, errors[], expiresAt(TTL) }`

**Keying & money (review-driven):**

- **`dedupKey` excludes price** — `dedupKey = hash(destinationId + propertyName + checkIn + checkOut + stayPattern + channel)`. Unique index. Upsert with `$set` (`priceCents`, `lastSeenAt`, `scrapedAt`), `$setOnInsert` (`firstSeenAt`). This prevents a 1-cent price change from creating a duplicate and from re-firing the new-deal event.
- **Money is integer minor units** (`priceCents`), never floating-point; single `currency` (EUR) normalized at scrape time.
- **Indexes:** compound index matching the real query shape, e.g. `{destinationId:1, checkIn:1, priceCents:1}` (Mongo uses one index per query), plus unique `dedupKey`.
- **Freshness vs expiry are separate:** a `lastSeenAt`-based **staleness** sweep (deal not seen for N days → hide/remove) is distinct from **expiry** when `checkoutDate < today`. M0's TTL monitor is eventual (~60s) and counts deleted docs until compaction — verify, don't assume (TS-208).

---

## 8. Epics & stories

Priorities: **P0** = required for MVP launch · **P1** = strongly wanted · **P2** = nice-to-have.
Estimates in **story points** (Fibonacci). IDs are stable for tracker import.

### EPIC 0 — Discovery & Foundations *(gate before build)*

| ID | Story | Pri | Pts | Acceptance criteria |
|---|---|---|---|---|
| TS-001 | **Data-source + scraper-runtime feasibility spike** | P0 | 5 | Time-boxed (≤3 days). Primary path is scraping (no affiliate account held). Tests (a) can we reliably extract discounted weekend Getaway deals via headless browser, (b) confirm the scraper runs on the free GH runner vs backend, (c) note whether a partner account is worth pursuing post-MVP. Output: one-page recommendation with a working proof snippet. |
| TS-002 | **ToS & legal/attribution review** | P0 | 2 | Document booking.com ToS constraints, decide link-out-only (no content re-hosting), define attribution + footer disclaimer. Sign-off recorded; gates TS-402/407 wording. |
| TS-003 | **Define "Getaway" + "discounted" + threshold + "0-deal" policy** | P0 | 3 | Concrete, testable signals for Getaway and discount; a **numeric threshold** (default `discountPct ≥ 10%`) and a computed baseline fallback (e.g. rolling median / lowest-seen); decide whether "0 discounted deals for a destination" is normal or an incident. Captured as fixtures. |
| TS-004 | **Confirm 10 destinations + booking IDs (+ validation)** | P0 | 2 | Final list with booking.com destination identifiers as seed data; a check that flags an invalid/changed `bookingDestId`. |
| TS-005 | **Repo, monorepo layout & CI skeleton** | P0 | 3 | One GitHub repo: `/frontend`, `/backend`, `/scraper`, `/infra`, `/scripts`. CI runs lint+build+secret-scan (gitleaks) on PR. Branch protection on. README quickstart. |
| TS-006 | **Domain & data-model design sign-off** | P0 | 2 | §7 model reviewed by backend lead; `dedupKey` (price-excluded), integer-cents money, compound index, separate staleness/expiry, ScrapeRun retention all agreed and documented. |

### EPIC 1 — Backend foundation (Spring Boot + MongoDB)

| ID | Story | Pri | Pts | Acceptance criteria |
|---|---|---|---|---|
| TS-101 | **Scaffold Spring Boot 4.1 / Java 25 service** | P0 | 3 | Boots locally; liveness+readiness split under `/actuator/health`; virtual threads enabled; no deprecated starters; versions pinned + current. |
| TS-102 | **Connect MongoDB Atlas (Spring Data MongoDB)** | P0 | 3 | Connects to M0 via env-var URI; entities mapped; integration test uses Testcontainers-Mongo (Docker assumed in CI; flapdoodle embedded as lighter fallback) and passes. |
| TS-103 | **Domain entities + repositories + indexes** | P0 | 3 | `Destination`, `SearchProfile`, `Deal`, `ScrapeRun` persist/read; unique `dedupKey`; **compound** index on the query shape; staleness/expiry fields present. |
| TS-104 | **Seed destinations + default profiles (guarded)** | P0 | 2 | Idempotent, **migration-guarded** seeding (not unconditional on every cold start) of 10 destinations × WEEKEND/GETAWAY/WEB profiles; re-running doesn't duplicate. |
| TS-105 | **Config & secrets management** | P0 | 2 | All secrets via env vars (none in repo); `local`/`prod` profiles; `.env.example`; secret-scan in CI. |
| TS-106 | **OpenAPI / API docs** | P1 | 2 | springdoc serves OpenAPI 3 + Swagger UI. **Risk:** confirm a springdoc GA build compatible with Spring Boot 4.1 before committing (per "consult official docs" rule). |

### EPIC 2 — Scraper / ingestion service

| ID | Story | Pri | Pts | Acceptance criteria |
|---|---|---|---|---|
| TS-201 | **`DealSource` port + chosen adapter** *(dep: TS-003 fixtures)* | P0 | 5–8 | Interface abstracts acquisition; concrete adapter (scrape or API per E0) returns normalized deals for a `SearchProfile`. Unit-tested against captured fixtures. *(High-risk — point range.)* |
| TS-202 | **Weekend date-window generator** | P0 | 2 | Produces upcoming Fri→Sun windows in the canonical TZ (configurable horizon, default 8); tested incl. month/year/DST boundaries. |
| TS-203 | **Getaway + discount filter** | P0 | 3 | Keeps only Getaway + discounted (≥ threshold, TS-003); non-discounted rejected; tested with positive/negative fixtures. |
| TS-204 | **Dedup + upsert persistence** | P0 | 3 | `dedupKey` (price-excluded) upsert: new → insert + `firstSeenAt` + new-deal event; seen → `$set` price/`lastSeenAt`, no duplicate, no event. Idempotent across reruns. |
| TS-205 | **Daily orchestration over enabled profiles** | P0 | 3 | Runs in the scrape job **on the GitHub runner** (≤4h budget, slow pacing): iterates all enabled profiles, writes a `ScrapeRun` with `perProfileCounts`; partial failures isolated and **checkpoint-resumable** (one destination failing doesn't abort the run). |
| TS-206 | **Politeness, retries & backoff** | P0 | 3 | Per-request delay/jitter, capped concurrency, exponential backoff on transient errors (timeout/429); configurable via env; covered by flaky-network tests. |
| TS-207 | **Scrape run-lock (+ optional batch-ingest endpoint)** | P0 | 2 | The runner job acquires a **Mongo run-lock** (`findAndModify` lease, auto-expiring) so overlapping/duplicate cron fires can't double-run. *Only if* the scraper is non-Java and can't write Atlas directly: a token-authed, idempotent, chunked `/internal/ingest` endpoint — otherwise not needed. |
| TS-208 | **Freshness, expiry & retention** | P0 | 2 | Separate staleness (unseen N days, N defined) from expiry (`checkoutDate < today`); both removed reliably; **ScrapeRun docs/indexes pruned** (TTL) so M0 stays under 512 MB; AC measurable (e.g. checked-out deal gone within 24h). |
| TS-209 | **New-deal domain event (no-op sink)** | P1 | 2 | Inserting a genuinely new deal publishes an internal event with a default no-op handler — extension seam for future alerts; no event on price-only updates. |
| TS-210 | **Currency & price normalization** | P0 | 3 | Scrape pinned to fixed locale/currency (EUR); prices stored as integer cents, total-stay, tax/fee inclusivity asserted; `discountPct` computed server-side; tested. |
| TS-211 | **Selector/contract drift canary** | P1 | 3 | Low-cadence scheduled test runs the real adapter against live booking.com, asserts non-zero parse + expected fields, **alerts on drift** before the daily run breaks; recorded-fixture refresh process documented. |

### EPIC 3 — Public Deals API

| ID | Story | Pri | Pts | Acceptance criteria |
|---|---|---|---|---|
| TS-301 | **List/filter deals endpoint** | P0 | 3 | `GET /api/deals` filters by `dateFrom/dateTo`, `priceMin/priceMax`, `destinationId`, `category`, `stayPattern`; pagination (capped page size) + sort (price, discount, date); DTOs (no entity leakage). |
| TS-302 | **Facets/metadata endpoint** | P0 | 2 | `GET /api/facets` returns destinations, categories, price range, date range, and last successful scrape time for data-driven UI. |
| TS-303 | **Input validation + error contract** | P0 | 2 | Invalid params → 400 with consistent error body; ranges validated; tested. |
| TS-304 | **CORS for Cloudflare frontend** | P0 | 1 | Only the Pages origin(s) allowed; preflight handled; verified. |
| TS-305 | **Cloudflare edge caching of read endpoints** | P0 | 2 | Cache-Control/ETag on `/api/deals` + `/api/facets` so Cloudflare serves cached reads **without waking** the fly machine; cache TTL + purge-on-new-run documented. *(Load-bearing for the cost model — promoted to P0.)* |

### EPIC 4 — Frontend (Angular 22)

| ID | Story | Pri | Pts | Acceptance criteria |
|---|---|---|---|---|
| TS-401 | **Scaffold Angular 22 app + env config** | P0 | 3 | Standalone, zoneless; API base URL via environment; builds to static assets; lint/test in CI. |
| TS-402 | **Deals list/grid** | P0 | 3 | Renders deals (property, destination, dates, price, original price, % off, "View on booking.com"); responsive desktop+mobile; link opens new tab with `rel="noopener"`; wording per TS-002. |
| TS-403 | **Filter bar (date / price / destination)** | P0 | 5 | Controls populated from `/api/facets`; filtering updates results; category/stayPattern controls present but default-locked to MVP values. *(Shareable-URL filter state moved to TS-408/P1.)* |
| TS-404 | **Sorting + pagination** | P0 | 2 | Sort by price / discount / date; paginate; works with filters. |
| TS-405 | **Loading / empty / error / "last updated" states** | P0 | 2 | Skeleton on load; clear empty state; friendly error with retry; shows last successful scrape time from facets. |
| TS-406 | **Accessibility & basic SEO** | P1 | 2 | Keyboard-navigable, sensible contrast/aria; meta tags + title; Lighthouse a11y ≥ 90. |
| TS-407 | **Legal footer + attribution** | P0 | 1 | booking.com attribution + disclaimer per TS-002. |
| TS-408 | **Shareable URL filter state** | P1 | 2 | Active filters reflected in query params (shareable/bookmarkable). |

### EPIC 5 — Infrastructure & deployment

| ID | Story | Pri | Pts | Acceptance criteria |
|---|---|---|---|---|
| TS-501 | **Backend Dockerfile (slim, current base)** | P0 | 2 | Multi-stage, non-root, current JRE 25 base; builds in CI. |
| TS-502 | **fly.io config (cheapest, scale-to-zero)** | P0 | 3 | **Delivered in `infra/fly/`:** `fly.toml` (1× shared-cpu-1x/512 MB, `auto_stop_machines="suspend"` + `min_machines_running=0`, single machine `--ha=false`, **shared IPv4**, stateless, `/actuator/health` check, single EU region) + run-it-yourself `provision-and-deploy.sh`. App must set `server.shutdown=graceful` + capped Mongo pool. Add a **spend alert**. ~$0–2/mo. |
| TS-503 | **MongoDB Atlas provisioning runbook + script** | P0 | 2 | Step-by-step + helper script to create M0 (EU region), DB user, network access (`0.0.0.0/0` accepted-risk for M0), emit URI. *(User-run; see §10.)* |
| TS-504 | **Cloudflare Pages deploy** | P0 | 2 | Pages builds Angular on push to `main`; preview deploys on PR; **MVP served on the free `*.pages.dev` URL** (custom domain deferred). |
| TS-505 | **GitHub Actions cron runs the ≤4h scrape job** | P0 | 3 | Daily scheduled workflow **runs the scraper on the runner** (≤4h, slow cadence) and **writes to Atlas directly** — no fly wake. Honors the run-lock (TS-207); `workflow_dispatch` for manual "run now"; job timeout set < the 6h runner cap. |
| TS-506 | **Secrets wiring (fly + GitHub + Atlas)** | P0 | 2 | Secrets via `fly secrets` / GH encrypted secrets, single source of truth; shared-secret rotation script; nothing sensitive committed. |
| TS-507 | **One-command local dev (compose)** | P1 | 2 | `docker compose up` runs Mongo + backend; frontend `npm start`; Docker prerequisite documented. |

### EPIC 6 — Quality, observability & launch

| ID | Story | Pri | Pts | Acceptance criteria |
|---|---|---|---|---|
| TS-601 | **Backend test suite (unit + integration)** | P0 | 5 | Filters, dedup-upsert, date-window, currency normalization, API contract covered; Testcontainers integration; CI gate on green + coverage threshold. |
| TS-602 | **Frontend test suite** | P0 | 3 | Component/unit tests for filters, list, states; runs in CI. |
| TS-603 | **End-to-end smoke test** | P1 | 3 | Seeded data → API → UI renders + filters; runs against a seeded local/Testcontainers stack (no live fly preview). |
| TS-604 | **CI/CD pipelines (FE + BE) + rollback** | P0 | 3 | PR: lint+test+secret-scan+build; merge: deploy **DB→BE→FE in order**, FE deploy gated on BE health; health-gated release that auto-aborts on failure. |
| TS-605 | **Observability, drift & dead-man's-switch alerts** | P0 | 3 | Structured logs; uptime check; **alert on (a) run failure, (b) per-profile 0 deals, (c) no successful run in ~26h** (dead-man's-switch, e.g. Healthchecks.io), (d) drift canary (TS-211). Delivery to a free reliable channel (email/Slack/Discord webhook). |
| TS-606 | **Manual scrape + rollback + ops scripts** | P0 | 2 | Runnable scripts for manual scrape, **`rollback.sh`** (fly: redeploy prior release digest; Pages: re-promote prior deployment), redeploy, and log tail (per project hand-off rule). |
| TS-607 | **Launch runbook + go-live checklist** | P0 | 2 | Deploy order, smoke checks, rollback, "what to watch", sign-off checklist. |
| TS-608 | **Privacy/cookie + analytics (lightweight)** | P2 | 2 | Privacy-friendly, cookieless analytics (optional); cookie notice only if needed. |

**Total ≈ 138 points across 7 epics** (TS-201 carried at its upper bound).

---

## 9. Delivery plan / sequencing

Phased so each phase ends with something demonstrable. (Assumes ~1 developer; compresses with more.)

- **Phase 0 — Foundations & decision gate (E0):** spike, legal, model, repo/CI. *Exit:* data source + scraper runtime chosen, scope locked.
- **Phase 1 — Walking skeleton (E1 + slice of E5):** backend boots, connects Atlas, seeds data, deploys to fly. *Exit:* health endpoint live in prod.
- **Phase 2 — Ingestion (E2):** real discounted deals landing in Mongo daily via the chosen source + async cron trigger. *Exit:* fresh deals appear automatically each morning; drift canary green.
- **Phase 3 — API + dashboard (E3 + E4):** public API (edge-cached) and Angular dashboard with filters, deployed to Cloudflare. *Exit:* a user can browse/filter real deals end-to-end.
- **Phase 4 — Harden & launch (E6 + remainder of E5):** tests, CI/CD + rollback, alerting + dead-man's-switch, runbook. *Exit:* public MVP launch.

**Critical path:** TS-001 → TS-003 → TS-201 → TS-204/210 → TS-205 → TS-301 → TS-403 → launch.

> A dated, per-agent sprint breakdown for the current team (3 full-stack devs, 3 QA, 1 BA, 1 DevOps) is maintained separately in **`SPRINT-PLAN.md`**.

---

## 10. Definition of Done & quality gates

A story is **Done** when:

- Acceptance criteria met; code reviewed and merged via PR with green CI.
- Tests added/updated and passing; no new lint warnings; secret-scan clean.
- **No deprecated/outdated dependencies** — versions checked against current releases (project rule).
- Any unclear library/framework usage was confirmed against **official docs** before coding (project rule).
- Docs/README/runbook updated where relevant.
- **Reviewed by ≥2 role sub-agents** (QA, Business Analyst, DevOps, Front-end Lead, Back-end Lead) appropriate to the story (project rule).
- For steps the Delivery Manager cannot run (Atlas provisioning, fly deploy, secret setup, rollback), a **runnable script** is provided (project rule).

---

## 11. Assumptions & open questions

**Assumptions** (flag any to change): destination list in §2; weekend = Fri–Sun 2 nights; EUR normalized integer-cents; canonical TZ Europe/Brussels; ~8-weekend horizon; public read-only API; no PII; public GitHub repo for free Actions.

**Answered (2026-06-27):**

1. **Affiliate/partner account:** none held → official API out for MVP; scraping is the primary path (R2, TS-001).
2. **Domain:** free `*.pages.dev` URL for the MVP (§4, TS-504).
3. **Team:** 3 full-stack devs, 3 QA, 1 BA, 1 DevOps (all agents) → dated sprint plan in `SPRINT-PLAN.md`.

**Still open:**

4. Any **budget ceiling** beyond "minimal" (hard $0 vs the ~$2–4/mo fly.io plan)? *(Hard $0 is achievable by also moving the API behind Cloudflare and keeping fly asleep — flag if required.)*
5. Expected **daily deal volume per destination** (drives M0 headroom, pagination, and the "0 = bug?" policy)?
6. Is **once-a-day** refresh enough, or do you expect intraday freshness later?

---

## 12. Post-MVP backlog (future — already designed-for)

- **New categories:** mobile-only deals (`channel=MOBILE`) — add profiles, no schema change.
- **New trip lengths:** week-long / custom nights (`stayPattern=WEEK_LONG`) — add profiles + a date-window strategy.
- **More destinations / regions:** seed rows only.
- **Deal alerts:** subscribe to the new-deal event (TS-209) → email/push.
- **User accounts:** favourites, saved filters.
- **Price history & trends:** retain snapshots instead of expiring.
- **Affiliate monetization:** swap link-out for affiliate-tagged links.

---

## 13. Review notes incorporated (audit trail)

This backlog was reviewed by three role sub-agents per the project's two-reviewer rule. Highest-value changes folded in:

- **`dedupKey` no longer includes price** (BA + Backend Lead) — prevents duplicate deals and false new-deal events. (§7, TS-204)
- **Money stored as integer cents + pinned EUR locale** (BA + Backend Lead). (§2, §7, TS-210)
- **Scraper moved off the 512 MB fly machine** onto the free GitHub runner; in-backend Playwright flagged as OOM-prone. (§3, TS-001/201)
- **Async, locked scrape trigger** to survive cold start and avoid duplicate/concurrent runs. (R6/R8, TS-207/505)
- **Drift canary + dead-man's-switch + per-profile 0-deal alerts** — failure *detection*, the main steady-state gap. (TS-211, TS-605)
- **Real rollback script + ordered DB→BE→FE deploy** with health gating. (TS-604/606)
- **Separated staleness vs expiry, plus ScrapeRun pruning** so M0 doesn't silently fill. (§7, TS-208)
- **Cloudflare edge cache promoted to P0** so reads don't wake the backend (cost model). (TS-305)
- **Canonical timezone + numeric discount threshold + "0-deal" policy** defined. (§2, TS-003)
- Smaller: compound index, guarded seeding, virtual threads / `RestClient`, springdoc-for-SB4.1 risk, secret-scanning, fly spend alert + single EU region, GraalVM ruled out. (throughout)
