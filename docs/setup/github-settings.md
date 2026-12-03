# GitHub settings (one-time, task T1)

Run `./scripts/setup-branch-protection.sh <owner>/<repo>` with the GitHub CLI, or
click through the settings below.

> **Private repo?** Branch protection on private repos needs GitHub Pro or Team.
> Every member can get Pro free through the GitHub Student Developer Pack
> (education.github.com). On a public repo it works on the Free plan.

## Settings > General

- Pull Requests: allow **squash merging** only (untick merge commits and rebase merging)
- Tick **Automatically delete head branches**

## Settings > Branches > Add rule for `main`

- Require a pull request before merging
  - Required approvals: **1**
  - Dismiss stale approvals when new commits are pushed
  - Require review from Code Owners: **turn on only after** all handles are in `.github/CODEOWNERS`
- Require status checks to pass: `frontend`, `backend`, `ai-service`, `secret-scan`
  - Require branches to be up to date before merging
- Require conversation resolution before merging
- Require linear history
- Do not allow bypassing the above settings
- Block force pushes and deletions

The two-approval rule for auth, trade engine and migrations (Dev + Dmytro) is a
team rule enforced in review: GitHub can't require two approvals for only some paths.
When Dmytro is the author, the second approver is Shahrez or Hersh.

## Settings > Code security

- Enable **Dependabot alerts** and **Dependabot security updates**
- Secret scanning + push protection: on automatically for **public** repos. On a
  private repo it needs paid GitHub Secret Protection, so the gitleaks pre-commit
  hook and the `secret-scan` CI job are the safety net.

## Settings > Secrets and variables > Actions

| Secret        | Used by                                                  |
| ------------- | -------------------------------------------------------- |
| `NVD_API_KEY` | weekly OWASP Dependency-Check (optional but much faster) |

App secrets (`JWT_SIGNING_KEY`, `ALPACA_BROKER_SECRET`, ...) go in Render / Vercel, not GitHub,
unless a workflow needs them.

## Collaborators and project board

- Settings > Collaborators: add Shahrez, Dmytro and Hersh with **Write** access
- Projects: create a board, one issue per plan task (T1 to T22) using the **Task**
  issue template; label with the requirement IDs
