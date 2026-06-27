# TripScrapper — backend

One Spring Boot **4.1** / **Java 25** application that serves **both**:

- the **public read API** (default / "web" mode) — `GET /api/deals`, `GET /api/facets`; and
- the **ingestion / scrape job** (Spring profile `scrape`) — runs the pipeline once and exits.

Both modes share one domain + persistence layer (the `dedupKey` upsert is reused by
the scrape job exactly as the API reads it).

## Prerequisites

- **JDK 25** (LTS) — the project targets Java 25.
- **Maven 3.9+** (the multi-stage Dockerfile uses `maven:3.9-eclipse-temurin-25`).
- **MongoDB** — local for dev, or MongoDB Atlas M0 in prod. Provide the connection
  string via the `MONGODB_URI` environment variable.
- **Docker** — only for the Testcontainers integration test (`*IntegrationTest`).
  The pure unit tests need no Docker.

## Key versions (verified against official sources, June 2026)

| Component | Version | Why |
|---|---|---|
| Spring Boot | **4.1.0** (GA 2026-06-10) | Spring Framework 7, Jakarta EE 11; supports Java 17–26. |
| Java | **25** (LTS) | Newest LTS; virtual threads enabled. |
| springdoc-openapi | **3.0.3** | The **3.0.x** line targets Spring Boot 4.x / Spring Framework 7. The 2.8.x line stays on Spring Boot 3.5.x and is **not** compatible. (github.com/springdoc/springdoc-openapi releases) |
| Spring Data MongoDB / Testcontainers / JUnit / Mockito | managed by the SB 4.1 BOM | Unpinned on purpose so they track the parent. |

## Run — web mode (public read API)

```bash
export MONGODB_URI="mongodb://localhost:27017/tripscrapper"
export CORS_ALLOWED_ORIGINS="http://localhost:4200"      # comma-separated
./mvnw spring-boot:run
# or, after a build:
java -jar target/tripscrapper-backend-0.1.0.jar
```

- API: `http://localhost:8080/api/deals`, `http://localhost:8080/api/facets`
- Health: `http://localhost:8080/actuator/health` (+ `/liveness`, `/readiness`)
- Swagger UI (non-prod): `http://localhost:8080/swagger-ui.html`
- On first start (non-`prod`), the app **seeds** 10 destinations + one
  WEEKEND/GETAWAY/WEB profile each (idempotent — only when collections are empty)
  and **creates indexes explicitly** (auto-index-creation is off).

## Run — scrape mode (daily ingestion job)

```bash
export MONGODB_URI="mongodb://localhost:27017/tripscrapper"
export SCRAPE_SOURCE=fixture            # 'fixture' (default) or 'bookingcom'
java -jar target/tripscrapper-backend-0.1.0.jar --spring.profiles.active=scrape
echo "exit code: $?"                    # 0 ok · 1 run failed · 2 lock not acquired
```

- No HTTP server starts (`spring.main.web-application-type=none`).
- Acquires a **Mongo run-lock** (auto-expiring `findAndModify` lease) so overlapping
  cron fires can't double-run.
- Iterates enabled `SearchProfile`s × the next 8 weekend windows, calls the
  `DealSource` → `DiscountFilter` → dedup upsert, and writes a `ScrapeRun` with
  `perProfileCounts`. Per-profile failures are isolated; progress is persisted after
  each profile so a crashed run is **checkpoint-resumable**.
- This is what the GitHub Actions runner executes daily; it writes to Atlas directly
  (the fly machine is never woken for ingestion — see `infra/fly/README.md`).

## How the fixture source works (runs end-to-end today)

`DealSource` is the swappable ingestion port. Two implementations:

- **`FixtureDealSource`** (default, `tripscrapper.scrape.source=fixture`) — loads
  `src/main/resources/fixtures/deals-<destinationId>.json`, stamps the active
  Fri→Sun window's dates onto each property template, normalizes the source
  currency to **EUR integer cents** (`CurrencyNormalizer`), and builds the
  booking.com deep link. A missing fixture = a legitimate zero-results case.
  Bundled fixtures cover Paris (incl. GBP + USD multi-currency examples), Rome,
  Barcelona (incl. CHF), and Amsterdam (zero-results).
- **`BookingComDealSource`** (`tripscrapper.scrape.source=bookingcom`) — a
  compiling **skeleton** pending the TS-001 feasibility spike. It builds the real
  search URL per profile+window (testable, no network) but its `parse`/`normalize`
  steps are stubbed with TODOs and `fetch` throws. It uses `RestClient` (never
  `RestTemplate`). **Do not enable until TS-001/TS-002 sign off.**

Select the source via `tripscrapper.scrape.source` (or the `SCRAPE_SOURCE` env var
in the `scrape` profile).

## Configuration

All config lives in `application.yml` (+ `application-prod.yml`, `application-scrape.yml`)
and is bound to typed `tripscrapper.*` properties. Notable env vars:

| Env var | Meaning | Default |
|---|---|---|
| `MONGODB_URI` | Mongo connection string (put Atlas pool caps here) | `mongodb://localhost:27017/tripscrapper` |
| `CORS_ALLOWED_ORIGINS` | comma-separated allowed origins for `/api/**` | `http://localhost:4200` |
| `SERVER_PORT` | HTTP port | `8080` |
| `SPRING_PROFILES_ACTIVE` | `prod` on fly; `scrape` for the job | (none = web/dev) |
| `SCRAPE_SOURCE` | `fixture` or `bookingcom` (scrape profile) | `fixture` |

`tripscrapper.*` knobs (see `application.yml`): `weekend.horizon` (default 8),
`discount.min-pct` (10) / `discount.category` (GETAWAY), `deal.stale-after-days`
(3), `scrape.lock-ttl-minutes` (30), `scraperun.retention-days` (30).

### Profiles & index ownership

- **`prod`** (fly read API): `server.shutdown=graceful`, actuator exposes
  `health` only, Swagger UI off, and the app does **not** create indexes or seed —
  index/seed ownership belongs to the scrape job / migration to avoid two-writer
  races (`spring.data.mongodb.auto-index-creation=false` everywhere).
- **non-`prod`** (local dev, `scrape`): the `IndexInitializer` creates the unique
  `dedupKey` index, the compound `{destinationId, checkIn, priceCents}` index, and
  the `staleAfter` / `expiresAt` / lock TTL indexes (all idempotent), and the
  `DataSeeder` seeds destinations + profiles.

## Tests

```bash
./mvnw test
```

- Unit: `WeekendWindowGenerator` (month/year/DST boundaries), `DiscountFilter`,
  `DedupKeys`, `CurrencyNormalizer`, `FixtureDealSource`, upsert idempotency
  (mocked `MongoTemplate`).
- Web layer: `DealControllerTest` via MockMvc (filtering, sort, validation, the
  exact error-body shape, cache headers/ETag). Uses `@MockitoBean` (the SB 4.x
  replacement for the removed `@MockBean`).
- Integration: `DealPersistenceIntegrationTest` — **Testcontainers MongoDB**;
  exercises the repository, the dedup upsert (insert vs price-only update,
  idempotency, unique-index rejection), and asserts the explicit indexes exist.
  Requires Docker.

## API contract

Implements `docs/API-CONTRACT.md` exactly: the `GET /api/deals` envelope
(`content/page/size/totalElements/totalPages/sort`), the `GET /api/facets` shape
(incl. `lastSuccessfulScrapeAt`), and the error body
(`timestamp/status/error/message/path/fieldErrors`). All money is EUR integer
cents; `discountPct` is an integer percent computed server-side.
