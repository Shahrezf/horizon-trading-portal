# Deployment (task T6, owner Dev)

All free tier. Set up early so integration is tested on the real stack.

| Piece      | Host                        | Settings                                                                                        |
| ---------- | --------------------------- | ----------------------------------------------------------------------------------------------- |
| Frontend   | Vercel                      | Root directory `frontend`. Env: `BACKEND_URL=https://<backend>.onrender.com`                    |
| Backend    | Render web service (Docker) | Root directory blank, Dockerfile path `backend/Dockerfile`. Health check `/api/v1/health`       |
| AI service | Render web service (Docker) | Root directory `ai-service`                                                                     |
| Database   | Neon (Postgres 16)          | Copy the JDBC URL into Render as `DB_URL`, `DB_USER`, `DB_PASSWORD` (append `?sslmode=require`) |

Backend env on Render: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SIGNING_KEY`,
`TOKEN_ENCRYPTION_KEY`, `COINGECKO_API_KEY`, `PLAID_CLIENT_ID`, `PLAID_SECRET`,
`PLAID_ENV=sandbox`, `AI_SERVICE_URL`, `FRONTEND_ORIGIN`. Leave `SECURE_COOKIES` unset (defaults to true).

## Known free-tier behaviour

- Render free services sleep after 15 minutes idle and take about a minute to wake.
  While waking, Render serves an HTML page; the frontend API client turns that into
  "server is starting up". Open the backend health URL a couple of minutes before demos.
- Render gives 750 free instance hours per workspace per month, shared by the backend
  and AI service.
- Neon suspends compute after 5 minutes idle; first query after that is slower.
  Use a Neon branch for test runs to protect the 100 CU-hour monthly allowance.
- CoinGecko Demo: 100 calls/min, 10,000/month (about 330/day). Local dev uses the
  WireMock stub in `infra/wiremock`, never the real key.

## First check on the deployed stack

1. Open the Vercel URL: the home page should say "Backend: UP".
2. `GET <vercel-url>/api/v1/auth/csrf` sets an `XSRF-TOKEN` cookie on the Vercel domain.
3. Then follow the six-step integration test in the tech stack plan.
