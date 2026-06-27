# Spike Brief — TS-001: Data-Source & Scraper-Runtime Feasibility

**Epic:** E0 (Discovery & Foundations) · **Story:** TS-001 · **Priority:** P0
**Owner / runner:** FS1 · **Support:** DO (runtime/cost), BA (legal/requirements)
**Gate owner (declares pass/fail):** Delivery Manager
**Time-box:** ≤ 3 working days (Sprint 0) · **Blocks:** all of Epic 2 (ingestion)
**Version:** 1.0 (reviewed by Scraping/Backend + QA/DevOps sub-agents — see §13) · **Date:** 2026-06-27

---

## 1. Why this spike exists (the gate)

The entire MVP depends on **reliably and affordably obtaining discounted weekend "Getaway" deals**, compliantly. This spike is the **E0 decision gate** — no Epic 2 work starts until it closes with a chosen path.

**Pre-spike research (June 2026):**

- **"Getaway Deals" is real, current, well-defined** — bookable Mar 12–Sep 30 2026, **min 15% off** at participating properties. ✅ Clear "what is a deal." ⚠️ **Seasonal** (ends ~Sep 30 2026) — matters for a late-August launch (§12).
- **booking.com runs aggressive anti-bot** — Akamai Bot Manager, PerimeterX, DataDome; fingerprinting + CAPTCHA; plain/datacenter-IP requests blocked **within ~10–20 rapid requests**. ⚠️ Puts the "free GitHub-runner scrape" assumption at risk.
- **Official Demand API is free but gated** — requires approved **Booking.com Managed Affiliate Partner** status (application + Partner Centre + API key). No fees; approval lag unknown. Also a future **monetization** route.

**Operating constraint (PM, 2026-06-27):** the daily job is **not latency-sensitive** — it may take **up to ~4 hours**, pausing freely, gradually filling the DB. Since blocking is largely **rate-based**, a slow, jittered cadence is the **cheapest anti-bot lever** and may avoid paid proxies. This is the spike's central hypothesis to test — **but note** anti-bot also keys on IP reputation + fingerprint, so slow pacing alone is *not* assumed sufficient (§6).

---

## 2. Objective

Deliver a **one-page recommendation** selecting ONE primary data-source path + runtime, backed by **reproducible evidence**, a **working proof-of-concept**, a **monthly cost number per path**, and a reliability + compliance verdict — plus **reusable fixtures** that unblock Sprint 1 (TS-003, TS-201, TS-206).

---

## 3. Day-0 prerequisites (must be true before the 3-day clock starts)

The spike **cannot close** without these; resolve them on Day 0:

1. **PM confirms a data cost ceiling** ($/month) — Cost is a ×3 decision factor and drives the pivot trigger; it cannot be scored against "minimal." *Proposed default to confirm: ≤ $25/mo all-in for data acquisition.*
2. **Test IPs provisioned** — a representative **CI/datacenter runner IP** *and* **one residential/mobile sample** (cheap day-pass proxy or a phone hotspot). Results don't transfer across IP classes, so both are needed.
3. **Throwaway accounts** — free-trial keys for one managed-scraping provider (Path C), on a plan that **enables JS-render + premium/residential proxies** (crippled free tiers mislead).
4. **Repo-visibility decision pending** — DO flags the trade-off (public repo = unlimited Actions minutes but **exposes scraper code/cadence/selectors**; private = 2,000-min cap; self-hosted runner = own IP-reputation/ToS risk). Decide alongside the runtime in §9.

---

## 4. Questions to answer (each needs a verdict + committed evidence)

| # | Question | "Done" means (measurable) |
|---|---|---|
| Q1 | **Data:** can we obtain, per destination+weekend, each Getaway/discounted property's `{name, currentPrice, originalPrice, discount%, currency, deep link (`aid=`)}`? | Committed fixtures showing **all** fields for **≥3 destinations**, incl. ≥1 multi-currency and ≥1 missing-`originalPrice` case. |
| Q2 | **Reliability (the crux):** does slow pacing actually beat the rate-based defenses, or are residential proxies still required? | The **experiment in §6** run to its stated confidence bar, with a results table. |
| Q3 | **Cost:** realistic **monthly** cost of each viable path at our volume? | A number per path (proxy $/GB, managed $/req, $0 API), against the §3 ceiling. |
| Q4 | **Runtime:** free GH runner / self-hosted runner / managed-API call — consistent with the 4h job + Q2/Q3? | A recommendation + repo-visibility call (§3.4, §12). |
| Q5 | **Legal:** what does the ToS permit; is link-out-only defensible; required attribution; **who accepts residual ToS risk**? | A written stance (BA) that **names the risk owner** (PM), not just describes it. |
| Q6 | **API path:** does the Demand API expose Getaway/discount availability + deep links (decidable now), and what is the approval timeline (tracked async)? | API-coverage finding from docs/sandbox **+** application submitted with an ETA. |

---

## 5. Candidate paths to evaluate

Probe at small scale (1–3 destinations). **Reliability is a gate, not a score** — a path that fails the §6 bar is out regardless of cost.

| Path | What it is | Probe |
|---|---|---|
| **A-now** | Evaluate the **Demand API** on docs + sandbox (decidable in 3 days). | Read [developers.booking.com/demand](https://developers.booking.com/demand); test getting-started/sandbox; confirm whether availability endpoints expose promotional/Getaway pricing + `aid` deep links. |
| **A-pending** | **Partner approval** (not gating; runs async). | Submit the Managed Affiliate Partner application; record ETA. **First-class branch:** if B/C ship the MVP now, A can hot-swap in later (most compliant + free + monetizable). |
| **B — DIY scrape (slow)** | Playwright (headed + persistent context + stealth) exploiting the 4h slow cadence. | Run the §6 experiment; capture HTML fixtures + a block response. |
| **B2 — JSON/GraphQL replay** | booking.com's internal XHR/`/dml/graphql`/mobile availability endpoints return **structured JSON** (no DOM parsing, more stable than CSS selectors). | Day-1 network-tab capture; replay the endpoint; **hybrid:** Playwright mints cookies → cheap `httpx` reuses them. *Often the highest-ROI DIY route.* |
| **C — Managed scraping API** | A provider (Scrapfly / ScrapingBee / ZenRows / Browserless) handles anti-bot + proxies. | Trial on a **JS-render + premium-proxy** plan; pull 1–3 destinations; price at our monthly volume. |

---

## 6. The reliability experiment (Q2 — the crux)

**Multi-factor matrix** (rate alone is not the only signal — IP reputation, TLS/JA3/JA4, and fingerprint also gate):

- **IP class:** {CI/datacenter runner IP} × {one residential/mobile sample}
- **Cadence:** {slow, jittered ~1 req/1–3 min} × {fast burst}
- **Session:** {cold cookies} × {warmed — load homepage first to mint `datadome`/`_px`/`bm_sv` cookies, then hit deals}
- **Browser baseline:** headed + persistent context + stealth (plain headless leaks `navigator.webdriver`/CDP/JA3 and is an instant tell — don't use it as the baseline).

**Define a "block" precisely** (record which fires, and **which vendor**):
HTTP 403 / 429 · JS-challenge HTML · CAPTCHA/sensor interstitial · redirect-to-challenge · **soft-block** = HTTP 200 with degraded/empty/poisoned data (detect by spot-checking scraped prices against a manual browser check).

**Confidence bar (Reliability PASS — this is a veto gate):**
≥ **95% success over ≥ 50 fetches** at the slow cadence, **0 CAPTCHAs/hard-blocks**, **prices match a manual spot-check** (no soft-block), and **sustained across 2 calendar days** (so a decaying IP score is caught). Fail ⇒ that path is out.

**Resumability check:** the PoC must demonstrate **checkpointed resume** (persist completed destinations) and a **retry budget with circuit-break** — so one mid-run block doesn't lose 3 hours.

---

## 7. Day-by-day plan (≤3 days, with overrun guard)

- **Day 0 (prep):** clear the §3 prerequisites.
- **Day 1 — Map & legal.** BA: ToS/permitted-use + attribution + **risk-owner** (Q5); robots.txt/`dealspage.html` reachability. FS1: identify Getaway + discount **signals** (badge, strikethrough, %), map the **destination + Fri→Sun URL/query** structure, **capture the network tab** for XHR/GraphQL (Path B2), and test the `aid=` deep-link param. Submit the Demand API application + read docs (A-now/A-pending).
- **Day 2 — Probe & experiment.** FS1: run the **§6 matrix** (B/B2) + the managed-API trial (C); capture fixtures + a block response. **⛔ EOD-2 checkpoint:** if **no path has produced a clean fixture**, drop to the single most-promising path for Day 3 and notify the gate owner.
- **Day 3 — Cost & decide.** DO+FS1: cost-model each surviving path (Q3); write the one-pager; finalize fixtures, the re-runnable experiment script, and the signal definition.

**Overrun guard:** the **Delivery Manager (gate owner)** declares pass / fail / time-box-out at end of Day 3. The spike does not silently extend.

---

## 8. Deliverables (Spike Definition of Done)

1. **One-page recommendation** — chosen path + runtime + repo-visibility, rationale, monthly cost, top risks. *(The decision.)*
2. **Working PoC** (throwaway) extracting ≥1 destination's discounted weekend deals via the chosen path, with **checkpointed resume** demonstrated.
3. **Committed fixtures** in `/fixtures` — for each: **raw response + normalized JSON + a metadata header** (`source URL, UTC timestamp, cadence, IP class, outcome, vendor-if-blocked`). Coverage: **≥3 cities, ≥1 multi-currency, ≥1 zero-results/edge, ≥1 missing-`originalPrice`, ≥1 captured block/challenge response.** → feeds **TS-003 / TS-201 / TS-206**.
4. **"Getaway + discounted" signal definition** + the **authoritative** discount-% computation contract → **TS-003**.
5. **Re-runnable experiment script** emitting the §6 results table (so reviewers verify evidence, not claims).
6. **Cost & reliability comparison table** across A / B / B2 / C.
7. **Legal/attribution note** naming the **residual-risk owner** → **TS-002 / TS-407**.
8. **If scraping chosen:** anti-bot strategy note (IP class, stealth, cadence, retry/circuit-break, kill-switch) → **TS-206**.
9. **Partner-application status** + ETA → decides whether A-pending stays warm.

---

## 9. Decision criteria & pivot trigger

**Step 1 — Reliability gate (veto):** drop any path failing the §6 bar.
**Step 2 — Score survivors** within the confirmed cost ceiling:

| Criterion | Weight | Anchored bands (1–5) |
|---|---|---|
| Cost vs ceiling | ×3 | 5 = $0 · 3 = ≤ ½ ceiling · 1 = at ceiling · veto = over |
| Compliance / legal risk | ×2 | 5 = official API · 3 = managed · 1 = DIY scrape |
| Maintenance burden | ×2 | 5 = stable API/JSON · 3 = JSON replay · 1 = CSS-selector scrape |
| Time-to-first-data | ×1 | 5 = today · 1 = weeks (approval) |

**Preferred order when scores tie:** A > C > B2 > B (compliance-weighted).
**⛔ Pivot trigger:** if **no path passes the reliability gate within the cost ceiling**, stop and escalate to the PM — options: raise budget, reduce scope (fewer destinations / lower frequency), or ship B/C now and hot-swap to A on approval (re-plan per `SPRINT-PLAN.md` §8).

---

## 10. Out of scope (do **not** build)

No production scraper, pipeline, scheduler, DB schema, or UI. **Throwaway PoC only**, ≤3 destinations. No hardening, no scaling, no signed proxy contracts.

---

## 11. Constraints & guardrails

- **PoC kill-switch:** abort the run if block rate spikes mid-session — **do not get CI/team infra IP-banned** (honors the slow-and-safe intent).
- Be polite even in probes; prefer managed free-trials for the riskiest requests.
- **Don't commit secrets/proxy/API creds** — throwaway `.env`.
- Per project rules: **consult official docs first** (Demand API, Playwright); don't reverse-engineer; any hand-off step becomes a **script**.
- Keep spike spend at $0 where possible (free trials/tiers).

---

## 12. Risks this spike must surface (not bury)

- **"Minimal cost" vs "reliable data"** — slow pacing is the best hope of $0; if it fails the §6 gate, expect paid proxies/managed-API/partnership and a cost-model bump above ~$2–5/mo.
- **Runtime of a 4h job** — it **cannot** sit on the auto-stop fly machine (would bill 4h/day awake). It belongs on a runner: GH Actions allows ~6h jobs (4h fits), but ~4h/day ≈ **7,200 min/month > the 2,000-min free private-repo cap** → **public repo** (unlimited, but **exposes scraper code/cadence/selectors** — a security/anti-bot trade-off) **or a self-hosted runner** (own IP-reputation/ToS risk). DO decides with §3.4.
- **Getaway Deals seasonality** (ends ~Sep 30 2026) — recommend either broadening "discounted" beyond the Getaway badge, or accepting seasonal coverage and leaning on the backlog's category-extensibility off-season.
- **Legal/ToS** — going slow lowers *detection* risk, **not** the ToS position; the risk owner must be named.

---

## 13. Sign-off (project two-reviewer rule)

The recommendation is approved by **≥2 roles** — **Backend/Architecture Lead** (technical viability + runtime) and **BA** (legal + requirements), **DevOps** consulted on cost/runtime — and the **Delivery Manager** declares the E0 gate passed/failed. Recorded in the one-pager.

---

## 14. Review notes incorporated (audit trail)

Reviewed by a Scraping/Backend sub-agent and a QA/DevOps sub-agent (project two-reviewer rule). Folded in:

- **Reliability is now a measurable veto gate** (≥95% / ≥50 fetches / 0 CAPTCHAs / price spot-check / 2 calendar days), not a soft score (§6, §9).
- **Q2 became a multi-factor matrix** (IP class × cadence × session × headed-stealth) — rate alone doesn't capture IP-reputation/fingerprint blocking (§6).
- **"Block" is now precisely defined**, including **soft-block data poisoning**, with vendor attribution (§6).
- **Added Path B2 (internal JSON/GraphQL replay) + the cookie-mint hybrid** — the cheapest, most stable DIY option the draft missed (§5).
- **Path A split into A-now (decidable) vs A-pending (async approval)**, with hot-swap as a first-class branch — fixes the "can't evaluate approval in 3 days" problem (§5).
- **Cost ceiling promoted to a Day-0 blocking prerequisite** (§3) — it was deferred yet drives a ×3 factor + the pivot.
- **Reproducible evidence required** — committed `/fixtures` layout + metadata + a re-runnable experiment script (§8).
- **Fixtures coverage expanded** — ≥3 cities, multi-currency, zero-results, missing-original-price, and a captured block response (§8).
- **Overrun guard + named gate owner + EOD-2 checkpoint** (§7); **resumability/retry/kill-switch** made PoC requirements (§6, §11).
- **Public-repo trade-off** (code exposure) and **`aid=` affiliate deep-link test** surfaced (§3, §12, Day 1).
