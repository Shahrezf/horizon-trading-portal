## What this changes

<!-- One or two sentences. -->

## Requirement and test coverage

- Requirement ID(s): <!-- e.g. FR-06, NFR-02 -->
- Test case ID(s): <!-- e.g. TC013, TC024 -->
- Task: <!-- e.g. T13 -->

## Checklist

- [ ] Branch is named for the requirement (`feature/FR-06-trade-engine`, `fix/...`, `docs/...`) and is rebased on the latest `main`
- [ ] Commits follow Conventional Commits and carry the requirement ID, e.g. `feat(trade): reject duplicate idempotency key (FR-06)`
- [ ] Unit / API tests added or updated, and CI passes
- [ ] Screenshots attached (UI changes only)
- [ ] Schema change? A new numbered Flyway migration is included in `db/migrations/` (never edit an applied one)
- [ ] Endpoint change? `docs/openapi.yaml` is updated in this PR and frontend types are regenerated (`npm run gen:api`)
- [ ] The practice-mode / not-financial-advice disclaimer is unaffected (NFR-08)
- [ ] No secrets, keys or real credentials are included
- [ ] Auth, trade engine or migration change? Two approvals required (Dev + Dmytro; see CONTRIBUTING.md)

## Screenshots

<!-- UI changes only -->
