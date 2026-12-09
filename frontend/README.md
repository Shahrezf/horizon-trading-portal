# frontend (Next.js, TypeScript, Tailwind)

## Run

```bash
cd frontend
npm ci                 # exact versions from package-lock.json
npm run dev            # http://localhost:3000
```

`/api/*` is rewritten to Spring Boot (set `BACKEND_URL` if the backend is not on
`http://localhost:8080`). A quick check: http://localhost:3000/api/v1/health answers `UP`.

## Scripts

| Script                 | What it does                                                      |
| ---------------------- | ----------------------------------------------------------------- |
| `npm run lint`         | ESLint (Next.js rules + Prettier compatibility)                   |
| `npm run format`       | Prettier write                                                    |
| `npm run format:check` | What CI runs                                                      |
| `npm run typecheck`    | `tsc --noEmit`                                                    |
| `npm test`             | Vitest unit tests (`src/**/*.test.ts`)                            |
| `npm run build`        | Production build (CI runs it)                                     |
| `npm run gen:api`      | Regenerates `src/lib/api/schema.d.ts` from `../docs/openapi.yaml` |

Run `npm run gen:api` and commit the result whenever `docs/openapi.yaml` changes.
CI fails if the committed types drift from the contract (NFR-10).

## Structure

- `src/app/(auth)`, `(onboarding)`, `(app)`: route groups. Everything under
  `(app)` gets the shared shell with the disclaimer.
- `src/components/`: shared pieces (app shell, disclaimer banner, guided tour,
  trade panel and order review, charts, providers for session, theme and currency).
- `src/components/ui/`: shadcn/ui primitives (radix-nova style, see
  `components.json`). Add more with `npx shadcn@4.23.0 add <name>`, then pin
  any new dependency it installs to an exact version.
- `src/lib/api/client.ts`: the only way to call the backend. Never call
  `fetch` directly from components. It adds the CSRF header, refreshes the
  session once on a 401, and waits out a sleeping backend on reads.
- `src/lib/api/use-api.ts`: `useApi(path)` loads data, can poll, and reloads
  after any successful write (`data-changed.ts`), so every figure stays in step.
- `src/lib/`: money maths and formatting (`amounts.ts`, `currency.ts`,
  `format.ts`), with Vitest tests next to each file.

For forms, use the shadcn `field` components (`Field`, `FieldLabel`,
`FieldError`). The older `form` component is no longer in the registry.

Theme: light, dark or system, chosen in Settings or the account menu
(`next-themes`, `.dark` class). Amounts show in USD or CAD per account; money is
always held in USD and CAD is converted for display and entry (`lib/currency.ts`).
