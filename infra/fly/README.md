# fly.io provisioning — cheapest config (4-hour-job aware)

Provisions the **backend read API** on fly.io for the lowest possible cost, given that the daily scrape can take **up to ~4 hours**.

## The one idea that makes it cheap

**The 4-hour scrape does not run on the fly machine.** A long job on fly would keep the machine awake ~4h/day and dominate the bill. Instead:

```
GitHub Actions runner (free, ≤6h job)          fly.io machine (this folder)
  └─ runs the ≤4h scrape, slowly                  └─ stateless READ API only
  └─ writes results to ───────► MongoDB Atlas ◄──── serves /api/deals, /api/facets
                                    ▲                  └─ SUSPENDED (≈$0) when idle
                                    │
                       Cloudflare caches reads, so the
                       machine is woken only on a cache miss
```

The fly machine is **suspended almost all the time** → essentially $0 compute. It wakes for the occasional cache-missed read, serves it, and suspends again.

### Where the scrape writes (recommended: directly to Atlas)

Prefer having the scraper **write to MongoDB Atlas directly** — the fly machine is then *never* involved in ingestion.

- **Java scraper** (if TS-001 picks Java): it's a second entrypoint of the backend that **reuses the shared persistence module** (domain model + `dedupKey` upsert) and writes to Atlas.
- **Non-Java scraper** (Node/Python): still **write to Atlas directly** via the native driver (optionally into a staging collection the API reads). Avoid POSTing to the fly machine — a single big batch POST to a cold, scale-to-zero machine invites request-timeout + partial-write/duplicate problems. If you *must* POST, chunk it (~500/req), token-auth a `/internal/ingest`, make each chunk idempotent on `dedupKey`, and pre-warm with one cheap request first.

> **Index ownership (avoid two-writer races):** create the `dedupKey` unique index + TTL index **once** (from the scrape job or a migration) and set `spring.data.mongodb.auto-index-creation=false` in the API, so the API and scraper don't race to build conflicting indexes.

## Files

| File | Purpose |
|---|---|
| `fly.toml` | The cheapest viable machine config (scale-to-zero, smallest shared CPU, stateless). |
| `provision-and-deploy.sh` | Run-it-yourself script (the assistant can't access your fly account). |

## Cost levers (all applied)

| Lever | Setting | Effect |
|---|---|---|
| Scale-to-zero | `auto_stop_machines="suspend"`, `min_machines_running=0` | $0 CPU/RAM while suspended (most of the time). |
| Single machine | `fly deploy --ha=false` | No standby clone (fly defaults to 2). |
| Smallest preset | `shared-cpu-1x`, `512mb` | Lowest per-second rate that runs a JVM safely. |
| No volume | (stateless; data lives in Atlas) | No storage charge; machine can suspend freely. |
| Shared IPv4 | `fly ips allocate-v4 --shared` | Free; a dedicated v4 is ~$2/mo. |
| Single region | `primary_region="cdg"` | No multi-region duplication; near Atlas EU. |
| Cloudflare in front | (cache reads, enforce HTTPS) | Origin rarely woken → minimal awake-time + egress. |

**Estimated fly cost: ~$0–2/month.** (A suspended machine is $0 CPU/RAM but still bills ~$0.05–0.10/mo for its root-filesystem image; the rest is the few seconds/day it's actually awake.)

## Backend config this provisioning assumes (set in the `prod` profile)

```properties
# Graceful shutdown — REQUIRED; SIGTERM + kill_timeout=30 alone do nothing without this
server.shutdown=graceful
spring.lifecycle.timeout-per-shutdown-phase=20s

# Health check target — actuator health must be exposed UNAUTHENTICATED
management.endpoints.web.exposure.include=health
management.endpoint.health.show-details=never

# Don't let the API build indexes (the scrape job/migration owns them)
spring.data.mongodb.auto-index-creation=false
```

Also cap the Mongo pool in the `MONGODB_URI` (Atlas M0 allows ~500 connections; a churning suspend/resume machine plus the scrape writer can thrash it):

```
...&maxPoolSize=5&minPoolSize=0&maxIdleTimeMS=60000
```

## Run it

```bash
export MONGODB_URI="mongodb+srv://USER:PASS@CLUSTER/tripscrapper?retryWrites=true&w=majority&maxPoolSize=5&minPoolSize=0&maxIdleTimeMS=60000"
infra/fly/provision-and-deploy.sh
```

Then verify:

```bash
fly status --app tripscrapper-api    # STATE should go to 'suspended' after idle
fly ips list  --app tripscrapper-api # the IPv4 should say 'shared', not 'dedicated'
```

## Go even cheaper (optional)

- **GraalVM native image (TS-501):** set `fly.toml` memory to `256mb`. A native read-API uses tens of MB and cold-starts in ~50 ms (vs ~2 s for the JVM), lowering both the per-second rate and wake latency. Best $/performance, at the cost of a more involved build. **Don't run the plain JVM in 256mb** — it will OOM.
- **`auto_stop_machines = "stop"`** instead of `"suspend"`: use only if fly reports the machine type can't suspend. Same $0-while-idle, but ~2 s cold start instead of sub-second.

## Gotchas

- **Verify it actually suspends.** A single machine with `min_machines_running=0` should suspend when idle; confirm with `fly status`. If it stays started, check nothing is pinging it. Build the data-freshness alarm as a **dead-man's-switch on Atlas data age** (TS-605), **not** an HTTP ping to fly — a ping would keep waking the machine and break the cost model.
- **HTTPS is enforced at Cloudflare**, not at fly (we removed `force_https` so the health check isn't bounced by an edge 301 on wake). Set CF SSL to Full/Strict + Always-Use-HTTPS, and lock the origin to Cloudflare.
- **Don't put the scraper here.** If a future change moves the 4h job onto fly, this cost model breaks. Keep ingestion on the runner.
