# frontend (Next.js, TypeScript, Tailwind)

## Run

```bash
cd frontend
npm install            # first time: commit the generated package-lock.json
npm run dev            # http://localhost:3000
```

The home page shows "Backend: UP" when the `/api/*` rewrite reaches Spring Boot
(set `BACKEND_URL` if the backend is not on `http://localhost:8080`).

## Scripts

| Script                 | What it does                                                      |
| ---------------------- | ----------------------------------------------------------------- |
| `npm run lint`         | ESLint (Next.js rules + Prettier compatibility)                   |
| `npm run format`       | Prettier write                                                    |
| `npm run format:check` | What CI runs                                                      |
| `npm run typecheck`    | `tsc --noEmit`                                                    |
| `npm run gen:api`      | Regenerates `src/lib/api/schema.d.ts` from `../docs/openapi.yaml` |

Run `npm run gen:api` and commit the result whenever `docs/openapi.yaml` changes.
CI fails if the committed types drift from the contract (NFR-10).

## Structure

- `src/app/(auth)`, `(onboarding)`, `(app)`: route groups. Everything under
  `(app)` gets the shared shell with the disclaimer.
- `src/components/`: shared pieces (app shell, disclaimer banner, later the
  order review modal).
- `src/lib/api/client.ts`: the only way to call the backend. Never call
  `fetch` directly from components.

shadcn/ui is added in T5 with `npx shadcn@latest init`.
