#!/usr/bin/env python3
"""Phase 2 gate: every program that uses a product the kit does not parse deeply is named in WAVES.md.

The phase 1 technology profile lists, for each product, every file it was found in. A
program whose source file is evidence for a product with less than deep kit support
(partial, detected only, not supported) needs a decision in the wave plan: which wave it
goes in and how the hand work is done. The gate fails if WAVES.md does not name it.

Exit 0 when every such program is named; exit 1 with one line per problem.

Usage:
  python3 tools/graph_gate.py --inventory modernization/inventory/inventory.json --waves modernization/graph/WAVES.md
"""
import argparse
import json
import os
import sys

from inventory_gate import mentions


def programs_needing_decision(inv):
    """{program_id: [(product name, support, file)]} for programs in files of below-deep products."""
    by_file = {}
    for p in inv.get("programs", []):
        by_file.setdefault(p["file"], []).append(p["program_id"])
    out = {}
    for prod in inv["technology_profile"]["products"]:
        if prod["support"] == "deep":
            continue
        for f in prod["files"]:
            for pid in by_file.get(f, ()):
                out.setdefault(pid, []).append((prod["name"], prod["support"], f))
    return out


def check(inv, waves_text):
    if "technology_profile" not in inv:
        return ["inventory.json has no technology profile (re-run phase 1 with tools/inventory.py)"], {}
    need = programs_needing_decision(inv)
    up = waves_text.upper()
    problems = []
    for pid in sorted(need):
        if not mentions(up, pid):
            prods = ", ".join("%s (%s)" % (n, s) for n, s, _ in need[pid])
            problems.append("WAVES.md does not name program %s (%s uses %s; say which wave and how the hand work "
                            "is done)" % (pid, need[pid][0][2], prods))
    return problems, need


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--inventory", required=True)
    ap.add_argument("--waves", required=True, help="WAVES.md")
    a = ap.parse_args()
    with open(a.inventory, encoding="utf-8") as f:
        inv = json.load(f)
    if not os.path.exists(a.waves):
        print("FAIL: %s does not exist" % a.waves)
        return 1
    with open(a.waves, encoding="utf-8") as f:
        text = f.read()
    problems, need = check(inv, text)
    if problems:
        print("FAIL: phase 2 graph gate, %d problems" % len(problems))
        for p in problems:
            print("  - " + p)
        return 1
    print("OK: phase 2 graph gate (%d programs using products below deep kit support, all named in WAVES.md)"
          % len(need))
    return 0


if __name__ == "__main__":
    sys.exit(main())
