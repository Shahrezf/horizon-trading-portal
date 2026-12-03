"""Create the Horizon v1 task board on GitHub (one-time setup).

Builds, from the Software Development and Implementation plan:
  - labels for owner and area
  - 4 milestones (one per phase)
  - 22 issues, T1 to T22, with requirements, test cases and linked dependencies
  - a GitHub Project board with every issue on it (Todo / In Progress / Done)
  - T1 and T2 closed as done

Safe to re-run: existing labels, milestones and issues (matched by title) are reused.

Requirements: GitHub CLI (`gh`) logged in with the project scope:
    winget install --id GitHub.cli
    gh auth login
    gh auth refresh -s project

Run from the repo root:
    python scripts/create_task_board.py --repo Shahrezf/horizon-trading-portal
Options:
    --owner @me        who owns the board (default: you). Use Shahrezf if Shahrez runs it.
    --dry-run          print what would happen without changing anything
"""

import argparse
import json
import re
import subprocess
import sys

# Fill in GitHub usernames to auto-assign issues (optional; leave "" to skip).
USERNAMES = {"Dev": "", "Shahrez": "", "Dmytro": "", "Hersh": ""}

BOARD_TITLE = "Horizon v1 Build"

PHASES = {
    1: ("Phase 1: Foundation", "Repo, environment, schema, contract, deployment"),
    2: ("Phase 2: Core features", "Auth, market data, bank link and wallet"),
    3: ("Phase 3: Trading loop", "Trade engine, dashboard, audit log"),
    4: ("Phase 4: Integration and testing", "End-to-end, test runs, security, usability"),
}

OWNER_COLOURS = {"Dev": "1d76db", "Shahrez": "d93f0b", "Dmytro": "0e8a16", "Hersh": "5319e7"}
AREA_COLOURS = {
    "frontend": "fbca04",
    "backend": "006b75",
    "database": "b60205",
    "ai-service": "c5def5",
    "devops": "bfdadc",
    "testing": "f9d0c4",
    "docs": "d4c5f9",
}

# (id, title, owners, depends_on, phase, covers, areas, what_to_do, done_when, status)
TASKS = [
    ("T1", "Repo setup, PR template and CI skeleton", ["Dev"], [], 1, "NFR-10; secrets practice",
     ["devops"], "GitHub monorepo, branch protection, PR template, .gitignore, .env.example, CI skeleton.",
     ["Baseline pushed to main", "All four CI jobs green", "Branch protection on (needs GitHub Pro on the owner's account)"],
     "done"),
    ("T2", "Local environment with Docker Compose", ["Dmytro"], ["T1"], 1, "NFR-10",
     ["devops"], "Docker Compose with PostgreSQL, run scripts and setup README.",
     ["`docker compose up --build` starts db, backend, ai-service, wiremock", "localhost:3000 shows Backend: UP"],
     "done"),
    ("T3", "Database migrations for the v1 schema", ["Dmytro"], ["T2"], 1, "ERD (Figure 4)",
     ["database", "backend"],
     "Flyway migrations for users, refresh_sessions, bank_accounts, brokerage_accounts, deposits, portfolios, holdings, trades and "
     "audit_log. **Also add price_snapshots** (needed for the CoinGecko fallback, NFR-05 / TC026). "
     "See db/README.md for conventions.",
     ["New migrations in db/migrations (V2+)", "trades.idempotency_key is unique",
      "Money uses NUMERIC, timestamps TIMESTAMPTZ", "Backend tests pass (migrations apply)"],
     "todo"),
    ("T4", "Draft OpenAPI contract for v1 endpoints", ["Dev"], ["T1"], 1, "NFR-10",
     ["backend", "docs"],
     "Write docs/openapi.yaml for auth, bank, wallet, market, trade and portfolio endpoints so frontend and "
     "backend can build in parallel.",
     ["All v1 endpoints described with request/response schemas and errors", "`npm run gen:api` produces frontend types"],
     "todo"),
    ("T5", "Frontend scaffold: shadcn/ui, shell, API client", ["Shahrez"], ["T1"], 1, "NFR-07, NFR-08; TC022",
     ["frontend"],
     "Next.js, Tailwind, shadcn/ui, shared shell with disclaimer, API client. "
     "**Already done in baseline:** shell, disclaimer banner, API client, route groups. "
     "**Remaining:** add shadcn/ui and polish the shell to match the mockups.",
     ["shadcn/ui initialised", "Shell matches Figure 5 mockup", "Disclaimer visible on every (app) page"],
     "todo"),
    ("T6", "Hosting and deployment pipeline", ["Dev"], ["T1", "T2"], 1, "NFR-10",
     ["devops"],
     "Deploy frontend (Vercel), backend and AI service (Render, Docker) and database (Neon) so integration is "
     "tested early. Then run the cookie-through-proxy risk test from the Tech Stack plan. See docs/setup/deployment.md.",
     ["Deployed frontend shows Backend: UP", "XSRF-TOKEN cookie set on the Vercel domain", "Auto-deploy from main"],
     "todo"),
    ("T7", "Auth backend: register, login, cookies, refresh rotation", ["Dmytro"], ["T3", "T4"], 2,
     "FR-01; NFR-01 to NFR-03; TC001 to TC006", ["backend"],
     "Register, login, logout, password hashing, HttpOnly cookies, CSRF, refresh rotation and reuse detection.",
     ["TC001 to TC006 pass", "Tokens never readable from JavaScript", "Two approvals (Dev + Dmytro)"],
     "todo"),
    ("T8", "Auth UI: register and log-in screens", ["Shahrez"], ["T4", "T5"], 2, "FR-01; TC001 to TC003",
     ["frontend"], "Register and log-in screens, route guard, CSRF handling.",
     ["Field validation messages shown", "Logged-out users redirected to /login", "Matches Figure 6 mockup"],
     "todo"),
    ("T9", "Market-data service: CoinGecko, cache, fallback", ["Dmytro"], ["T2", "T4"], 2,
     "FR-05; NFR-05; TC011, TC012, TC026", ["backend"],
     "CoinGecko client, TTL cache (Caffeine), price_snapshots fallback, mock data, stale flag. One batched "
     "/coins/markets call; stay under 10,000 calls/month.",
     ["TC011, TC012, TC026 pass", "Stale prices block trading", "WireMock used in local dev"],
     "todo"),
    ("T10", "Market UI: asset page, chart, buy/sell panel", ["Shahrez"], ["T5", "T9"], 2, "FR-05; TC011",
     ["frontend"], "Asset detail page, candlestick chart, buy/sell panel.",
     ["Price, chart and stats shown", "Stale-data badge shown when flagged", "Matches Figure 11 mockup"],
     "todo"),
    ("T11", "Bank link and wallet funding (Unit + Alpaca sandbox)", ["Dmytro"], ["T7"], 2,
     "FR-02, FR-03; NFR-04; TC007 to TC009, TC031", ["backend"],
     "Unit sandbox bank account linked to an Alpaca sandbox brokerage account, and wallet funding over sandbox ACH. Provider keys never reach the browser.",
     ["TC007 to TC009 and TC031 pass", "Provider keys and full account numbers never reach the browser"],
     "todo"),
    ("T12", "Onboarding UI: link bank, fund wallet", ["Shahrez"], ["T8", "T11"], 2, "FR-02, FR-03",
     ["frontend"], "Link bank, fund wallet and completion screens.",
     ["New user can reach a funded dashboard", "Matches Figures 7 to 9"],
     "todo"),
    ("T13", "Trade engine: transaction, row locks, idempotency", ["Dmytro"], ["T9", "T11"], 3,
     "FR-06 to FR-08; TC013 to TC016, TC024, TC025, TC029", ["backend"],
     "Validation, order review data, single DB transaction, row locking, idempotency key, receipt.",
     ["TC013 to TC016, TC024, TC025, TC029 pass", "Price always from backend, never client", "Two approvals (Dev + Dmytro)"],
     "todo"),
    ("T14", "Trade UI: order review modal and receipt", ["Shahrez"], ["T10", "T13"], 3, "FR-07, FR-08; NFR-08",
     ["frontend"], "Order review modal, receipt, idempotency key generation.",
     ["Disclaimer on modal and receipt", "Double-click cannot create two trades", "Matches Figures 12 and 13"],
     "todo"),
    ("T15", "Portfolio dashboard: API and UI", ["Dmytro", "Shahrez"], ["T13"], 3, "FR-04; TC010, TC023",
     ["backend", "frontend"], "Dashboard API (Dmytro) and UI (Shahrez): cash, holdings, total value.",
     ["TC010 passes (watchlist card empty until v2)", "Loads in about 2 seconds (TC023)", "Matches Figure 10"],
     "todo"),
    ("T16", "Audit logging for trades and security events", ["Dev"], ["T7", "T13"], 3, "NFR-09; TC004",
     ["backend"], "Write trades, failed auth, CSRF and forbidden attempts to audit_log.",
     ["TC004 passes", "Every trade and security event has an audit_log row"],
     "todo"),
    ("T17", "Spring Boot to FastAPI contract stub (for v2)", ["Dev"], ["T4"], 3, "FR-10 preparation; NFR-10",
     ["backend", "ai-service"],
     "Backend client for docs/contracts/advisor-v1.schema.json with a 5 s timeout and template fallback "
     "(`source: \"template\"`). FastAPI stub already exists.",
     ["Backend can call /v1/explain and handle timeout", "Contract schema and Pydantic models match"],
     "todo"),
    ("T18", "End-to-end integration on the deployed stack", ["Dev"], ["T6", "T12", "T14", "T15", "T16"], 4,
     "FR-01 to FR-08", ["testing"], "Register, link bank, fund, trade, receipt on the deployed environment.",
     ["Six-step integration test from the Tech Stack plan passes on the deployed stack"],
     "todo"),
    ("T19", "Run v1 test cases and update traceability", ["Hersh"], ["T18"], 4, "All v1 requirements",
     ["testing", "docs"], "Run the v1 test cases, record results, update the traceability table.",
     ["Results recorded for every v1 TC", "Traceability table updated"],
     "todo"),
    ("T20", "Security and concurrency test pass", ["Dev", "Dmytro"], ["T13", "T16"], 4,
     "NFR-01 to NFR-03; TC004, TC005, TC024, TC025, TC029", ["testing", "backend"],
     "Security and concurrency tests plus dependency and secret scans.",
     ["Listed TCs pass", "No high/critical findings in scans"],
     "todo"),
    ("T21", "Usability check: onboarding without help", ["Shahrez", "Hersh"], ["T18"], 4, "NFR-07; TC030",
     ["testing", "frontend"], "A first-time user completes onboarding unaided.",
     ["TC030 passes with at least one test user", "Findings logged as issues"],
     "todo"),
    ("T22", "Documentation: READMEs, OpenAPI, test report", ["Hersh"], ["T4"], 1, "Documentation lead",
     ["docs"], "READMEs, published OpenAPI file, test report and final write-up. Ongoing through all phases.",
     ["READMEs current", "Test report written", "Final write-up drafted"],
     "todo"),
]

DRY = False


_dry_counter = [0]


def gh(*args, parse_json=False, check=True):
    cmd = ["gh", *args]
    if DRY:
        shown = [a if len(a) < 60 else a[:57] + "..." for a in cmd]
        print("  [dry-run] " + " ".join(shown).replace("\n", " "))
        if args[:2] == ("issue", "create"):
            _dry_counter[0] += 1
            return f"https://github.com/DRY-RUN/issues/{_dry_counter[0]}"
        return {} if parse_json else ""
    res = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8")
    if check and res.returncode != 0:
        raise RuntimeError(f"gh {' '.join(args[:3])} failed:\n{res.stderr.strip()}")
    out = res.stdout.strip()
    return json.loads(out) if parse_json and out else out


def ensure_labels(repo):
    print("Labels")
    for name, colour in OWNER_COLOURS.items():
        gh("label", "create", f"owner:{name.lower()}", "--color", colour,
           "--description", f"Owned by {name}", "--repo", repo, "--force")
    for name, colour in AREA_COLOURS.items():
        gh("label", "create", f"area:{name}", "--color", colour, "--repo", repo, "--force")


def ensure_milestones(repo):
    print("Milestones")
    existing = gh("api", f"repos/{repo}/milestones?state=all&per_page=100", parse_json=True) or []
    by_title = {m["title"]: m["title"] for m in existing}
    for _, (title, desc) in PHASES.items():
        if title not in by_title:
            gh("api", "-X", "POST", f"repos/{repo}/milestones", "-f", f"title={title}", "-f", f"description={desc}")
            print(f"  created {title}")


def body_for(task, numbers):
    tid, _title, owners, deps, phase, covers, _areas, what, done, _status = task
    dep_text = ", ".join(f"#{numbers[d]} ({d})" if d in numbers else d for d in deps) or "None"
    lines = [
        f"**Owner:** {', '.join(owners)}  ",
        f"**Phase:** {PHASES[phase][0]}  ",
        f"**Covers:** {covers}  ",
        f"**Depends on:** {dep_text}",
        "",
        "### What to do",
        what,
        "",
        "### Done when",
        *[f"- [ ] {d}" for d in done],
        "",
        f"_Task {tid} from the Software Development and Implementation plan. "
        "Branch name: `feature/<requirement>-<short-name>`. Close with `Closes #<this issue>` in the PR._",
    ]
    return "\n".join(lines)


def ensure_issues(repo):
    print("Issues")
    existing = gh("issue", "list", "--repo", repo, "--state", "all", "--limit", "300",
                  "--json", "number,title,url", parse_json=True) or []
    by_tid = {}
    for i in existing:
        m = re.match(r"\[(T\d+)\]", i["title"])
        if m:
            by_tid[m.group(1)] = i
    numbers, urls = {}, {}
    for task in TASKS:
        tid, title, owners, _deps, phase, _c, areas, *_ = task
        full_title = f"[{tid}] {title}"
        if tid in by_tid:
            numbers[tid], urls[tid] = by_tid[tid]["number"], by_tid[tid]["url"]
            print(f"  exists  {full_title} (#{numbers[tid]})")
            continue
        labels = [f"owner:{o.lower()}" for o in owners] + [f"area:{a}" for a in areas]
        args = ["issue", "create", "--repo", repo, "--title", full_title,
                "--body", body_for(task, {}), "--label", ",".join(labels),
                "--milestone", PHASES[phase][0]]
        for o in owners:
            if USERNAMES.get(o):
                args += ["--assignee", USERNAMES[o]]
        url = gh(*args) or f"https://github.com/{repo}/issues/0"
        urls[tid] = url.splitlines()[-1]
        numbers[tid] = int(urls[tid].rstrip("/").split("/")[-1])
        print(f"  created {full_title} (#{numbers[tid]})")
    # second pass: link dependencies as issue numbers
    for task in TASKS:
        if task[3]:
            gh("issue", "edit", str(numbers[task[0]]), "--repo", repo, "--body", body_for(task, numbers))
    return numbers, urls


def close_done(repo, numbers):
    for task in TASKS:
        if task[9] == "done":
            state = gh("issue", "view", str(numbers[task[0]]), "--repo", repo, "--json", "state", parse_json=True)
            if state.get("state") != "CLOSED":
                gh("issue", "close", str(numbers[task[0]]), "--repo", repo, "--reason", "completed",
                   "--comment", "Done as part of the baseline setup (see claude/Horizon_Build_Baseline.md).")
                print(f"  closed {task[0]}")


def ensure_board(repo, owner, urls):
    print("Project board")
    projects = gh("project", "list", "--owner", owner, "--format", "json", parse_json=True) or {}
    project = next((p for p in projects.get("projects", []) if p["title"] == BOARD_TITLE), None)
    if not project:
        project = gh("project", "create", "--owner", owner, "--title", BOARD_TITLE, "--format", "json", parse_json=True)
        print(f"  created board {BOARD_TITLE}")
    if not project:
        return
    num, pid = str(project["number"]), project["id"]
    # Linking only works when the board and repo have the same owner; harmless if it fails.
    gh("project", "link", num, "--owner", owner, "--repo", repo, check=False)

    fields = gh("project", "field-list", num, "--owner", owner, "--format", "json", parse_json=True) or {}
    status = next((f for f in fields.get("fields", []) if f["name"] == "Status"), None)
    opts = {o["name"]: o["id"] for o in (status or {}).get("options", [])}

    existing = gh("project", "item-list", num, "--owner", owner, "--limit", "200", "--format", "json",
                  parse_json=True) or {}
    on_board = {i.get("content", {}).get("url"): i["id"] for i in existing.get("items", [])}

    for task in TASKS:
        url = urls[task[0]]
        item_id = on_board.get(url)
        if not item_id:
            item = gh("project", "item-add", num, "--owner", owner, "--url", url, "--format", "json", parse_json=True)
            item_id = (item or {}).get("id")
        want = "Done" if task[9] == "done" else "Todo"
        if status and item_id and want in opts:
            gh("project", "item-edit", "--id", item_id, "--project-id", pid,
               "--field-id", status["id"], "--single-select-option-id", opts[want])
    print(f"  board ready: {project.get('url', '')}")


def main():
    global DRY
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--repo", required=True, help="owner/repo, e.g. Shahrezf/horizon-trading-portal")
    ap.add_argument("--owner", default="@me", help="board owner (default: you)")
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args()
    DRY = a.dry_run
    try:
        ensure_labels(a.repo)
        ensure_milestones(a.repo)
        numbers, urls = ensure_issues(a.repo)
        close_done(a.repo, numbers)
        ensure_board(a.repo, a.owner, urls)
    except FileNotFoundError:
        sys.exit("GitHub CLI not found. Install it with: winget install --id GitHub.cli")
    except RuntimeError as e:
        sys.exit(str(e) + "\n\nIf this mentions scopes, run: gh auth refresh -s project")
    print("\nDone. Open the board link above, or the repo's Issues tab.")


if __name__ == "__main__":
    main()
