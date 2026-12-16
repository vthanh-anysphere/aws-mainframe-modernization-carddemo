#!/usr/bin/env python3
"""Phase 4 helper - run copybook_to_ddl.py over every in-scope record layout.

Selects copybooks referenced by in-scope programs (from inventory.json),
skips IBM system members (DFH*, CMQ*, SQLCA...) and screen maps, and writes
one draft DDL / Java record / mapping per copybook plus an index.

Usage: python3 tools/map_copybooks.py --inventory modernization/inventory/inventory.json --legacy legacy --out modernization/data
"""
import argparse
import json
import os
import subprocess
import sys

SYSTEM = ("DFH", "CMQ", "SQLCA", "SQLDA")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--inventory", required=True)
    ap.add_argument("--legacy", required=True)
    ap.add_argument("--out", required=True)
    a = ap.parse_args()
    inv = json.load(open(a.inventory))
    used = {c["name"] for p in inv["programs"] for c in p["facts"].get("copybooks", [])}
    root = os.path.dirname(os.path.abspath(a.legacy.rstrip("/")))
    files = {}
    for m in inv["members"]:
        if m["kind"] != "copybook":
            continue
        name = os.path.splitext(os.path.basename(m["file"]))[0].upper()
        if name in used and not name.startswith(SYSTEM) and "bms" not in m["file"].lower():
            files[name] = os.path.join(root, m["file"])
    here = os.path.dirname(os.path.abspath(__file__))
    index = []
    for name, path in sorted(files.items()):
        r = subprocess.run([sys.executable, os.path.join(here, "copybook_to_ddl.py"), path, "--out", a.out],
                           capture_output=True, text=True)
        if r.returncode == 0 and r.stdout.strip():
            index.append(json.loads(r.stdout.strip().splitlines()[-1]))
        else:
            index.append({"copybook": name, "error": (r.stderr or "no output").strip()[:300]})
    os.makedirs(a.out, exist_ok=True)
    json.dump({"copybooks": index}, open(os.path.join(a.out, "index.json"), "w"), indent=2)
    print(f"mapped {sum(1 for i in index if 'error' not in i)} copybooks, {sum(1 for i in index if 'error' in i)} errors -> {a.out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
