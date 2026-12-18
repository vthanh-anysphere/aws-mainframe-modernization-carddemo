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

Functional parity % = matching cases / all defined cases, where a case matches when
all of its output files are byte-for-byte equal (or equal after the declared,
reviewed normalisations). Defined cases include the ones not measured yet (a case
manifest with "measured": false and a reason) and, with --programs, one placeholder
per program that no case names; they count as not passing. Measured parity % is the
same ratio over measured cases only and is reported beside it, never instead of it.
Record parity is shown alongside so partial progress is visible, but it never
counts toward the headline number.

With --programs the report also gives program coverage (programs exercised by a
measured case), and with --catalog rule coverage (approved rules listed in the
rules of a measured case, and of a passing one).

Layout expected (one directory per case; a single pair of files also works):
  golden/<case>/<output files>      produced by the legacy run (never edited)
  golden/<case>/inputs/             manifest case.json and inputs (parity-case/v1); not compared
  migrated-out/<case>/<output files> produced by the migrated run
The case contract is defined in the parity-testing skill; tools/parity_cases.py checks it.

Usage:
  python3 tools/parity.py --golden golden --actual migrated-out --threshold 95 \
      [--config modernization/parity/parity.config.json] [--report modernization/parity/report.md]
  python3 tools/parity.py --golden golden/STATEMENTS.OUT --actual migrated/STATEMENTS.OUT
  --cases 'poc-*,nightly' limits the run to one migration scope's cases (names or globs).
  --programs 'PGM1,PGM2' --catalog modernization/rules adds program and rule coverage.
  --diff-dir modernization/parity/diffs writes the diff artifacts of tools/parity_diff.py for every
  differing file (field-level when parity.config.json declares a layout for it).
  --exceptions <exceptions.json> (passed by tools/parity_run.py only when a named human's signed approval
  covers the file) reports parity over the cases it does not except beside the full number; the threshold
  is met on either.
  A --config path that does not exist means no normalisations (the report says so).

Exit codes: 0 parity >= threshold, 1 below threshold, 2 usage error.
"""
import argparse
import difflib
import glob
import json
import os
import re
import shutil
import sys

from parity_coverage import load_cases, split_list
from parity_diff import layout_for, load_layouts, write_diffs
from parity_exceptions import load as load_exceptions

DIFF_MARKER = ".parity-diffs"


def load_rules(path):
    if not path or not os.path.isfile(path):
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


def compare_file(g, a, reclen, rules, diffs=None):
    """diffs: {"dir", "case", "layouts"} to write the diff artifacts of a differing file."""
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
    out = {"file": os.path.basename(g), "status": "identical" if raw_equal else ("equal-after-normalisation" if norm_equal else "different"),
           "records": total, "matching": matching, "first_diff": first}
    if first and diffs:
        name = os.path.basename(g)
        w = write_diffs(diffs["case"], name, gr, ar, os.path.join(diffs["dir"], diffs["case"]),
                        layout=layout_for(name, diffs["layouts"]), record_length=reclen)
        out["diffs"] = {k: (os.path.relpath(v) if isinstance(v, str) else v) for k, v in w.items()}
    return out


def prepare_diff_dir(path):
    """Empty a diff directory this tool wrote before (it holds the marker file); refuse any other non-empty directory."""
    if os.path.isdir(path) and os.listdir(path):
        if not os.path.exists(os.path.join(path, DIFF_MARKER)):
            return f"--diff-dir {path} is not empty and was not written by parity.py; choose an empty directory"
        shutil.rmtree(path)
    os.makedirs(path, exist_ok=True)
    with open(os.path.join(path, DIFF_MARKER), "w", encoding="utf-8") as f:
        f.write("written by tools/parity.py --diff-dir; emptied on every run\n")
    return None


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--golden", required=True)
    ap.add_argument("--actual", required=True)
    ap.add_argument("--threshold", type=float, default=95.0)
    ap.add_argument("--record-length", type=int, default=0, help="fixed record length in bytes (default: newline-delimited)")
    ap.add_argument("--config", help="parity.config.json with approved normalisation rules")
    ap.add_argument("--report", help="write a Markdown report here")
    ap.add_argument("--json", help="write machine-readable results here")
    ap.add_argument("--cases", help="comma-separated case names or globs (one migration scope's cases); default: every case")
    ap.add_argument("--programs", help="comma-separated programs of the scope: program coverage, and a not-measured placeholder "
                                       "for each program that no case names")
    ap.add_argument("--catalog", help="rule catalog file or rules directory: rule coverage of the approved rules")
    ap.add_argument("--diff-dir", help="write unified, byte-level and field-level diffs of every differing file here "
                                       "(<dir>/<case>/<file>.diff|.bytes.txt|.fields.txt); emptied on every run")
    ap.add_argument("--exceptions", help="an approved exceptions file (parity-exceptions/v1); tools/parity_run.py passes it only "
                                         "after checking its signed approval")
    ap.add_argument("--exceptions-approved-by", help="who approved --exceptions, for the report")
    a = ap.parse_args()
    rules = load_rules(a.config)
    diffs = None
    if a.diff_dir:
        try:
            layouts = load_layouts(a.config)
        except (OSError, ValueError, LookupError) as e:
            print(f"bad layout in {a.config}: {e}", file=sys.stderr)
            return 2
        problem = prepare_diff_dir(a.diff_dir)
        if problem:
            print(problem, file=sys.stderr)
            return 2
        diffs = {"dir": a.diff_dir, "layouts": layouts}
    patterns = split_list(a.cases) if a.cases is not None else None
    programs = [p.upper() for p in split_list(a.programs)]

    found = load_cases(a.golden, patterns)
    if found is None:
        print(f"golden path not found: {a.golden}", file=sys.stderr)
        return 2
    if not found:
        print(f"no golden case under {a.golden}" + (f" matches --cases {a.cases}" if a.cases is not None else ""), file=sys.stderr)
        return 2

    results = []
    for c in found:
        base = {"case": c["case"], "measured": c["measured"], "programs": c["programs"], "rules": c["rules"]}
        if not c["measured"]:
            results.append(dict(base, **{"pass": False, "reason": c["reason"] or "not measured (no reason given)", "files": []}))
            continue
        if c.get("single_file"):
            pairs = [(a.golden, a.actual)]
        elif c["case"] == "default" and c["dir"] == a.golden:
            pairs = [(os.path.join(a.golden, f), os.path.join(a.actual, f)) for f in c["outputs"]]
        else:
            pairs = [(os.path.join(c["dir"], f), os.path.join(a.actual, c["case"], f)) for f in c["outputs"]]
        files = [compare_file(g, x, a.record_length, rules, dict(diffs, case=c["case"]) if diffs else None) for g, x in pairs]
        ok = bool(files) and all(f["status"] in ("identical", "equal-after-normalisation") for f in files)
        results.append(dict(base, **{"pass": ok, "files": files}))
    for p in programs:
        if not any(p in r["programs"] for r in results):
            results.append({"case": f"(no case) {p}", "measured": False, "programs": [p], "rules": [], "pass": False, "files": [],
                            "reason": "no parity case names this program"})

    measured = [r for r in results if r["measured"]]
    passed = sum(1 for r in results if r["pass"])
    total_recs = sum(f["records"] for r in results for f in r["files"])
    match_recs = sum(f["matching"] for r in results for f in r["files"])
    functional = 100.0 * passed / len(results) if results else 0.0
    measured_pct = 100.0 * passed / len(measured) if measured else 0.0
    record_pct = 100.0 * match_recs / total_recs if total_recs else 0.0
    summary = {"cases": len(results), "cases_measured": len(measured), "cases_not_measured": len(results) - len(measured),
               "cases_passing": passed, "functional_parity_pct": round(functional, 2), "measured_parity_pct": round(measured_pct, 2),
               "record_parity_pct": round(record_pct, 2), "threshold_pct": a.threshold,
               "normalisations_config": a.config if a.config and os.path.isfile(a.config) else None,
               "normalisations_applied": [r[2] for r in rules], "meets_threshold": functional >= a.threshold}
    if a.exceptions:
        entries, errors = load_exceptions(a.exceptions)
        if errors:
            print("\n".join("ERROR: " + e for e in errors), file=sys.stderr)
            return 2
        by_key = {e["key"]: e for e in entries}
        for r in results:
            e = by_key.get(r["case"])
            if e and not r["pass"]:
                r["excepted"] = {k: e[k] for k in ("reason", "owner", "follow_up") if e.get(k)}
        excepted = [r for r in results if r.get("excepted")]
        rest = len(results) - len(excepted)
        adjusted = 100.0 * passed / rest if rest else 0.0
        summary["exceptions"] = {"file": a.exceptions, "approved_by": a.exceptions_approved_by, "excepted": len(excepted),
                                 "parity_without_excepted_pct": round(adjusted, 2),
                                 "unused": sorted(k for k in by_key if not any(r["case"] == k and r.get("excepted") for r in results))}
        summary["meets_threshold_without_exceptions"] = summary["meets_threshold"]
        summary["meets_threshold"] = summary["meets_threshold"] or (rest > 0 and adjusted >= a.threshold)
    if programs:
        in_measured = [p for p in programs if any(p in r["programs"] for r in measured)]
        in_passing = [p for p in programs if any(p in r["programs"] for r in results if r["pass"])]
        summary["programs"] = {"total": len(programs), "measured": len(in_measured), "passing": len(in_passing),
                               "not_measured": [p for p in programs if p not in in_measured]}
    if a.catalog:
        approved = sorted(r["id"] for r in catalog_rules(a.catalog) if r.get("status") == "approved" and r.get("id")
                          and (not programs or r["id"][3:r["id"].rfind("-")] in programs))
        hit_m = {x for r in measured for x in r["rules"]}
        hit_p = {x for r in results if r["pass"] for x in r["rules"]}
        summary["rules"] = {"approved": len(approved), "exercised": sum(1 for x in approved if x in hit_m),
                            "passing": sum(1 for x in approved if x in hit_p), "not_exercised": [x for x in approved if x not in hit_m]}
    if a.json:
        os.makedirs(os.path.dirname(os.path.abspath(a.json)), exist_ok=True)
        json.dump({"summary": summary, "results": results}, open(a.json, "w"), indent=2)

    nm = summary["cases_not_measured"]
    exc = summary.get("exceptions")
    own = summary.get("meets_threshold_without_exceptions", summary["meets_threshold"])
    lines = ["# Parity report", "",
             f"**Functional parity: {summary['functional_parity_pct']}%** ({passed}/{len(results)} cases, {nm} not measured) - "
             f"threshold {a.threshold}% - " + ("MEETS THRESHOLD" if own else "BELOW THRESHOLD"), ""]
    if exc:
        lines += [f"**With approved exceptions: {exc['parity_without_excepted_pct']}%** ({passed}/{len(results) - exc['excepted']} cases; "
                  f"{exc['excepted']} excepted in `{exc['file']}`, approved by {exc['approved_by'] or '(not given)'}) - "
                  + ("MEETS THRESHOLD ON APPROVED EXCEPTIONS" if summary["meets_threshold"] and not own else
                     "MEETS THRESHOLD" if own else "BELOW THRESHOLD"), ""]
        if exc["unused"]:
            lines += ["Exceptions not used (the case passes or does not exist): " + ", ".join(exc["unused"]), ""]
    lines += [
             f"Measured parity: {summary['measured_parity_pct']}% ({passed}/{len(measured)} measured cases). Not-measured cases count as "
             "not passing in functional parity.", "",
             f"Record parity (informational): {summary['record_parity_pct']}% ({match_recs}/{total_recs} records)", ""]
    if "programs" in summary:
        s = summary["programs"]
        lines += [f"Program coverage: {s['measured']} of {s['total']} programs exercised by a measured case, {s['passing']} by a passing case"
                  + (f"; not measured: {', '.join(s['not_measured'])}" if s["not_measured"] else ""), ""]
    if "rules" in summary:
        s = summary["rules"]
        lines += [f"Rule coverage: {s['exercised']} of {s['approved']} approved rules exercised by a measured case, {s['passing']} by a passing case"
                  + (f"; not exercised: {', '.join(s['not_exercised'])}" if s["not_exercised"] else ""), ""]
    if rules:
        lines += ["Approved normalisations applied: " + ", ".join(summary["normalisations_applied"]), ""]
    elif a.config and not os.path.isfile(a.config):
        lines += [f"Normalisations: none ({a.config} does not exist)", ""]
    lines += ["| Case | Result | Files |", "|---|---|---|"]
    for r in results:
        tag = " (EXCEPTED: %s; owner %s)" % (r["excepted"].get("reason"), r["excepted"].get("owner")) if r.get("excepted") else ""
        if not r["measured"]:
            lines.append(f"| {r['case']} | NOT MEASURED{tag} | {r['reason']} |")
            continue
        lines.append(f"| {r['case']} | {'PASS' if r['pass'] else 'FAIL'}{tag} | " +
                     ", ".join(f"{f['file']}: {f['status']} ({f['matching']}/{f['records']})" for f in r["files"]) + " |")
    firsts = [(r["case"], f) for r in results for f in r["files"] if f["first_diff"]]
    if firsts:
        c, f = firsts[0]
        lines += ["", f"## First divergence (case `{c}`, file `{f['file']}`)", "", "```diff", f["first_diff"], "```",
                  "", "Fix the first divergence only, then re-run. Later hunks are usually cascade damage."]
    with_diffs = [(r["case"], f) for r in results for f in r["files"] if f.get("diffs")]
    if with_diffs:
        lines += ["", "## Diff artifacts", "", "| Case | File | Differing records | Unified | Byte-level | Field-level |", "|---|---|---|---|---|---|"]
        here = os.path.dirname(os.path.abspath(a.report)) if a.report else os.getcwd()
        for c, f in with_diffs:
            d = {k: (os.path.relpath(v, here) if isinstance(v, str) else v) for k, v in f["diffs"].items()}
            lines.append(f"| {c} | {f['file']} | {d['differing_records']} | `{d['unified']}` | `{d['bytes']}` | "
                         + (f"`{d['fields']}`" if d.get("fields") else "no layout in parity.config.json") + " |")
    text = "\n".join(lines) + "\n"
    if a.report:
        os.makedirs(os.path.dirname(os.path.abspath(a.report)), exist_ok=True)
        open(a.report, "w").write(text)
    print(text)
    return 0 if summary["meets_threshold"] else 1


def catalog_rules(path):
    files = sorted(glob.glob(os.path.join(path, "*.json")) + glob.glob(os.path.join(path, "programs", "*.json"))) if os.path.isdir(path) else [path]
    out = []
    for f in files:
        try:
            out.extend(json.load(open(f)).get("rules", []))
        except (OSError, ValueError, AttributeError):
            continue
    return out

if __name__ == "__main__":
    sys.exit(main())
