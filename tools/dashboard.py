#!/usr/bin/env python3
"""Regenerate the migration dashboard (progress page and repository wiki) and show it.

    python3 tools/dashboard.py [--config modernize.config.json] [--wiki]            regenerate, print the page and URLs
    python3 tools/dashboard.py [--wiki] --serve [--port 8765]                       ... then serve the project on 127.0.0.1
    python3 tools/dashboard.py [--wiki] --open                                      ... then open it with the OS opener

Regenerating runs `node <kit>/runner/modernize.mjs report` (the same rebuild the runner does
after every gate); without node it runs tools/progress_page.py and tools/wiki.py directly.
--wiki shows the wiki home (<artifacts>/wiki/index.html) instead of <artifacts>/progress.html.

--serve is for Cursor's built-in browser, which is documented for local servers and web pages:
it serves the project root (so the wiki's links to the progress page and to local knowledge
sources keep working) on 127.0.0.1 only, prints the URL to open, and runs until stopped.
--open hands the file to the operating system's default browser (Python's webbrowser module:
`open` on macOS, `xdg-open` on Linux, the file association on Windows).
Python 3 stdlib only; no network access beyond the loopback server.
"""
import argparse
import functools
import http.server
import json
import os
import pathlib
import shutil
import subprocess
import sys
import webbrowser

KIT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))


def regenerate(config):
    if shutil.which("node"):
        cmd = [["node", os.path.join(KIT, "runner", "modernize.mjs"), "report", "--config", config]]
    else:
        cmd = [[sys.executable, os.path.join(KIT, "tools", t), "--config", config] for t in ("progress_page.py", "wiki.py")]
    out, ok = [], True
    for c in cmd:
        r = subprocess.run(c, capture_output=True, text=True)
        out.append((r.stdout + r.stderr).strip())
        ok = ok and r.returncode == 0
    return ok, "\n".join(o for o in out if o)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--config", default="modernize.config.json")
    ap.add_argument("--wiki", action="store_true", help="show the wiki home instead of the progress page")
    ap.add_argument("--no-regenerate", action="store_true", help="show the pages as they are")
    how = ap.add_mutually_exclusive_group()
    how.add_argument("--serve", action="store_true", help="serve on 127.0.0.1 for Cursor's built-in browser")
    how.add_argument("--open", action="store_true", help="open with the OS default browser")
    ap.add_argument("--port", type=int, default=8765)
    a = ap.parse_args(argv)
    if not os.path.isfile(a.config):
        print("ERROR: %s not found; run from the project root or pass --config" % a.config)
        return 2
    root = os.path.dirname(os.path.abspath(a.config))
    with open(a.config, encoding="utf-8") as f:
        art = os.path.join(root, (json.load(f).get("paths") or {}).get("artifacts", "modernization"))
    if not a.no_regenerate:
        ok, log = regenerate(a.config)
        print(log)
        if not ok:
            print("WARNING: regeneration reported a problem (above); showing what exists")
    target = os.path.join(art, "wiki", "index.html") if a.wiki else os.path.join(art, "progress.html")
    if not os.path.isfile(target):
        print("ERROR: %s was not generated. %s" % (os.path.relpath(target, root), "The wiki needs a phase 1 inventory and code "
              "links to GitHub (see the message above)." if a.wiki else "Check the message above."))
        return 1
    rel = os.path.relpath(target, root).replace(os.sep, "/")
    print("page: %s" % target)
    print("file URL: %s" % pathlib.Path(target).as_uri())
    if a.open:
        if not webbrowser.open(pathlib.Path(target).as_uri()):
            print("ERROR: no browser opener is available here; open the file above by hand")
            return 1
        print("opened with the OS default browser")
        return 0
    if a.serve:
        handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=root)
        handler.log_message = lambda *args: None
        try:
            server = http.server.ThreadingHTTPServer(("127.0.0.1", a.port), handler)
        except OSError as e:
            print("ERROR: cannot listen on 127.0.0.1:%d (%s); pass another --port" % (a.port, e))
            return 1
        print("serving %s on 127.0.0.1 only; stop with Ctrl-C" % root)
        print("browser URL: http://127.0.0.1:%d/%s" % (a.port, rel), flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
        return 0
    print("browser URL (with --serve): http://127.0.0.1:%d/%s" % (a.port, rel))
    return 0


if __name__ == "__main__":
    sys.exit(main())
