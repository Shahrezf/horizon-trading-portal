# backend (Spring Boot 3, Java 21)

The single gateway: the browser never talks to the database, CoinGecko, Unit, Alpaca or
the AI service directly.

## Run

```bash
# from the repo root: start Postgres (and WireMock / AI service)
docker compose up -d db wiremock ai-service

cd backend
set -a; . ../.env; set +a  # Spring Boot doesn't read .env itself; JWT_SIGNING_KEY is required
./mvnw spring-boot:run      # Windows: mvnw spring-boot:run
# then open http://localhost:8080/api/v1/health
```

Most people don't need this: `docker compose up --build -d` from the repo root runs the backend
with `.env` already loaded (see the root [README](../README.md)). Run it this way only to work on
the backend with a debugger or quick restarts.

Swagger UI: http://localhost:8080/swagger-ui.html (only when `API_DOCS_ENABLED=true`, as in the
local Docker stack)

## Test and format

```bash
./mvnw verify            # unit + Testcontainers integration tests (needs Docker running)
./mvnw spotless:apply    # format with Google Java Format
./mvnw spotless:check    # what CI runs
./mvnw -Powasp verify    # OWASP Dependency-Check (slow; also runs weekly in CI)
```

**No Maven install needed.** Use the wrapper: `./mvnw` on Mac/Linux, `mvnw` on
Windows. The first run downloads Maven 3.9.11 automatically. Only Java 21 is required.

## Structure

Feature packages under `com.group6.horizon`: `auth`, `bank`, `wallet`, `market`,
`trade`, `portfolio`, `watchlist`, `audit`, `admin`, `demo` and `mail`, plus `config` and
`common`. Inside a feature: `XController`, `XService`, `XRepository`, `dto/` (records) and
entities. Controllers hold no business logic; trade rules live in `TradeService` and
`ConversionService` so they can be unit tested without HTTP.

`config/SecurityConfig` is deny-by-default and stateless. Public endpoints: health, CSRF,
register, login, refresh, logout, verify email, forgot and reset password, actuator health and
(locally) API docs. `/api/v1/admin/**` needs the ADMIN role. Everything else needs a session.
`EndpointSecurityIntegrationTest` checks every endpoint against these rules and fails if a new
endpoint is not listed there (T20).

Money: the wallet is an append-only ledger (`ledger_entries`). Trades fill at live CoinGecko
prices against it; Unit and Alpaca are sandboxes for the bank link and deposits only. See the
"Funding design" and "Trading design" sections in `docs/Horizon_Demo_Roadmap.md`.

Money and quantities: `BigDecimal` in Java, `NUMERIC` in Postgres. Never `double`.

Migrations are **not** in this folder: they live in `/db/migrations` and are
packaged onto the classpath at build time.
