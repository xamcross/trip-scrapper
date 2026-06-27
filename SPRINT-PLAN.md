# TripScrapper — Sprint Plan

**Companion to:** `BACKLOG.md` (v1.1)
**Owner:** Delivery Manager
**Version:** 1.0 (reviewed by Delivery/DevOps + Backend Lead sub-agents; feedback incorporated — see §9)
**Date:** 2026-06-27
**Cadence:** 2-week sprints · **Horizon:** 4 sprints (8 weeks) to public MVP

---

## 1. Team & roles

| Agent | Role | Primary lane |
|---|---|---|
| **FS1** | Full-stack dev (**tech-lead / tie-breaker**) | Scraper/ingestion (highest-risk track), backend |
| **FS2** | Full-stack dev | Data layer, persistence, API |
| **FS3** | Full-stack dev | Frontend (Angular) lead; pairs on the scraper in S1 |
| **QA1** | QA | Backend test suites, integration/contract tests |
| **QA2** | QA | Frontend tests, drift canary, fixtures |
| **QA3** | QA | E2E, regression, release verification |
| **BA** | Business Analyst | Requirements, deal/discount definitions, acceptance, runbook |
| **DO** | DevOps | CI/CD, fly.io + Cloudflare + Atlas, secrets, alerting, scripts |

Lanes are primary, not walls — devs swarm the critical path. **FS1 is the architecture tie-breaker; the Delivery Manager owns final scope calls.**

---

## 2. Cadence, dates & ceremonies

| Sprint | Dates (2026) | Theme |
|---|---|---|
| **Sprint 0** | Mon Jun 29 – Fri Jul 10 | Discovery & Foundations *(E0 decision gate)* |
| **↳ checkpoint** | Fri Jul 10 | **Velocity recalibration** — re-point S1–S3 from measured S0 throughput |
| **Sprint 1** | Mon Jul 13 – Fri Jul 24 | Backend foundation + scraper adapter |
| **Sprint 2** | Mon Jul 27 – Fri Aug 7 | Ingestion hardening + API + dashboard |
| **Sprint 3** | Mon Aug 10 – Fri Aug 21 | Harden, observability & launch |
| **↳ soft-launch gate** | ~Fri Aug 14 | Full stack on `*.pages.dev`; run E2E + injected-failure alert test; **go/no-go** |
| **Launch** | ~Fri Aug 21 (buffer → Aug 28) | Public MVP |

**Ceremonies:** sprint planning (day 1) · async daily standup (**post by 10:00 local; blockers tag an owner**) · sprint review/demo (last day) · retro (last day) · mid-sprint grooming (BA).

**Working agreement**
- Trunk-based, short-lived branches; PR + green CI to merge. **WIP limit: ≤2 in-progress stories per agent.**
- **Two-reviewer rule (project rule) → team mapping:** every story is approved by **(1)** a second full-stack dev (peer code review) **and (2)** the role-appropriate reviewer — **QA** for user-facing/testable, **DevOps** for infra/deploy, **BA** for requirements/acceptance. Infra PRs: DO + one FS. Guarantees ≥2 appropriate reviewers per story.
- DoR/DoD per `BACKLOG.md` §10 (incl. "no deprecated deps", "consult official docs first", "ship hand-off steps as scripts").

**Capacity note:** the plan is **dependency-driven, not velocity-calibrated** — agent velocity is unknown until S0 closes. Per-sprint point loads are balanced for parallelism; the **Jul 10 recalibration checkpoint** re-scopes S1–S3 from real S0 throughput. *(Per-sprint "≈ pts" count backlog story points only; BA/QA enabling tasks are listed but not pointed into the 136 total.)*

---

## 3. Sprint 0 — Discovery & Foundations  (Jun 29 – Jul 10)

**Goal:** Close the data-source decision gate; stand up repo + CI + a deployable empty backend on Atlas.

| Agent | Stories / tasks | Pts |
|---|---|---|
| FS1 | **TS-001** data-source/runtime spike *(lead)* | 5 |
| FS2 | TS-005 repo/monorepo + CI skeleton *(owns; DO co-builds)*, TS-101 Spring Boot scaffold | 6 |
| FS3 | TS-102 Atlas connection (Testcontainers); *springdoc-for-SB4.1 compat mini-spike (de-risks TS-106 early)* | 3 |
| DO | TS-105 config/secrets, TS-503 Atlas provisioning script/runbook; *co-builds CI on TS-005* | 4 |
| BA | TS-002 ToS/legal, **TS-003** deal/discount + threshold + **discount-computation contract** + "0-deal" policy, TS-004 destinations, TS-006 model sign-off | 9 |
| QA1 | *Backend test harness + Testcontainers scaffolding (enabling)* | — |
| QA2 | *Build TS-003 fixtures (±discount cases); drift-canary research (TS-211 prep) (enabling)* | — |
| QA3 | *Master test plan + CI quality gates + coverage thresholds (enabling)* | — |

**Gate:** ⛔ **E0 decision gate** — TS-001 recommendation (scrape on free runner) signed off by sprint end. No E2 ingestion build starts until it passes; if E0 finds scraping non-viable, pivot to a partner-account track and re-plan.
**Exit / demo:** repo + CI live; backend boots and reads/writes Atlas in prod; data-source decision documented; deal/discount definitions, discount-computation contract, and fixtures agreed. **≈ 27 pts.**

---

## 4. Sprint 1 — Backend foundation + scraper adapter  (Jul 13 – Jul 24)

**Goal:** The chosen source produces normalized, deduplicated discounted deals into Mongo; backend deployable to fly.io.

| Agent | Stories / tasks | Pts |
|---|---|---|
| FS1 | **TS-201** `DealSource` + adapter *(lead, **paired with FS3**)*, then TS-205 orchestration *(back-half of sprint)* | 11 |
| FS3 | **TS-201 co-owner** (pairs through the risky extraction), then TS-210 currency normalization | 3 + pair |
| FS2 | TS-103 entities + **compound indexes**, TS-104 guarded seeding, TS-204 dedup upsert, TS-203 Getaway+discount filter *(uses S0 discount contract → not code-blocked on TS-210)* | 11 |
| DO | TS-501 Dockerfile, TS-502 fly.toml (auto-stop, EU region, spend alert), TS-506 secrets; *TS-305 cache+purge spike (de-risks S2)* | 7 |
| BA | TS-407 attribution copy; *runbook skeleton; validate ingestion vs TS-003 (pulled forward)* | 1 |
| QA1 | TS-601 backend test suite (dedup, windows, filter, currency) | 5 |
| QA2 | *Drift-canary build (executable canary lands end-S1, **wired to a throwaway webhook** until TS-605); flaky-network cases for TS-206* | — |
| QA3 | *Ingestion contract + E2E scaffolding (named S1 lane)* | — |

**Dependencies:** TS-201 needs TS-003 fixtures (S0). TS-205 (FS1, back-half) needs TS-201/202/203/204/210 — kept under one critical-path owner to remove cross-owner float risk.
**Exit / demo:** running the scraper writes real discounted weekend deals to Atlas for ≥1 destination — deduped, EUR cents, index-covered; backend image deploys to fly. **≈ 40 pts (peak; TS-201 paired to de-risk).** *Fallback: if TS-201 overruns, drop to the 5-pt reduced-destination scope for first ingestion.*

---

## 5. Sprint 2 — Ingestion hardening + API + dashboard  (Jul 27 – Aug 7)

**Goal:** Daily automated ingestion end-to-end; public **edge-cached** API; Angular dashboard browsing/filtering real deals.

| Agent | Stories / tasks | Pts |
|---|---|---|
| FS1 | TS-206 politeness/backoff, TS-301 list/filter API *(index-covered AC)*, TS-304 CORS, **TS-305 edge cache wiring** | 9 |
| FS2 | TS-207 async+locked trigger, TS-208 freshness/expiry/retention, TS-302 facets, TS-209 new-deal event *(moved from S1)* | 9 |
| FS3 | TS-401 Angular scaffold, TS-402 deals list, TS-403 filter bar | 11 |
| DO | TS-504 Pages deploy, TS-505 cron→async trigger (wake-poll), TS-604 CI/CD ordered deploy; *ship minimal `rollback.sh` with first real deploy* | 8 |
| QA2 | TS-602 frontend tests; *finalize executable drift canary* | 3 |
| QA1 | *TS-601 integration tests (carry); API contract tests for TS-301* | — |
| QA3 | *TS-603 E2E scaffolding; verify the daily run end-to-end* | — |
| BA | *Acceptance walkthroughs; finalize TS-407; runbook draft* | — |

**Dependencies:** TS-505→TS-207 (shared 202+runId/status contract as an AC); TS-301/302→TS-103 indexes + ingestion; **TS-305→TS-301/302**; TS-403→TS-302 facets.
**Exit / demo:** a user opens the `*.pages.dev` site and filters live deals by date/price/destination; the daily cron auto-populates fresh deals; **demo gated on a verified cache hit served while the fly machine is asleep.** **≈ 40 pts.**

---

## 6. Sprint 3 — Harden, observability & launch  (Aug 10 – Aug 21)

**Goal:** Production hardening, full failure detection, rollback, soft-launch gate, public launch.

| Agent | Stories / tasks | Pts |
|---|---|---|
| FS1 | TS-106 OpenAPI/Swagger *(compat pre-checked in S0)*, TS-404 sort/pagination; *support TS-605 wiring* | 4 |
| FS2 | TS-507 local compose, finalize TS-208/209 edge cases; **perf + index verification (explain-plan on `/api/deals`), retention validation** | 5 |
| FS3 | TS-405 loading/empty/error + "last updated" states, TS-406 a11y/SEO, TS-408 shareable URL state | 6 |
| DO | TS-605 observability + drift + **dead-man's-switch** alerts, TS-606 rollback + ops scripts (finalize) | 5 |
| BA | TS-607 runbook + go-live checklist, TS-608 privacy/analytics, final TS-002 sign-off | 4 |
| QA3 | TS-603 E2E smoke, full regression, launch verification | 3 |
| QA1/QA2 | *Regression sweep, perf sanity, a11y audit, **alert-injection testing** (S3)* | — |

**Soft-launch gate (~Aug 14):** deploy the full stack to `*.pages.dev`, run TS-603 + fire injected failures to prove the dead-man's-switch/alerts, then **go/no-go**. The Aug 21→28 buffer becomes a real lever.
**Exit / demo:** go-live checklist green; alerts verified on injected failures; rollback script tested; **public MVP launched**. **≈ 27 pts.**

---

## 7. Timeline at a glance

```
Jun 29 ──────── Jul 10 ──────── Jul 24 ──────── Aug 7 ──────── Aug 14 ── Aug 21
  │ Sprint 0      │ Sprint 1      │ Sprint 2      │ Sprint 3      │         │
  │ Foundations   │ Ingestion     │ API + UI      │ Harden +      │ soft-   │ ► LAUNCH
  │ + E0 GATE ⛔   │ core (paired) │ + edge cache  │ observ.       │ launch  │ (buffer→Aug28)
  │               │ ↑recalibrate  │               │               │ go/no-go│
```

**Critical path (must not slip):**
TS-001 *(S0)* → TS-003 *(S0)* → TS-201 *(S1)* → TS-204/210 *(S1)* → TS-205 *(S1)* → TS-301 *(S2)* → **TS-305 *(S2)*** → TS-403 *(S2)* → launch *(S3)*.
*(TS-305 added: the cost model depends on the edge cache serving reads without waking fly.)*

**Per-sprint load:** S0 ≈ 27 · S1 ≈ 40 · S2 ≈ 40 · S3 ≈ 27 pts (≈ 134 backlog points; remainder is enabling work). S1/S2 are the build peaks; S0 is investigation-weighted; S3 carries launch slack.

---

## 8. Schedule risks & responses

| Risk | Sprint | Response |
|---|---|---|
| TS-201 scraper adapter (8 pts, anti-bot) overruns | S1 | **Paired FS1+FS3** from day 1; 5-pt reduced-destination fallback; E0 already validated viability. |
| E0 concludes scraping non-viable | S0 | Gate is *why* it's first; pivot to partner-account track and re-plan before sinking build effort. |
| Edge cache (TS-305) semantics wrong → fly won't sleep → cost breaks | S1–S2 | Cache+purge **spike in S1**; wiring in S2; S2 demo gated on a cold-machine cache hit. |
| Selector drift mid-build | S1–S3 | Drift canary lands end-S1 (webhook), promoted to full alerting in TS-605 (S3). |
| Agent velocity ≠ assumptions | all | Dependency-ordered plan; **Jul 10 recalibration**; P1/P2 (TS-106/406/408/507/608) are the flex buffer. |
| Cold-start/cron false failures | S2 | Async+locked trigger + dead-man's-switch (TS-207/505/605). |

**Descope levers (fast-follow, don't touch core flow):** TS-406 a11y polish · TS-408 shareable URLs · TS-507 compose · TS-608 analytics · TS-106 OpenAPI.

---

## 9. Review notes incorporated (audit trail)

Reviewed by a Delivery/DevOps sub-agent and a Backend-Lead sub-agent (project two-reviewer rule). Changes folded in:

- **TS-201 paired (FS1+FS3)** and TS-203 moved off the critical owner; **FS1 owns TS-205**, staged to the sprint's back half — removes the single-owner / cross-owner float risk in the peak sprint.
- **TS-305 (edge cache) added to the critical path** and de-risked with an S1 spike; S2 demo gated on a cache hit served while the machine sleeps.
- **Rebalanced load:** BA work pulled forward into S1–S2 (was 9→0); QA given explicit S0 enabling deliverables + a named S1 lane for QA3; **FS2 given a real S3 role** (perf/index verification, retention) instead of 2 idle points.
- **TS-210 currency sequenced ahead of TS-203**, with the discount-computation contract defined in TS-003 fixtures so the filter isn't code-blocked.
- **TS-211 canary** lands end-S1 wired to a throwaway webhook (it had nothing to alert to until TS-605).
- **TS-301 → TS-103 index edge** made explicit (index-covered AC; explain-plan check).
- **Minimal `rollback.sh` ships with the first real deploy (S2)**, not deferred to S3.
- **springdoc/SB4.1 compatibility checked in S0**, not the launch sprint.
- **Soft-launch go/no-go gate (~Aug 14)** added; **TS-005 point double-count fixed**; working agreement gains a standup SLA, WIP limit, tie-breaker owner, and the scheduled recalibration checkpoint.
