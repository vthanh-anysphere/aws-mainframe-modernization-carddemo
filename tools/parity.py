#!/usr/bin/env python3
"""Phase 7 - Parity verification.

Compares legacy ("golden") outputs with migrated outputs and reports
*functional parity* as a number a steering committee can track, plus the exact
first divergence an agent can fix.

Two levels, both reported:
  * byte-for-byte  - per output file, identical or not (the bar for batch jobs)
  * record parity  - per test case, the share of output records (lines, or
                     fixed-width records with --record-length) that match
                     exactly, position by position, after optional
                     normalisation rules declared in parity.config.json

Functional parity % = matching cases / total cases, where a case matches when
all of its output files are byte-for-byte equal (or equal after the declared,
reviewed normalisations). Record parity is shown alongside so partial progress
is visible, but it never counts toward the headline number.

Layout expected (one directory per case; a single pair of files also works):
  golden/<case>/<output files>      produced by the legacy run (never edited)
  migrated-out/<case>/<output files> produced by the migrated run

Usage:
  python3 tools/parity.py --golden golden --actual migrated-out --threshold 95 \
      [--config modernization/parity/parity.config.json] [--report modernization/parity/report.md]
  python3 tools/parity.py --golden golden/STATEMENTS.OUT --actual migrated/STATEMENTS.OUT

Exit codes: 0 parity >= threshold, 1 below threshold, 2 usage error.
"""
import argparse
import difflib
import json
import os
import re
import sys


def load_rules(path):
    if not path:
        return []
    cfg = json.load(open(path))
    rules = []
    for r in cfg.get("normalize", []):
        if not r.get("approved_by"):
            print(f"WARNING: normalisation '{r.get('name')}' has no approved_by; ignoring it", file=sys.stderr)
            continue
        rules.append((re.compile(r["pattern"]), r.get("replace", ""), r.get("name")))
    return rules


def records(path, reclen, rules):
    data = open(path, "rb").read()
    if reclen:
        recs = [data[i:i + reclen] for i in range(0, len(data), reclen)]
    else:
        recs = data.split(b"\n")
        if recs and recs[-1] == b"":
            recs.pop()
    out = []
    for r in recs:
        s = r.decode("latin-1")
        for rx, rep, _ in rules:
            s = rx.sub(rep, s)
        out.append(s)
    return out


def compare_file(g, a, reclen, rules):
    if not os.path.exists(a):
        return {"file": os.path.basename(g), "status": "missing", "records": 0, "matching": 0, "first_diff": None}
    raw_equal = open(g, "rb").read() == open(a, "rb").read()
    gr, ar = records(g, reclen, rules), records(a, reclen, rules)
    matching = sum(1 for x, y in zip(gr, ar) if x == y)
    total = max(len(gr), len(ar))
    norm_equal = gr == ar
    first = None
    if not norm_equal:
        diff = list(difflib.unified_diff(gr, ar, "golden", "migrated", n=2, lineterm=""))
        first = "\n".join(diff[:14])
    return {"file": os.path.basename(g), "status": "identical" if raw_equal else ("equal-after-normalisation" if norm_equal else "different"),
            "records": total, "matching": matching, "first_diff": first}


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--golden", required=True)
    ap.add_argument("--actual", required=True)
    ap.add_argument("--threshold", type=float, default=95.0)
    ap.add_argument("--record-length", type=int, default=0, help="fixed record length in bytes (default: newline-delimited)")
    ap.add_argument("--config", help="parity.config.json with approved normalisation rules")
    ap.add_argument("--report", help="write a Markdown report here")
    ap.add_argument("--json", help="write machine-readable results here")
    a = ap.parse_args()
    rules = load_rules(a.config)

    cases = []
    if os.path.isfile(a.golden):
        cases.append(("default", [(a.golden, a.actual)]))
    elif os.path.isdir(a.golden):
        entries = sorted(os.listdir(a.golden))
        subdirs = [e for e in entries if os.path.isdir(os.path.join(a.golden, e))]
        if subdirs:
            for c in subdirs:
                gdir = os.path.join(a.golden, c)
                cases.append((c, [(os.path.join(gdir, f), os.path.join(a.actual, c, f)) for f in sorted(os.listdir(gdir))
                                  if os.path.isfile(os.path.join(gdir, f))]))
        else:
            cases.append(("default", [(os.path.join(a.golden, f), os.path.join(a.actual, f)) for f in entries]))
    else:
        print(f"golden path not found: {a.golden}", file=sys.stderr)
        return 2

    results = []
    for name, pairs in cases:
        files = [compare_file(g, x, a.record_length, rules) for g, x in pairs]
        ok = bool(files) and all(f["status"] in ("identical", "equal-after-normalisation") for f in files)
        results.append({"case": name, "pass": ok, "files": files})
    passed = sum(1 for r in results if r["pass"])
    total_recs = sum(f["records"] for r in results for f in r["files"])
    match_recs = sum(f["matching"] for r in results for f in r["files"])
    functional = 100.0 * passed / len(results) if results else 0.0
    record_pct = 100.0 * match_recs / total_recs if total_recs else 0.0
    summary = {"cases": len(results), "cases_passing": passed, "functional_parity_pct": round(functional, 2),
               "record_parity_pct": round(record_pct, 2), "threshold_pct": a.threshold,
               "normalisations_applied": [r[2] for r in rules], "meets_threshold": functional >= a.threshold}
    if a.json:
        os.makedirs(os.path.dirname(os.path.abspath(a.json)), exist_ok=True)
        json.dump({"summary": summary, "results": results}, open(a.json, "w"), indent=2)
    lines = ["# Parity report", "",
             f"**Functional parity: {summary['functional_parity_pct']}%** ({passed}/{len(results)} cases) - threshold {a.threshold}% - "
             + ("MEETS THRESHOLD" if summary["meets_threshold"] else "BELOW THRESHOLD"), "",
             f"Record parity (informational): {summary['record_parity_pct']}% ({match_recs}/{total_recs} records)", ""]
    if rules:
        lines += ["Approved normalisations applied: " + ", ".join(summary["normalisations_applied"]), ""]
    lines += ["| Case | Result | Files |", "|---|---|---|"]
    for r in results:
        lines.append(f"| {r['case']} | {'PASS' if r['pass'] else 'FAIL'} | " +
                     ", ".join(f"{f['file']}: {f['status']} ({f['matching']}/{f['records']})" for f in r["files"]) + " |")
    firsts = [(r["case"], f) for r in results for f in r["files"] if f["first_diff"]]
    if firsts:
        c, f = firsts[0]
        lines += ["", f"## First divergence (case `{c}`, file `{f['file']}`)", "", "```diff", f["first_diff"], "```",
                  "", "Fix the first divergence only, then re-run. Later hunks are usually cascade damage."]
    text = "\n".join(lines) + "\n"
    if a.report:
        os.makedirs(os.path.dirname(os.path.abspath(a.report)), exist_ok=True)
        open(a.report, "w").write(text)
    print(text)
    return 0 if summary["meets_threshold"] else 1


if __name__ == "__main__":
    sys.exit(main())
