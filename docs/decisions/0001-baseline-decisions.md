# ADR 0001: Baseline decisions where the plans disagreed

Status: accepted (baseline setup)

The Tech Stack plan and the Software Development plan disagreed in a few places.
The Software Development plan is the newer document, so it wins unless noted.

| Topic                          | Tech Stack plan                                                         | Software Dev plan                                     | Decision                                                                                                                   |
| ------------------------------ | ----------------------------------------------------------------------- | ----------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------- |
| Repo layout                    | `/frontend /backend /ai-service /infra`                                 | `frontend/ backend/ ai-service/ db/migrations/ docs/` | Software Dev layout, plus `infra/` kept for local WireMock stubs only                                                      |
| Flyway owner                   | Shahrez                                                                 | Dmytro (T3)                                           | Dmytro                                                                                                                     |
| First integration test, step 5 | Real advisor query to FastAPI                                           | FastAPI stubbed in v1                                 | Step 5 calls the **v1 stub** (`source: "stub"`)                                                                            |
| AI fallback chain              | Timeout falls back to LLM, then template; diagram hangs LLM off FastAPI | Timeout returns fallback message                      | FastAPI falls back model → LLM internally. Spring Boot's 5 s timeout returns a template (`source: "template"`) and logs it |
| `price_snapshots`              | Required for NFR-05 fallback                                            | Missing from T3 list                                  | Added to T3 (see `db/README.md`)                                                                                           |
| Custom-domain fallback         | "Needs paid Render instance"                                            | n/a                                                   | Render Free supports custom domains; the only cost is the domain itself                                                    |

Other baseline choices:

- Spring Boot 3.5 / Java 21, Maven (with wrapper to be added by first local setup).
- Next.js 16.4 App Router with `src/`; `next lint` was removed in Next 16, so ESLint runs directly. (Started on 15.5.4; moved to 16.4.2 for CVE-2025-66478 and the PostCSS advisories.)
- CSRF: `CookieCsrfTokenRepository.withHttpOnlyFalse()`. The CSRF cookie is the one
  cookie JavaScript can read, by design; auth cookies stay HttpOnly (NFR-01).
- `require_code_owner_reviews` stays off until every teammate's GitHub handle is
  in `CODEOWNERS`, otherwise the only code owner could never get their own PRs approved.
