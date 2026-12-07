---
name: api-change
description: Workflow for a change that needs the MyPB backend API (separate repo corradoignoti/mypb, local clone /Users/fizban/work/mypb): backend PR, contract, lenient models on iOS and Android, fixtures. Use when an app feature needs new or different API data.
---
The backend is another repo: ask the user before reading or changing it, and before switching its branch.

1. Proposal to the user first: the API change (fields, meaning, docs), why, and its effect on app versions already in the stores; it must stay backward compatible (add fields, never remove or retype them; the apps decode leniently).
2. Backend (after the ok): new branch from origin/master (unset the upstream so a push can't hit master), change mypb-api/app.py + Swagger docstring + README.md; update frontend/ too if the web shows the same data. No test suite: test pure functions with a script, and the endpoint locally with ./dev.sh (PostgreSQL in Docker; Docker is the user's: ask before starting it). Commit, push and PR only with the user's ok (PR body ends with the Claude Code line).
3. Contract doc (Claude Docs, linked from CLAUDE.md): update the changed fields and examples.
4. Apps: MyPBKit + android/core models read the new fields leniently and keep working with the old backend (fallback, tested on the old response); UI on both platforms; mirrored tests. Then the `verify` skill.
5. After the user says the backend is deployed: the `refresh-fixtures` skill.
