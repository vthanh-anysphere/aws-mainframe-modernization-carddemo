---
name: migration-dashboard
description: Regenerate the migration progress page (or the repository wiki) from the runner state and phase outputs and open it in Cursor's built-in browser, falling back to the OS default browser. Use when the user invokes /migration-dashboard, or asks to see, open or refresh migration progress, status, the progress page, the dashboard or the wiki.
---

# Migration dashboard

Shows a person where the migration stands. The pages are generated, never edited by hand:
- `<artifacts>/progress.html` (default `modernization/progress.html`): phases, gate results, approvals and withdrawn approvals, gaps, open questions, waves, rules and parity, read from `.runner-state.json`, `runner/phases.json` and the phase outputs. With scopes it adds a scopes × phases matrix (POC phase 8 shown as `n/a (POC)`) and a coverage strip of what no scope owns yet.
- `<artifacts>/wiki/index.html`: the repository wiki. Every code citation opens the file on GitHub, pinned to a commit.

Open the progress page by default. Open the wiki home instead when the user asks for the wiki (for example `/migration-dashboard wiki`).

Run everything from the folder that holds `modernize.config.json`. In an installed project `tools/` links to the kit; inside the kit itself use the kit's `tools/`.

## 1. Regenerate

```bash
python3 tools/dashboard.py            # add --wiki for the wiki home
```

This runs `node <kit>/runner/modernize.mjs report` (or the two generators directly when node is missing) and prints the page path, its `file://` URL and the URL to use with `--serve`. If the wiki is not built, report the reason it prints. Usually phase 1 has not run yet, or no GitHub base URL was found: `wiki.sourceBaseUrl` / `wiki.sourceRef` in `modernize.config.json`. Never work around it by editing generated HTML.

## 2. Open it in Cursor's built-in browser

Cursor's Browser tool runs as a pane inside the editor. The agent drives it through MCP tools; the navigation tool is `browser_navigate`. It is documented for local servers and web pages, not `file://` URLs, so serve the project on loopback:

1. Start the server in the background (a terminal you leave running): `python3 tools/dashboard.py --serve --no-regenerate` (add `--wiki`; `--port <n>` if 8765 is taken). It binds to 127.0.0.1 only and prints `browser URL: http://127.0.0.1:8765/modernization/progress.html`.
2. Call `browser_navigate` with that URL. Take a screenshot if the user wants to see it in chat.
3. Leave the server running so the user can click between the progress page and the wiki, and say how to stop it.

If a Team admin restricts browser origins, `http://127.0.0.1:<port>` must be on the allowlist; say so if navigation is refused.

## 3. Fallback: the OS default browser

Use this when no browser tool is in your tool list (Browser disabled by an admin, Cursor CLI, another editor) or `browser_navigate` fails:

```bash
python3 tools/dashboard.py --open --no-regenerate   # add --wiki for the wiki home
```

It opens the file with the system opener (`open` on macOS, `xdg-open` on Linux, the file association on Windows). On a headless machine (a Cloud Agent, a build host) with no opener, give the user the printed path. A cloud agent with a desktop can open the `--serve` URL in its own browser and attach a screenshot.

## Rules
- Reading only: never run `modernize.mjs approve`, never edit `.runner-state.json`, never change phase outputs to make the page look better.
- Report what the page shows in a sentence or two, such as the next action, failed gates and pending approvals. The page is the detail.
