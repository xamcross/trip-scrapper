# API Contract (v1)

Shared contract for the backend (implements) and frontend (consumes). All money is **EUR integer
cents**; all dates are **ISO-8601** (`YYYY-MM-DD` for dates, RFC-3339 for timestamps). Base path `/api`.

## GET /api/deals

List discounted deals with filtering, sorting, pagination.

**Query parameters** (all optional)

| Param | Type | Default | Meaning |
|---|---|---|---|
| `dateFrom` | date | — | check-in ≥ dateFrom |
| `dateTo` | date | — | check-in ≤ dateTo |
| `priceMin` | int (cents) | — | currentPrice ≥ priceMin |
| `priceMax` | int (cents) | — | currentPrice ≤ priceMax |
| `destinationId` | string (CSV) | — | one or more destination ids |
| `category` | string | `GETAWAY` | open enum |
| `stayPattern` | string | `WEEKEND` | open enum |
| `sort` | enum | `discount_desc` | `price_asc`,`price_desc`,`discount_desc`,`checkin_asc` |
| `page` | int | `0` | zero-based |
| `size` | int | `24` | 1..100 (capped) |

**200 response**

```json
{
  "content": [
    {
      "id": "string",
      "destinationId": "paris",
      "destinationName": "Paris",
      "country": "France",
      "propertyName": "Hôtel Example",
      "checkIn": "2026-07-03",
      "checkOut": "2026-07-05",
      "nights": 2,
      "priceCents": 18900,
      "originalPriceCents": 23000,
      "discountPct": 18,
      "currency": "EUR",
      "category": "GETAWAY",
      "stayPattern": "WEEKEND",
      "channel": "WEB",
      "bookingUrl": "https://www.booking.com/hotel/...html?...",
      "lastSeenAt": "2026-06-27T03:14:00Z"
    }
  ],
  "page": 0,
  "size": 24,
  "totalElements": 137,
  "totalPages": 6,
  "sort": "discount_desc"
}
```

Response is cacheable: `Cache-Control: public, max-age=300` + `ETag` (so Cloudflare serves reads
without waking the backend).

## GET /api/facets

Drives the dashboard's data-driven filters.

```json
{
  "destinations": [{ "id": "paris", "name": "Paris", "country": "France", "slug": "paris" }],
  "categories": ["GETAWAY"],
  "stayPatterns": ["WEEKEND"],
  "priceRange": { "minCents": 6500, "maxCents": 92000 },
  "dateRange": { "from": "2026-07-03", "to": "2026-08-30" },
  "lastSuccessfulScrapeAt": "2026-06-27T03:21:00Z",
  "currency": "EUR"
}
```

## Errors

Consistent shape; `400` for validation, `404` unknown route, `500` server.

```json
{
  "timestamp": "2026-06-27T03:25:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "priceMin must be >= 0",
  "path": "/api/deals",
  "fieldErrors": [{ "field": "priceMin", "message": "must be >= 0" }]
}
```

## Health (ops)

`GET /actuator/health` (aggregate, includes Mongo) · `/actuator/health/liveness` · `/actuator/health/readiness`.

## Conventions

- Prices: integer **EUR cents** (never floats). `discountPct` is an integer percent.
- `bookingUrl` is a deep link out to booking.com (with the affiliate `aid` param when available).
- Enums (`category`, `stayPattern`, `channel`) are **open** (stored as strings) so new values
  (e.g. `MOBILE`, `WEEK_LONG`) need no schema change.
