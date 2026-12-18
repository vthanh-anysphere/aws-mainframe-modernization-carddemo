---
name: setup-cobol-modernizer
description: Automatically set up the mainframe/COBOL modernization kit in a Cursor workspace or target repository, verify local prerequisites with a non-destructive offline smoke check, and produce a tailored checklist for manual steps (legacy source path, API key or CLI auth, PostgreSQL/GCP Zero-Trust config, human gate approvers, and Cloud Agents / Team Pools). Use whenever the user unzips or drops this kit into Cursor, invokes /setup-cobol-modernizer, or asks to "set up", "bootstrap", "install", or "get started with" the COBOL modernization kit.
---

# Setup: Mainframe / COBOL Modernization Kit

When a user uploads, unzips, or opens this kit in Cursor and asks you to set it up, follow this two-part protocol deterministically. Do everything safe and local automatically first, then give clear, tailored instructions for everything that needs human decisions or external credentials.

## Guardrails during setup
- **Never overwrite existing user files.** Keep existing `.cursor/rules/`, `.cursor/skills/`, `.cursor/agents/`, `modernize.config.json`, and legacy code untouched.
- **Reinstall replaces only kit-owned files.** `bin/install-into.sh` records every path it installs in `.cursor/modernization-kit-manifest.json` (commit it). Rerunning the bootstrap replaces those paths with the current kit version and removes recorded kit files the kit no longer ships; nothing outside the manifest is touched. Paths it left alone are printed as `[KEPT]` and the bootstrap exits non-zero: report them under `[NEEDS YOUR INPUT]`, never as done. Only suggest `--force` (which also takes over files at kit paths that the manifest does not record, such as an install made before the manifest existed) after the user confirms those files are not their own.
- **`tools/` and `templates/` links are per-machine.** In the default (link) mode they are git-ignored symlinks into the kit. On a fresh clone, a new machine or a cloud agent, run `bash .cursor/modernization-kit/setup.sh` from the project root; it creates or repairs them. If it prints `[NEEDS YOUR INPUT] Modernization kit not found`, pass that on to the user verbatim (put the kit at the printed path, or set `MODERNIZATION_KIT`); do not create the links by hand or commit them. With `--copy` the folders are copies and are committed.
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
   - Calls `bin/install-into.sh` when targeting a repo: copies `.cursor/{skills,rules,agents,hooks}`, safely backs up and merges `.cursor/hooks.json`, creates `modernize.config.json` only if missing, wires `tools/` and `templates/` (symlinks by default, `--copy` to copy, `--link` to switch back), writes the manifest of kit-owned paths, and initializes `modernization/` and `migrated/` without overwriting existing files.
   - Marks `bin/*.sh` and `.cursor/hooks/*.py` executable.
   - Detects installed local runtimes (`python3`, `git`, `node`, `java`, `mvn`, `gradle`, `cobc`, `psql`, `agent`, `cursor`), `CURSOR_API_KEY`, and `@cursor/sdk`.
   - Runs non-destructive offline smoke checks (Python syntax across all tools & hooks, `protect_sources.py` deny/allow test, `.cursor/hooks.json` JSON validation, offline `inventory.py` + `trace_check.py` on `examples/batch-sample`, and `runner/modernize.mjs plan`).
3. **If any smoke check fails**, diagnose and fix safe local issues (such as missing execute permissions or malformed path config) and re-run `bash bin/bootstrap.sh`. If a required runtime like `python3` or `node` is missing, include the exact install instruction in Part 2.

## Part 2 — Guided checklist for the user

Using the exact output of `bin/bootstrap.sh`, present a concise, copy-pasteable report with two sections:

### 1. `[DONE]` — Completed automatically
Summarize every action that succeeded with exact paths:
- Installed/verified `.cursor/` components (11 skills, 6 rules, 3 subagents, 4 guard hooks, merged `.cursor/hooks.json` + backup path if pre-existing).
- Detected local runtimes and versions.
- Offline smoke-check results (syntax, read-only guard hook, `batch-sample` inventory/trace, skills installed, 9-phase runner plan) and the wiki code-link base when it was derived.
- Mention `/migration-dashboard`: it opens the progress page (or the wiki) in Cursor's built-in browser.
- Note that the user can open `overview.html` locally in any browser for interactive diagrams and the 9-phase pipeline walkthrough.

### 2. `[NEEDS YOUR INPUT]` — Tailored manual steps
Include only the items that still need the user's input or external credentials, with exact commands:
1. **Point at your legacy mainframe source tree:** edit `modernize.config.json` → `paths.legacy` (if `bootstrap.sh` detected candidate COBOL/copybook folders, list them). Remind them that once configured, `protect_sources.py` locks `legacy/` and `golden/` read-only.
2. **Install missing local runtimes (only list the ones missing):**
   - Core for Phase 6–7 Java builds & runner: JDK 21 (`java`), Maven (`mvn`) or Gradle (`gradle`), Node 20+ (`node`).
   - Optional: GnuCOBOL (`cobc`, only needed if generating golden batch outputs off-mainframe), `psql` (PostgreSQL migration smoke tests), Cursor CLI (`agent`, only for `--runtime cli`).
3. **Authenticate for automated runner modes (TODAY — no Cloud Agents needed):**
   - **Cursor IDE (interactive):** ready immediately — ask Cursor *"Run Phase 0 and Phase 1 of the mainframe modernization."* The agent drives each phase through the runner (`run <phase> --runtime ide`, then `gate <phase>`), so gate results land in `modernization/.runner-state.json` exactly as in a runner-driven run. Needs Node 20+.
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
   - Approver keys, once per approver in their own terminal: `node <kit>/runner/modernize.mjs approver init --name "Name, Role"`. It writes a passphrase-protected key to `~/.config/modernize-kit/approver.pem` and adds the public key to `approvers.json`; commit that file through review and protect it with CODEOWNERS. Approvals count once the key is merged into `approval.trustRef` (default `origin/main`; point it at the protected branch that holds the registry). Without a terminal, use `--passphrase-file` (see `docs/SECURITY.md`); never `env -u CURSOR_AGENT`. Add `python3 <kit>/tools/approvals.py verify --config modernize.config.json --trust-ref origin/main` to CI (`docs/SECURITY.md`).
   - Approval command, run by the approver in their own terminal after the phase gate has passed: `node <kit>/runner/modernize.mjs approve <phase> --by "Name, Role"`. It signs the approval with their key. Agents never run it (a hook denies it, and an unsigned approval does not count).
6. **External knowledge sources (asked at the start of phase 1):** ask which documentation, wikis, runbooks, SME notes or tickets the agent should consult while inventorying and building the repository wiki, and what each should inform (programs, transactions, batch, data, interfaces, rules, waves, technology). Record them with `python3 tools/knowledge.py add ...` into `knowledge-sources.json` at the project root (another location: set `paths.knowledgeSources` in `modernize.config.json`), or `init --none "<why>"` if there are none. References only: a source behind a login names its token's environment variable with `--credentials-env`; never put tokens or passwords in the file. The phase 1 gate fails until this is recorded. When a source disagrees with the code, the wiki shows both and the code is authoritative.
7. **Where the legacy source lives on GitHub (only if bootstrap printed "Tell the kit where the legacy source lives"):** every wiki citation links to the original file on GitHub or GitHub Enterprise, pinned to a commit. Bootstrap derives the base URL from the legacy tree's git remote and the commit from its HEAD, and prints `[DONE] Wiki code links: ...` when it can. Otherwise, ask the user for the base URL (for example `https://github.example.com/<owner>/<repo>`) and set `wiki.sourceBaseUrl` in `modernize.config.json`. If the tree is not a git checkout, also set `wiki.sourceRef` (the commit SHA the export was taken from), and set `wiki.sourceRoot` if the tree is a subfolder of that repository. Check with `python3 tools/source_links.py`. Never put a token in the URL. The wiki is not built until this resolves.
8. **Optional TOMORROW mode (when Cloud Agents are enabled):**
   - Import `.cursor-plugin/plugin.json` as a Team Plugin via Cursor Enterprise settings, or run parallel Cloud Agents / self-hosted Team Pools:
     `node <kit>/runner/modernize.mjs run 3-rules --runtime cloud --repo <git-url> --pool <pool-name>`.

End by offering two immediate next actions the user can pick from right now:
- *"Try the verified sample"* (`examples/batch-sample` or `examples/carddemo` dry run), or
- *"Start Phase 0–1 on my legacy code"* once they point `paths.legacy` at their source directory.
