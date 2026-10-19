#!/usr/bin/env bash
# Applies the branch protection described in docs/setup/github-settings.md.
# Run once from your own machine after the first push:
#   gh auth login
#   ./scripts/setup-branch-protection.sh thewolfofdstreet/<repo-name>
# Note: protecting branches on a PRIVATE repo needs GitHub Pro / Team
# (free with the GitHub Student Developer Pack). Public repos work on Free.
set -euo pipefail

REPO="${1:?usage: $0 owner/repo}"

echo "Repository settings: squash-merge only, delete branches after merge"
gh api -X PATCH "repos/$REPO" \
  -F allow_squash_merge=true \
  -F allow_merge_commit=false \
  -F allow_rebase_merge=false \
  -F delete_branch_on_merge=true \
  -F allow_auto_merge=false >/dev/null

echo "Protecting main"
gh api -X PUT "repos/$REPO/branches/main/protection" \
  -H "Accept: application/vnd.github+json" \
  --input - >/dev/null <<'JSON'
{
  "required_status_checks": {
    "strict": true,
    "contexts": ["frontend", "backend", "ai-service", "secret-scan"]
  },
  "enforce_admins": true,
  "required_pull_request_reviews": {
    "required_approving_review_count": 1,
    "dismiss_stale_reviews": true,
    "require_code_owner_reviews": false
  },
  "restrictions": null,
  "required_linear_history": true,
  "allow_force_pushes": false,
  "allow_deletions": false,
  "required_conversation_resolution": true
}
JSON

echo "Done. Check Settings > Branches on GitHub to confirm."
