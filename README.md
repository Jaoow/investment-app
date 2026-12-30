# Investize

Investize is a Spring Boot REST API for tracking investment portfolios and simulating whole-unit contributions. The React web frontend is maintained separately.

The [contribution recommendation engine](docs/MOTOR-DE-RECOMENDACAO.md) is documented in Portuguese, including its scoring and allocation rules.

## Engineering review

The [engineering audit and improvement roadmap](docs/AUDITORIA-ENGENHARIA-2026-10-27.md)
documents the current architecture, verified fixes, performance measurements,
UI/UX review, security limitations and next incremental cycles for 100 users.

## Requirements and local setup

- Java 21 or a compatible newer JDK capable of compiling with `--release 21`.
- PostgreSQL for local application runs. H2 and Flyway are used by the automated tests.
- Maven (or the checked-in Maven wrapper).

### Local setup on Windows with Docker in WSL

From the repository root, create the ignored API environment file once:

```powershell
.\scripts\Setup-Local.ps1
.\scripts\Start-Database.ps1
```

The setup generates a random 64-byte Base64 JWT key without printing it and preserves
the existing environment file when rerun. Add your own `BRAPI_API_TOKEN` to the root
`.env.local` to test quotes and suggestions, then restart the API. An empty token
allows the application to start but does not guarantee provider access.
Never add API secrets to the frontend environment or commit the local file.

This isolated Compose project uses PostgreSQL 17 on `localhost:5433`, its own volume,
and API port `8086` so it does not interfere with other projects on `5432` or `8080`.
It does not reuse or baseline existing databases. Database credentials in the
example and Compose file are for this local-only service.

Keep the database terminal open and wait for the script to report that PostgreSQL
is ready. After Compose confirms database health, the script keeps a WSL process
attached; on this machine, detached containers alone do not prevent WSL from shutting down.
Start the API in another terminal:

```powershell
.\scripts\Start-Api.ps1
```

The Maven Spring Boot run configuration enables native access for the embedded
Tomcat process, preventing Java's native-access warning during local startup.

The API automatically imports `.env.local` as Java properties when started from
the repository root, including via the IDE with that working directory. Environment
variables override file values. Configure the separate frontend's development
proxy to forward `/api` to `http://localhost:8086`.

- Allowed frontend origins: `http://localhost:3000` and `http://127.0.0.1:3000`.
- API OpenAPI: `http://localhost:8086/v3/api-docs`.
- Register a new account in the frontend, then create a portfolio.
- Add movements, ceiling prices and allocations before simulating a contribution.
- Confirming a contribution is only a local review, never a movement or order.

Use Ctrl+C in each terminal to stop the apps. Stop only this database (preserving
its data) with:

```powershell
wsl.exe --cd "$PWD" --exec docker compose -f compose.local.yml stop postgres
```

### Alternative: existing PostgreSQL and explicit environment variables

Start PostgreSQL for local development. `docker-compose.yml` has no default secrets:
the database password and `JWT_SECRET_KEY` must be set, otherwise Compose stops with
an explicit error (this also applies to `docker compose config`). On Linux, load the
existing API environment file explicitly; Compose does not load `.env.local` by default:

```bash
docker compose --env-file .env.local up -d
```

The Compose file uses `POSTGRES_PASSWORD` when provided, or falls back to
`JDBC_DATABASE_PASSWORD` from `.env.local`. The checked-in local setup template
provides the latter. For a shell without an env file, set the values explicitly.

```powershell
$env:POSTGRES_PASSWORD = "<local database password>"
$env:JWT_SECRET_KEY = [Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
docker compose up -d postgres
```

Set the required environment variables before starting the app:

```powershell
$env:JDBC_DATABASE_URL = "jdbc:postgresql://localhost:5432/investmentdb"
$env:JDBC_DATABASE_USERNAME = "investmentuser"
$env:JDBC_DATABASE_PASSWORD = $env:POSTGRES_PASSWORD
$env:BRAPI_API_TOKEN = "<brapi API token>"
.\mvnw.cmd spring-boot:run
```

### Deploy to devices on the local network

On Linux with Docker Compose, create `.env.local` from `.env.example` if needed and
set a private `JWT_SECRET_KEY`. Then run from the repository root:

```bash
chmod +x scripts/deploy-local.sh
./scripts/deploy-local.sh
```

The command builds and starts PostgreSQL, the API, and the frontend, then prints the
address to open on another device connected to the same network. Run the same command
again (or pass `redeploy`) after changes to rebuild and redeploy. Use `status` to see
container state and `down` to stop the services; the database volume is preserved.
Only the frontend is published to the network on port 3000; the API and database
ports are limited to this computer. If automatic address detection selects the wrong
network interface, set `LAN_IP` to the computer's Wi-Fi/Ethernet IPv4 address.
Allow inbound TCP port 3000 in the computer's firewall if prompted, and ensure the
router does not have client/AP isolation enabled. This is for a trusted local network,
not public internet exposure.

The compose credentials are for local development only. Do not reuse them in a shared or production environment, and do not commit tokens or JWT keys.

Authentication requests are validated: registration requires a name (3–100 characters),
a valid e-mail and a password of 8–128 characters and at most 72 UTF-8 bytes. Login only enforces the upper bound,
so accounts created under the previous 6-character rule keep working.

Authenticated `GET /auth/me` returns the current profile. `PUT /auth/me` accepts
`{"name":"Investor Name"}` and updates only the authenticated user's name (3–100
characters); it does not change the email or password.

See [docs/AUTENTICACAO.md](docs/AUTENTICACAO.md) for the current account
contracts, intentionally unavailable external integrations, migration and
unresolved security and retention risks.

New accounts receive an optional first-steps guide. Authenticated `GET /auth/onboarding`
returns its account-scoped dismissal and completion state. `PUT /auth/onboarding/steps/{step}`
marks one of `PORTFOLIO`, `INVESTMENTS`, `EXPLORE_PORTFOLIO`, `GOALS`, `CONTRIBUTIONS`,
or `SETTINGS` complete (`PORTFOLIO` means the guide was started and `CONTRIBUTIONS` that a
simulation was calculated); `PUT /auth/onboarding/visibility` accepts
`{"dismissed": true}` or `{"dismissed": false}`. Updates are idempotent and affect only
the authenticated account. Existing accounts are initially dismissed by migration V18
and may open the guide from the frontend settings.

Flyway owns the PostgreSQL schema (`src/main/resources/db/migration`). V1 creates the initial schema for an empty database; V2 adds per-portfolio price ceilings; V3 adds portfolio shares. Hibernate validates the schema at startup. **Do not point this initial migration history at an existing database with tables/data without first reviewing and baselining that database.**

V12 introduces a market catalog and assigns existing portfolios to Brazil (BRL).
V13 links market portfolios to the Brazilian root; V14 stores foreign asset names
per portfolio without changing the existing B3 ticker catalog. V15 adds market-specific
asset targets, ceiling prices and contribution eligibility. The authenticated
`GET /v1/portfolio/{id}/markets` lists the root and linked contexts. Deleting the
root also deletes its linked market portfolios.

The foreign account API can open a market context and search assets, record
purchases and sales, list, edit and delete movements, and calculate current positions,
remaining invested cost and unrealized result in the market currency. It does not
place brokerage orders or convert currencies. `GET` and `PUT` on
`/v1/portfolio/{id}/market-account/settings` read and update targets, ceilings
and eligibility; omitted assets retain their settings. The existing suggestions
and sales-rebalance APIs use these settings and the market's quote provider.
Simulations use whole units and exclude taxes and costs. The existing Brazilian summary,
allocation and asset-preference endpoints are not foreign-market equivalents;
the foreign account currently has a separate overview and does not support all
Brazilian screens and features. Foreign assets are currently classified as equities;
additional instrument categories require extending their market-specific catalog.

The CotaTrack Stocks adapter is disabled by default. Enable it with
`investize.market-data.cotatrack-stocks.enabled=true` and
`investize.market-data.cotatrack-stocks.base-url` pointing to the CotaTrack REST
service (for example `http://localhost:9090`). The service itself must have its
Stocks feature enabled and a valid Twelve Data API key, configured on CotaTrack,
not in the frontend or URL. Consult CotaTrack's Stocks documentation for provider
quotas, feed coverage and data distribution rights. A configured provider is
required to create the corresponding market account and load its quotes. Existing
accounts can still be opened to inspect positions and movement history if the
provider is disabled or unavailable. Purchases, sales and settings for assets
already registered in that account can also be updated without the provider;
registering a new asset still requires it.

The adapter uses the CotaTrack REST service's caches rather than a second
application cache. It splits quote batches at 50 symbols, rejects missing,
wrong-market, wrong-currency or stale quotes, and surfaces provider failures.
Stock search returns catalog entries with any per-symbol quote errors separately.
It requests `includeQuotes=false` to avoid consuming quote credits; deploy a
CotaTrack REST version that supports this option.

The backend Docker build pins the compatible CotaTrack API revision in `Dockerfile`
and verifies the cloned commit, so Docker cannot silently reuse a cached, incompatible
API. When upgrading CotaTrack, update `COTATRACK_COMMIT` and its matching `COTATRACK_REF`.
Existing B3 provider and API behavior are unchanged.
The foreign overview displays the quote provider and observation time and allows
reference quotes up to `investize.market-data.reference-max-quote-age` (7 days by
default). Recommendations and rebalance simulations retain the stricter
`investize.recommendations.max-quote-age` (24 hours by default). Both paths reject
quotes CotaTrack marks stale; provider outages can still prevent valuation.
If reference quotes are unavailable, the overview retains holdings and invested
cost, returns `quoteError`, and leaves valuation fields null instead of inventing prices.

## Tests

```powershell
.\mvnw.cmd test
```

Tests use H2 with the same migrations. Movement and asset-setting integration tests
mock the market ticker provider so ticker registration does not depend on network
access. H2 checks do not replace PostgreSQL query-plan or concurrency validation.

## Minimal request observability

Every synchronous MVC request receives an `X-Correlation-ID` response header,
including requests rejected by authentication. A supplied canonical-format UUID
is accepted and normalized to lowercase; other values are replaced with a generated
UUID. Application logs include the ID through MDC, restored after each request.

The `investize.http.access` logger emits one JSON event per request to stdout:
`timestamp`, `event`, `correlationId`, `method`, `route`, `status`, `durationMs`.
`route` is the Spring mapping template, never the raw URL; requests rejected before
handler resolution use `UNMAPPED`. Headers, bodies, query strings and share tokens
are not included in this access event. Other application/error logs retain their
text format with the correlation ID; this is not distributed or asynchronous tracing.
Existing application logs still require their own privacy review.

`GET /v1/health` returns `{"status":"UP"}` to authenticated users and HTTP 401 to
anonymous callers, preserving the existing security policy. It is process liveness,
not PostgreSQL readiness or a market-provider availability check. Use an authenticated
monitor if required; retention, aggregation and alerting remain deployment concerns.

## Web frontend

The mobile-first React SPA is maintained in a separate repository and is not
included in this API's commits. It consumes this API; contribution confirmation
only reviews a simulation and does not create a movement or submit an order.
For local development, point its API proxy at `http://localhost:8086` and use one
of the configured CORS origins. Never expose the market-data token or JWT signing
key in frontend environment variables.

## API capabilities

- JWT authentication and portfolio CRUD under `/auth` and `/v1/portfolio`.
- Portfolio holdings/movements and XLSX import under `/v1/portfolio/{portfolioId}/movement`.
  Movement history supports pagination. The SPA requests 25 rows with stable ordering:
  `GET .../movement?page=0&size=25&sort=date,desc&sort=id,desc`.
  Page numbers are zero-based. Offset pages are deterministic for an unchanged
  dataset, not a snapshot across concurrent writes.
  Optional `search` (ticker substring), `type` (`BUY`, `SELL` or
  `POSITION_ADJUSTMENT`), `from` and `to` (inclusive ISO dates) filter the
  history. `GET .../movement/summary` accepts the same filters and returns the
  count and gross purchase/sale totals, excluding operation costs and adjustments
  from those monetary totals.
  The internal movement template is available at
  `GET /v1/portfolio/{portfolioId}/movement/import-template?type=movements` and
  is imported with `POST .../movement/import`. A current-position template,
  containing `Ticker`, `Quantidade` and `Preço médio`, is available with
  `type=positions` and imported with `POST .../movement/position-import`.
  Position imports replace the portfolio's existing movements with a snapshot
  represented by dated buy movements; the B3 import remains a separate flow.
- Atomic position corrections use `GET /v1/portfolio/{portfolioId}/positions/{ticker}`
  to read exact `quantity`, `totalCost` and portfolio-wide `revision`, followed by
  `PUT` on the same endpoint with `quantity`, `totalCost`, `expectedRevision`,
  `requestId` (UUID) and mandatory `reason` (up to 500 characters).
  Send the remaining acquisition cost, not market value or a rounded average price.
  Targets accept up to eight decimal places; the editor requires explicit
  correction of higher precision rather than silently rounding. Audit records
  preserve previous remaining costs to 16 decimal places. Partial sales deduct
  proportional cost at that precision, avoiding negative rounding residues.
  Reuse the same UUID and payload when retrying an uncertain response; an identical
  retry returns the original result without another adjustment. A changed payload
  using that UUID or a stale revision returns HTTP 409.
  One transaction records a `POSITION_ADJUSTMENT` with previous/target values,
  author and timestamp; purchases and sales remain distinct. All financial
  writers serialize on the portfolio row. Adjustments take effect today in
  `America/Sao_Paulo`; future-dated operations on that ticker prevent adjustment.
  After the first adjustment, historical edits/deletions and destructive position
  imports are blocked for the portfolio. New trades/B3 imports cannot precede
  an adjustment on their ticker. Invalid historical ledgers require separate
  reconciliation, not silent rewriting.
  **Deployment:** apply additive migration V11 and deploy API/SPA together.
  Old API instances must not keep writing or reading once adjustments are used;
  rolling back to code unaware of `POSITION_ADJUSTMENT` is not supported.
  Existing synthetic BUY/SELL corrections are not automatically reclassified.
- Category/asset targets under `/v1/portfolio/{portfolioId}/allocations`.
- Current quote endpoint `GET /v1/quotes?ticker=...`.
- Portfolio overview accepts `includeQuotes=false` for detail screens that
  already request one asset separately, avoiding market-data requests for every
  holding.
- Per-portfolio ceiling CRUD at `/v1/portfolio/{portfolioId}/assets/{tickerSymbol}/ceiling`.
- Authenticated manual ticker registration at `POST /v1/ticker/register` with
  `{"symbol":"ITUB4","category":"EQUITIES"}`. Categories also include
  `REAL_ESTATE_FUNDS` and `BDRS`. This is a shared catalog; users can add a symbol
  but cannot overwrite its existing category or global metadata. Manual registration
  does not verify exchange/provider availability.
- Consolidated configured tickers, effective portfolio target percentages and
  ceiling prices at `GET /v1/portfolio/{portfolioId}/asset-settings`, independent
  of market-data availability.
- Paginated ceiling audit trail at
  `GET /v1/portfolio/{portfolioId}/assets/{tickerSymbol}/ceiling/history?page=0&size=10`.
  Changes and removals are recorded atomically, newest first; saving the same
  numeric value does not create another event. Removing and recreating a ceiling
  preserves its history. V4 seeds existing ceilings as `BASELINE` events dated
  at migration time, not their unknown original creation dates. History is private
  to the portfolio owner and removed if the portfolio is deleted.
- Contribution simulation via `POST /v1/portfolio/{portfolioId}/suggestions` with `{"amount": 1000.00, "currency": "BRL"}`.
- Read-only, revocable portfolio links under `/v1/portfolio/{portfolioId}/shares`, with a public snapshot at `/public/portfolio-shares/{token}`.

To create a share, send `expiresAt` as a future ISO-8601 instant and set `includeValues` only when the owner consents to disclosing position quantities, quotes and market values. When `includeValues` is false, the public snapshot contains ticker symbols only, without quantities or quote/value fields. For example: `{"expiresAt":"2030-01-01T00:00:00Z","includeValues":false}`. Public share responses are marked `Cache-Control: no-store`; protect the token-bearing URL in all upstream proxy and observability logs.

The suggestion endpoint returns whole units, estimated value split into rebalancing and redistributed portions, residual amount with its reason, projected gap, reasons, quote source/time and excluded-asset reasons. Assets are ordered only by projected gap to the target (gaps within `investize.recommendations.gap-tie-tolerance-pp`, 0.10 p.p. by default, are tie-broken by ceiling discount) and purchases never exceed an asset's gap or its class limit. The legacy `score` and `recommendationLevel` keys are deprecated and always `null`. It is a simulation only: it does not create movements, place orders, or include costs/taxes. It blocks the calculation if required market data for a held position is missing, lacks timestamps, or is older than the configured freshness limit (`investize.recommendations.max-quote-age`, 24 hours in production), listing the affected tickers; quotes above the portfolio-specific ceiling are never eligible. See [docs/MOTOR-DE-RECOMENDACAO.md](docs/MOTOR-DE-RECOMENDACAO.md).

Allocation percentages are decimal values with two fractional digits. Partial targets
are allowed: category targets must total **at most 100%**, and asset targets within
each category must also total **at most 100%**, including zero-target categories.
The unassigned percentage is not redistributed automatically. `PUT /allocations` with
an empty array clears all saved category and asset targets; `POST /allocations` still
requires at least one category. Invalid replacements are rejected before existing
allocations are removed. The effective asset target
is the product of category and within-category percentages.
Summary profit percentages are calculated as `profit * 100 / invested`, rounded
to two decimal places only at the end. A zero investment produces a zero percentage,
independently of its decimal scale; this is not time-weighted investment performance.
Recommendations prioritize projected allocation gaps and respect both asset and class targets.
The ceiling filters candidates and breaks equal-gap ties; daily price changes do not affect the allocation.
See the [recommendation engine guide](docs/MOTOR-DE-RECOMENDACAO.md) for the calculation and legacy response fields.
Quote-cache TTL/size and the maximum quote age are configurable in `application.properties`.

## Market data and limitations

The market adapter uses brapi.dev's documented v2 quote endpoint and Bearer authentication; cache entries include the complete query key. The app requires a market timestamp for recommendations and does not present a quote without one as fresh. The API provider and its data are not a direct B3 integration. Confirm the provider's current terms, licensed display/storage rights, plan limits and commercial-use conditions before a public/commercial launch. No undocumented API quotas or prices are assumed here.

No direct B3/custodian holdings synchronization is implemented. XLSX movement
and current-position imports remain manual and reject malformed rows instead of
silently importing a partial portfolio. Recommendations are informational and
do not constitute financial advice.

## Security and sharing

Portfolio-scoped read/write cases verify the authenticated user owns the portfolio. Shared links are read-only, store only a SHA-256 hash of a random token, require an owner-selected expiration, and omit values unless the owner opts in. A shared snapshot exposes holdings (ticker and quantity); when values are opted in, it also includes fresh quote and value fields. It never includes owner identity, movement history, or portfolio ID.
