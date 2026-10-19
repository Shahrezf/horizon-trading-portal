# backend (Spring Boot 3, Java 21)

The single gateway: the browser never talks to the database, CoinGecko, Plaid or
the AI service directly.

## Run

```bash
# from the repo root: start Postgres (and WireMock / AI service)
docker compose up -d db wiremock ai-service

cd backend
mvn spring-boot:run          # http://localhost:8080/api/v1/health
```

Swagger UI: http://localhost:8080/swagger-ui.html

## Test and format

```bash
mvn verify            # unit + Testcontainers integration tests (needs Docker running)
mvn spotless:apply    # format with Google Java Format
mvn spotless:check    # what CI runs
mvn -Powasp verify    # OWASP Dependency-Check (slow; also runs weekly in CI)
```

**Maven wrapper:** the first person to set up locally runs `mvn -N wrapper:wrapper`
and commits `mvnw`, `mvnw.cmd` and `.mvn/` so everyone uses the same Maven.

## Structure

Feature packages under `com.group6.horizon`: `auth`, `bank`, `wallet`, `market`,
`trade`, `portfolio`, `audit`. Each splits into `controller`, `service`,
`repository`, `dto`. Controllers hold no business logic; trade rules live in
`TradeService` so they can be unit tested without HTTP.

`config/SecurityConfig` is the deny-by-default baseline. Public endpoints:
`GET /api/v1/health`, `GET /api/v1/auth/csrf`, `POST /api/v1/auth/register`,
`POST /api/v1/auth/login`, actuator health and API docs. Everything else returns 401.

Money and quantities: `BigDecimal` in Java, `NUMERIC` in Postgres. Never `double`.

Migrations are **not** in this folder: they live in `/db/migrations` and are
packaged onto the classpath at build time.
