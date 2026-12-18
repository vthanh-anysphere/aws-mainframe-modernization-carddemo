#!/usr/bin/env python3
"""Phase 0 - Readiness check.

Checks the local toolchain and repository layout before any agent work starts,
and writes <artifacts>/readiness-tools.json for the readiness prompt to read.
Missing optional tools are warnings, not failures: an inventory and rule
extraction need nothing but Python and the source tree.

Usage: python3 tools/readiness.py --config modernize.config.json
"""
import argparse
import json
import os
import shutil
import subprocess
import sys

TOOLS = [
    ("python3", True, "deterministic phase tools"),
    ("git", True, "change tracking for every agent edit"),
    ("java", False, "build and run the migrated service (JDK 21)"),
    ("mvn", False, "Maven build of the migrated service"),
    ("cobc", False, "GnuCOBOL: re-run batch COBOL off-mainframe to produce golden files (optional if golden files come from the mainframe)"),
    ("psql", False, "apply and smoke-test PostgreSQL migrations"),
    ("node", False, "the phase runner"),
    ("agent", False, "Cursor CLI for --runtime cli (headless)"),
]


def version(cmd):
    for flag in ("--version", "-version"):
        try:
            out = subprocess.run([cmd, flag], capture_output=True, text=True, timeout=20)
            text = (out.stdout or out.stderr).strip().splitlines()
            if text:
                return text[0][:120]
        except Exception:
            pass
    return "present"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--config", required=True)
    a = ap.parse_args()
    cfg = json.load(open(a.config))
    paths = cfg["paths"]
    res = {"tools": [], "paths": {}, "env": {"CURSOR_API_KEY": bool(os.environ.get("CURSOR_API_KEY"))}}
    hard_fail = False
    for name, required, why in TOOLS:
        found = shutil.which(name)
        res["tools"].append({"tool": name, "found": bool(found), "required": required, "why": why,
                             "version": version(name) if found else None})
        if required and not found:
            hard_fail = True
    for k in ("legacy", "artifacts", "migrated"):
        res["paths"][k] = {"path": paths[k], "exists": os.path.isdir(paths[k])}
    if not os.path.isdir(paths["legacy"]):
        hard_fail = True
    os.makedirs(paths["artifacts"], exist_ok=True)
    json.dump(res, open(os.path.join(paths["artifacts"], "readiness-tools.json"), "w"), indent=2)
    for t in res["tools"]:
        mark = "ok  " if t["found"] else ("FAIL" if t["required"] else "warn")
        print(f"[{mark}] {t['tool']:8} {t['version'] or 'not found'}  - {t['why']}")
    for k, v in res["paths"].items():
        print(f"[{'ok  ' if v['exists'] else 'warn'}] path {k}: {v['path']}")
    key = res["env"]["CURSOR_API_KEY"]
    print(f"[{'ok  ' if key else 'warn'}] CURSOR_API_KEY {'set' if key else 'not set'} (needed for --runtime sdk-local / cloud)")
    return 1 if hard_fail else 0


if __name__ == "__main__":
    sys.exit(main())
