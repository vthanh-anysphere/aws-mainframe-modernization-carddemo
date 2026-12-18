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
  * a rule approved by a delegate ("<agent>, delegated by <Name>") names a key in the approver
    registry that was issued as a delegate of that person, may approve 3-rules and is not revoked
    (or was revoked after the rule's approved_at): the same delegation `approve --key` honours

Coverage checks (phase 7 gate, with --code):
  * every approved rule id appears in main code (e.g. a @BusinessRule("BR-...")
    annotation or a "// BR-..." comment) AND in at least one test
  * no code references a rule id that is not in the catalog (orphans)

With --programs (a migration scope's owned programs), only those programs' rules are checked
and listed, every one of them needs its own rule file (<catalog>/programs/<PROGRAM>.json, with
an empty rules list when it has none), and rules of other scopes are not orphans.

Completeness (an empty or unreviewed catalog must not pass):
  --require-rules     (phase 3 gate) at least one rule in scope, and with --programs every program
                      has a rule or says in its rule file why it has none: "no_rules_reason": "<why>"
                      (a scope whose every program does so passes with zero rules).
  --require-approved  (phase 7 gate) --require-rules, plus at least one rule in scope is approved
                      unless every program gives a no_rules_reason, so coverage checks something.
  --require-decided   (phase 3 approval) --require-approved, plus no rule in scope is still
                      "proposed": the SME has approved, rejected or superseded each one.

Writes a traceability matrix (Markdown) that auditors can read without
opening the code.

Usage:
  python3 tools/trace_check.py --catalog modernization/rules/catalog.json --legacy legacy \
      [--code migrated --main-glob src/main --test-glob src/test] [--matrix modernization/rules/TRACEABILITY.md]
      [--programs PGM1,PGM2] [--require-rules | --require-approved | --require-decided] [--config modernize.config.json]
"""
import argparse
import glob
import json
import os
import re
import sys

from approvals import entry_limit, load_registry

RULE_ID = re.compile(r"\bBR-[A-Z0-9#@$]+-\d{3}\b")
DELEGATED = re.compile(r"\bdelegated by\b", re.I)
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


def delegation_errors(rules, config):
    """Rules approved in a delegate's name must match a delegate key the approver issued for phase 3."""
    if not rules:
        return []
    cfg = {}
    if os.path.isfile(config):
        with open(config, encoding="utf-8") as f:
            cfg = json.load(f)
    reg = load_registry(os.path.dirname(os.path.abspath(config)), cfg)
    errors = []
    for r in rules:
        rid, who = r.get("id", "?"), r["approved_by"]
        if reg["error"]:
            errors.append(f"{rid}: approved by delegate {who!r}, but no approver registry confirms the delegation: {reg['error']}")
            continue
        entry = next((e for e in reg["entries"] if e["name"] == who), None)
        if entry is None or not entry.get("delegated_by"):
            errors.append(f"{rid}: approved by {who!r}, which is not a delegate key in {reg['source']} (the approver issues one with "
                          "`approver init --delegated-by`)")
            continue
        limit = entry_limit({**entry, "scopes": None}, "3-rules", "", reg["source"])
        if limit:
            errors.append(f"{rid}: approved by delegate {who!r}, but {limit}")
        elif entry.get("revoked_at") and not ("" < str(r.get("approved_at") or "") < str(entry["revoked_at"])):
            errors.append(f"{rid}: approved by delegate {who!r}, whose key was revoked at {entry['revoked_at']}; "
                          "the rule needs an approved_at before then, or a new decision")
    return errors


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
    ap.add_argument("--programs", help="comma-separated programs of one migration scope: check only their rules, "
                                       "and require a rule file for each")
    ap.add_argument("--require-rules", action="store_true", help="fail when no rule is in scope (phase 3 gate)")
    ap.add_argument("--require-approved", action="store_true", help="fail when no rule in scope is approved (phase 7 gate)")
    ap.add_argument("--require-decided", action="store_true",
                    help="fail when a rule in scope is still proposed or none is approved (phase 3 approval)")
    ap.add_argument("--config", default="modernize.config.json",
                    help="project config; its approver registry confirms rules approved by a delegate")
    a = ap.parse_args()
    a.require_approved = a.require_approved or a.require_decided
    scope = [p.strip().upper() for p in a.programs.split(",") if p.strip()] if a.programs is not None else None

    if not os.path.exists(a.catalog):
        print(json.dumps({"rules": 0, "errors": 1}), file=sys.stderr)
        sys.exit(f"no rule catalog at {a.catalog}: run phase 3 first")
    if os.path.isdir(a.catalog):
        files = sorted(glob.glob(os.path.join(a.catalog, "*.json")) + glob.glob(os.path.join(a.catalog, "programs", "*.json")))
        if not files and scope is None:
            print(json.dumps({"rules": 0, "errors": 1}), file=sys.stderr)
            sys.exit(f"no catalog files in {a.catalog}")
        rules, no_rules = [], {}
        for f in files:
            doc = json.load(open(f))
            rules.extend(doc.get("rules", []))
            if os.path.dirname(f).endswith("programs") and str(doc.get("no_rules_reason") or "").strip():
                no_rules[os.path.basename(f)[:-5].upper()] = doc["no_rules_reason"].strip()
    else:
        rules, no_rules = json.load(open(a.catalog)).get("rules", []), {}
    errors, warnings = [], []
    known = {r.get("id", "") for r in rules}
    if scope is not None:
        for p in scope:
            if not os.path.isdir(a.catalog) or not os.path.isfile(os.path.join(a.catalog, "programs", p + ".json")):
                errors.append(f"{p}: no rule file for this program of the scope (write {os.path.join(a.catalog, 'programs', p + '.json')}, "
                              "with an empty rules list if it implements none)")
        rules = [r for r in rules if r.get("id", "").startswith("BR-") and r["id"][3:r["id"].rfind("-")] in scope]
    seen, delegated = set(), []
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
        elif r.get("status") == "approved" and DELEGATED.search(str(r["approved_by"])):
            delegated.append(r)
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

    errors += delegation_errors(delegated, a.config)

    if a.require_rules or a.require_approved:
        programs = scope if scope is not None else sorted({r.get("id", "")[3:r.get("id", "").rfind("-")] for r in rules} | set(no_rules))
        exempt = bool(programs) and all(p in no_rules for p in programs)
        what = "the scope (%s)" % ", ".join(scope) if scope is not None else "the catalog"
        if not rules and not exempt:
            errors.append(f"no business rules in {what}: extract them, or give each program without rules a "
                          "\"no_rules_reason\" in its rule file")
        for p in programs:
            has = any(r.get("id", "")[3:r.get("id", "").rfind("-")] == p for r in rules)
            if p in no_rules and has:
                errors.append(f"{p}: has rules and a no_rules_reason; keep one")
            elif scope is not None and rules and not has and p not in no_rules:
                errors.append(f"{p}: no rules and no \"no_rules_reason\" in its rule file")
        if a.require_decided:
            pending = [r.get("id", "?") for r in rules if r.get("status") == "proposed"]
            if pending:
                errors.append(f"{len(pending)} rule(s) in {what} still proposed (the SME approves, rejects or supersedes each): "
                              + ", ".join(pending[:20]) + (" ..." if len(pending) > 20 else ""))
        if a.require_approved:
            if rules and not exempt and not any(r.get("status") == "approved" for r in rules):
                errors.append(f"no approved rule in {what}: phase 7 would check nothing")

    main_hits, test_hits = {}, {}
    if a.code:
        main_hits = scan_ids(a.code, a.main_glob)
        test_hits = scan_ids(a.code, a.test_glob)
        proposed = [r["id"] for r in rules if r.get("status") == "proposed"]
        if proposed:
            warnings.append(f"{len(proposed)} proposed rule(s) are not checked for coverage until approved: " + ", ".join(proposed[:20]))
        for r in rules:
            if r.get("status") != "approved":
                continue
            if r["id"] not in main_hits:
                errors.append(f"{r['id']}: approved but not referenced in {a.main_glob}")
            if r["id"] not in test_hits:
                errors.append(f"{r['id']}: approved but no test references it in {a.test_glob}")
        for rid in sorted(set(main_hits) | set(test_hits)):
            if rid not in known:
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
