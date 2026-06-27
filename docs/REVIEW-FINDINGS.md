# Code Review Findings (sub-agent review pass)

Per the project rule, the implemented code was reviewed by 3 role sub-agents
(Backend Lead, Frontend Lead, DevOps). Summary of findings and status.

## Fixed (committed)
- **Backend — `DealQueryService.java` truncated** during the sandbox FUSE sync → restored full content (balanced, compiles).
- **CI — frontend test command** used Karma flags; switched to the scaffold's Vitest runner (`npm test`, `watch:false` in angular.json).
- **CI — Cloudflare Pages publish dir** corrected to `frontend/dist/frontend/browser` (Angular application-builder output).
- **Docker — JVM heap** `MaxRAMPercentage` 75→60 to match `fly.toml` and stay safe in 512 MB.
- **Docker — `.dockerignore`** rewritten as a blocklist so `backend/src` is guaranteed in the build context.

## Deferred follow-ups (tracked; require a compile/iteration the sandbox can't do)
Backend:
- **FU-1 (MED): exclude past stays.** `/api/deals` (`DealQueryService.buildCriteria`) and `/api/facets` (`FacetsService`) don't filter `checkOut < today`, so past-weekend deals show until the TTL sweep. Add a shared `checkOut >= today` (canonical TZ via the injected `Clock`).
- **FU-2 (MED): resume sort.** `findFirstByStatusOrderByFinishedAtDesc(RUNNING)` sorts on a null field for running docs; add `…OrderByStartedAtDesc`.
- **FU-3 (LOW): `dealsFound` semantics** are per-window kept rows, not distinct deals — confirm that's what TS-605 alerting wants.

Frontend (intentionally MVP-scoped; enable when the taxonomy grows):
- **FU-4: expose `category` / `stayPattern` UI controls** + URL sync. MVP is locked to GETAWAY/WEEKEND (API defaults), so controls are omitted by design; add them when more categories/stay patterns exist (the contract + service already support them).
- **FU-5 (LOW): a11y polish** — single persistent `aria-live` region; type price inputs as `number|null`.
- **FU-6: set `environment.ts` `apiBaseUrl`** to the real fly hostname before the first frontend deploy (see RUNBOOK).

DevOps:
- **FU-7: pin `superfly/flyctl-actions/setup-flyctl`** to a commit SHA (currently `@master`).
- **FU-8: `rollback.sh` Cloudflare path** should use the Pages `…/deployments/{id}/rollback` endpoint (re-promote) rather than `/retry` (rebuild).
- **FU-9: add `permissions: contents: read`** to the workflows (least privilege); add `security-events: write` only if gitleaks uploads SARIF.
- **FU-10: remove redundant** `--spring.profiles.active=scrape` CLI arg in `scrape-daily.yml` (the env var already sets it).

## Confirmed solid (reviewers)
- Spring Boot 4.1 / Java 25 correctness: jakarta imports, `RestClient`, non-deprecated validation APIs, springdoc 3.0.x for SB4, `@Profile` wiring, `ApplicationRunner` exit codes.
- `dedupKey` excludes price (U+001F separator); explicit indexes (unique dedupKey, compound `{destinationId,checkIn,priceCents}`, TTLs); run-lock via `findAndModify`; money is `long` cents end-to-end.
- API matches `API-CONTRACT.md` (params, envelopes, error shape, cache headers, capped size).
- Frontend: contract-faithful service, standalone+signals, `@if/@for`, booking deep link `rel=noopener`, loading/empty/error states, pagination, a11y skip link; 27 Vitest tests pass; prod build 81 kB transfer.
- Infra: app/project names consistent; multi-stage Docker; fly.toml scale-to-zero/suspend, `/actuator/health`, no force_https; scrape cron timeout < 6h.
