---
name: setup-cobol-modernizer
description: Automatically set up the mainframe/COBOL modernization kit in a Cursor workspace or target repository, verify local prerequisites with a non-destructive offline smoke check, and produce a tailored checklist for manual steps (legacy source path, API key or CLI auth, PostgreSQL/GCP Zero-Trust config, human gate approvers, and Cloud Agents / Team Pools). Use whenever the user unzips or drops this kit into Cursor, invokes /setup-cobol-modernizer, or asks to "set up", "bootstrap", "install", or "get started with" the COBOL modernization kit.
---

# Setup: Mainframe / COBOL Modernization Kit

When a user uploads, unzips, or opens this kit in Cursor and asks you to set it up, follow this two-part protocol deterministically. Do everything safe and local automatically first, then give clear, tailored instructions for everything that needs human decisions or external credentials.

## Guardrails during setup
- **Never overwrite existing user files.** Keep existing `.cursor/rules/`, `.cursor/skills/`, `.cursor/agents/`, `modernize.config.json`, and legacy code untouched.
- **Merge `.cursor/hooks.json` safely.** Never clobber an existing `.cursor/hooks.json`; `bin/install-into.sh` automatically creates a timestamped backup and merges new hook entries deduplicated by `command`.
- **Never edit legacy COBOL/PL/I/Assembler files or golden outputs.**
- **Never ask for or store secrets in repository files.** API keys and database credentials belong in environment variables or a managed secret store.

## Part 1 — Automatic setup (run immediately)

1. **Locate the kit and determine the workspace mode.**
   - If the user dropped `cobol-modernization-package.zip` (not yet unzipped), unzip it first into the workspace without overwriting existing files.
   - Determine whether:
     - **Standalone mode:** the user opened the unzipped `cobol-modernization-package/` folder directly in Cursor, OR
     - **Target-repo mode:** the kit was dropped inside an existing project repository (or the user named a target repo path).
2. **Run the deterministic bootstrapper in one command:**
   ```bash
   # Standalone or dropped inside a parent git/.cursor repo (auto-detects):
   bash bin/bootstrap.sh

   # Or install explicitly into a target repository (add --copy if you plan to remove the kit folder later):
   bash bin/bootstrap.sh --target /path/to/target-repo
   ```
   `bin/bootstrap.sh` automatically:
   - Calls `bin/install-into.sh` when targeting a repo: copies `.cursor/{skills,rules,agents,hooks}`, safely backs up and merges `.cursor/hooks.json`, creates `modernize.config.json` only if missing, wires `tools/` and `templates/`, and initializes `modernization/` and `migrated/` without overwriting existing files.
   - Marks `bin/*.sh` and `.cursor/hooks/*.py` executable.
   - Detects installed local runtimes (`python3`, `git`, `node`, `java`, `mvn`, `gradle`, `cobc`, `psql`, `agent`, `cursor`), `CURSOR_API_KEY`, and `@cursor/sdk`.
   - Runs non-destructive offline smoke checks (Python syntax across all tools & hooks, `protect_sources.py` deny/allow test, `.cursor/hooks.json` JSON validation, offline `inventory.py` + `trace_check.py` on `examples/batch-sample`, and `runner/modernize.mjs plan`).
3. **If any smoke check fails**, diagnose and fix safe local issues (such as missing execute permissions or malformed path config) and re-run `bash bin/bootstrap.sh`. If a required runtime like `python3` or `node` is missing, include the exact install instruction in Part 2.

## Part 2 — Guided checklist for the user

Using the exact output of `bin/bootstrap.sh`, present a concise, copy-pasteable report with two sections:

### 1. `[DONE]` — Completed automatically
Summarize every action that succeeded with exact paths:
- Installed/verified `.cursor/` components (10 skills, 6 rules, 3 subagents, 4 guard hooks, merged `.cursor/hooks.json` + backup path if pre-existing).
- Detected local runtimes and versions.
- Offline smoke-check results (syntax, read-only guard hook, `batch-sample` inventory/trace, 9-phase runner plan).
- Note that the user can open `overview.html` locally in any browser for interactive diagrams and the 9-phase pipeline walkthrough.

### 2. `[NEEDS YOUR INPUT]` — Tailored manual steps
Include only the items that still need the user's input or external credentials, with exact commands:
1. **Point at your legacy mainframe source tree:** edit `modernize.config.json` → `paths.legacy` (if `bootstrap.sh` detected candidate COBOL/copybook folders, list them). Remind them that once configured, `protect_sources.py` locks `legacy/` and `golden/` read-only.
2. **Install missing local runtimes (only list the ones missing):**
   - Core for Phase 6–7 Java builds & runner: JDK 21 (`java`), Maven (`mvn`) or Gradle (`gradle`), Node 20+ (`node`).
   - Optional: GnuCOBOL (`cobc`, only needed if generating golden batch outputs off-mainframe), `psql` (PostgreSQL migration smoke tests), Cursor CLI (`agent`, only for `--runtime cli`).
3. **Authenticate for automated runner modes (TODAY — no Cloud Agents needed):**
   - **Cursor IDE (interactive):** ready immediately — ask Cursor *"Run Phase 0 and Phase 1 of the mainframe modernization."*
   - **Local SDK runner (`--runtime sdk-local`):** run `(cd <kit>/runner && npm install)` and `export CURSOR_API_KEY=...` (from the Cursor dashboard).
   - **Headless CLI (`--runtime cli`):** install the Cursor CLI (`agent`) and sign in.
4. **Confirm target stack & Zero-Trust GCP / PostgreSQL configuration:**
   - Defaults in `modernize.config.json`: Java 21, Spring Boot 3 (configurable via `target.framework`), Maven, PostgreSQL 16 (Flyway), Zero-Trust GCP-style controls.
   - Review `docs/SECURITY.md` with your security team (Privacy Mode, Run Modes, secret handling).
5. **Nominate the 4 Human Gate approvers:**
   - Phase 2 (`2-graph`): Architecture Lead — approves migration waves & first vertical slice.
   - Phase 3 (`3-rules`): Business SME — reviews & sets `approved_by` on business rules.
   - Phase 4 (`4-data`): Data Owner — approves PostgreSQL schema, keys & Flyway migrations.
   - Phase 8 (`8-cutover`): Change Board — approves parallel run, rollback & zero-trust cutover runbook.
   - Approval command: `node <kit>/runner/modernize.mjs approve <phase> --by "Name, Role"`.
6. **Optional TOMORROW mode (when Cloud Agents are enabled):**
   - Import `.cursor-plugin/plugin.json` as a Team Plugin via Cursor Enterprise settings, or run parallel Cloud Agents / self-hosted Team Pools:
     `node <kit>/runner/modernize.mjs run 3-rules --runtime cloud --repo <git-url> --pool <pool-name>`.

End by offering two immediate next actions the user can pick from right now:
- *"Try the verified sample"* (`examples/batch-sample` or `examples/carddemo` dry run), or
- *"Start Phase 0–1 on my legacy code"* once they point `paths.legacy` at their source directory.
