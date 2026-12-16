#!/usr/bin/env python3
"""Phases 3 and 7 - Business-rule traceability gate.

Validates the business-rule catalog (modernization/rules/catalog.json) and,
optionally, that every approved rule is implemented and tested in the Java.

Catalog checks (phase 3 gate):
  * every rule has a unique id matching BR-<PROGRAM>-<NNN>
  * every rule cites at least one source location (file + line range) that
    exists in the legacy tree, and the cited lines are not blank
  * every rule has a status: proposed | approved | rejected | superseded
  * approved rules name an approver (SME sign-off for audit)

Coverage checks (phase 7 gate, with --code):
  * every approved rule id appears in main code (e.g. a @BusinessRule("BR-...")
    annotation or a "// BR-..." comment) AND in at least one test
  * no code references a rule id that is not in the catalog (orphans)

Writes a traceability matrix (Markdown) that auditors can read without
opening the code.

Usage:
  python3 tools/trace_check.py --catalog modernization/rules/catalog.json --legacy legacy \
      [--code migrated --main-glob src/main --test-glob src/test] [--matrix modernization/rules/TRACEABILITY.md]
"""
import argparse
import glob
import json
import os
import re
import sys

RULE_ID = re.compile(r"\bBR-[A-Z0-9#@$]+-\d{3}\b")
STATUSES = {"proposed", "approved", "rejected", "superseded"}


def scan_ids(root, sub):
    hits = {}
    base = os.path.join(root, sub) if sub else root
    if not os.path.isdir(base):
        return hits
    for d, _, files in os.walk(base):
        for f in files:
            if not f.endswith((".java", ".kt", ".sql", ".yaml", ".yml", ".xml", ".properties", ".feature")):
                continue
            p = os.path.join(d, f)
            for n, line in enumerate(open(p, encoding="utf-8", errors="replace"), 1):
                for m in RULE_ID.finditer(line):
                    hits.setdefault(m.group(0), []).append(f"{os.path.relpath(p, root)}:{n}")
    return hits


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--catalog", required=True,
                    help="catalog JSON file, or a rules directory: merges <dir>/*.json and <dir>/programs/*.json "
                         "(one file per program lets parallel agents work without write conflicts)")
    ap.add_argument("--legacy", required=True, help="legacy root that source refs are relative to (its parent dir)")
    ap.add_argument("--code", help="migrated project root; enables coverage checks")
    ap.add_argument("--main-glob", default="src/main")
    ap.add_argument("--test-glob", default="src/test")
    ap.add_argument("--matrix", help="write a Markdown traceability matrix here")
    a = ap.parse_args()

    if os.path.isdir(a.catalog):
        files = sorted(glob.glob(os.path.join(a.catalog, "*.json")) + glob.glob(os.path.join(a.catalog, "programs", "*.json")))
        if not files:
            print(json.dumps({"rules": 0, "errors": 1}), file=sys.stderr)
            sys.exit(f"no catalog files in {a.catalog}")
        rules = []
        for f in files:
            rules.extend(json.load(open(f)).get("rules", []))
    else:
        rules = json.load(open(a.catalog)).get("rules", [])
    errors, warnings = [], []
    seen = set()
    root = os.path.dirname(os.path.abspath(a.legacy.rstrip("/")))
    for r in rules:
        rid = r.get("id", "")
        if not RULE_ID.fullmatch(rid):
            errors.append(f"{rid or '<missing id>'}: id must match BR-<PROGRAM>-<NNN>")
        if rid in seen:
            errors.append(f"{rid}: duplicate id")
        seen.add(rid)
        if r.get("status") not in STATUSES:
            errors.append(f"{rid}: status must be one of {sorted(STATUSES)}")
        if r.get("status") == "approved" and not r.get("approved_by"):
            errors.append(f"{rid}: approved without approved_by (SME sign-off is required for audit)")
        srcs = r.get("source", [])
        if not srcs:
            errors.append(f"{rid}: no source references")
        for s in srcs:
            p = os.path.join(root, s.get("file", ""))
            if not os.path.isfile(p):
                errors.append(f"{rid}: source file not found: {s.get('file')}")
                continue
            lines = open(p, encoding="latin-1").read().split("\n")
            lo, hi = int(s.get("start_line", 0)), int(s.get("end_line", s.get("start_line", 0)))
            if lo < 1 or hi < lo or hi > len(lines):
                errors.append(f"{rid}: line range {lo}-{hi} outside {s.get('file')} ({len(lines)} lines)")
            elif not any(l.strip() for l in lines[lo - 1:hi]):
                errors.append(f"{rid}: cited lines {lo}-{hi} in {s.get('file')} are blank")
        if not r.get("statement"):
            errors.append(f"{rid}: missing plain-language statement")

    main_hits, test_hits = {}, {}
    if a.code:
        main_hits = scan_ids(a.code, a.main_glob)
        test_hits = scan_ids(a.code, a.test_glob)
        for r in rules:
            if r.get("status") != "approved":
                continue
            if r["id"] not in main_hits:
                errors.append(f"{r['id']}: approved but not referenced in {a.main_glob}")
            if r["id"] not in test_hits:
                errors.append(f"{r['id']}: approved but no test references it in {a.test_glob}")
        for rid in sorted(set(main_hits) | set(test_hits)):
            if rid not in seen:
                warnings.append(f"{rid}: referenced in code but not in the catalog (orphan)")

    if a.matrix:
        m = ["# Business-rule traceability matrix", "",
             "| Rule | Status | Approved by | Legacy source | Implementation | Tests |", "|---|---|---|---|---|---|"]
        for r in rules:
            src = "<br>".join(f"{s['file']}:{s.get('start_line')}-{s.get('end_line', s.get('start_line'))}" for s in r.get("source", []))
            m.append(f"| **{r['id']}** {r.get('title', '')} | {r.get('status')} | {r.get('approved_by') or ''} | {src} | "
                     f"{'<br>'.join(main_hits.get(r['id'], [])[:3])} | {'<br>'.join(test_hits.get(r['id'], [])[:3])} |")
        os.makedirs(os.path.dirname(os.path.abspath(a.matrix)), exist_ok=True)
        open(a.matrix, "w").write("\n".join(m) + "\n")

    approved = sum(1 for r in rules if r.get("status") == "approved")
    print(json.dumps({"rules": len(rules), "approved": approved, "errors": len(errors), "warnings": len(warnings)}, indent=2))
    for e in errors:
        print("ERROR  " + e)
    for w in warnings:
        print("WARN   " + w)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
