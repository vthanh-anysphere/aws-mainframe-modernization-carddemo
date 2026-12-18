#!/usr/bin/env python3
"""Phases 5 and 7 - which parity cases exist, which are measured, and what they cover.

A case is a directory <goldenPath>/<case>/. Its top-level files are the golden outputs; its manifest
<case>/inputs/case.json (schema parity-case/v1, see templates/parity-case.json and the parity-testing
skill) names the programs it exercises, the rules it covers and whether it is measured. A case with
"measured": false has no golden outputs yet and must give a reason; it still counts as a case, so it
lowers functional parity instead of disappearing from it. A case directory without a manifest is
treated as measured when it has outputs (the layout before manifests existed); it covers no program.

`check` is the phase 5 coverage gate:
  * at least one case matches --cases, and at least one of them is measured with golden outputs
  * a measured case has top-level output files; a not-measured case has none and gives a reason
  * with --programs (a scope's owned programs), every program appears in some case's programs, measured
    or not, so a program can't be left out of the denominator by having no case at all

Usage:
  python3 tools/parity_coverage.py check --golden golden [--cases 'poc-*'] [--programs 'PGM1,PGM2']

Exit codes: 0 pass, 1 gate failure, 2 usage error. Python 3 stdlib only.
"""
import argparse
import fnmatch
import json
import os
import sys

from parity_cases import INPUTS, MANIFEST, SCHEMA

# Field names of the parity-case/v1 manifest that this module reads (tools/parity_cases.py checks the rest).
CASE = {"manifest": os.path.join(INPUTS, MANIFEST), "schema": SCHEMA,
        "measured": "measured", "reason": "reason", "programs": "programs", "rules": "rules"}


def split_list(text):
    return [x.strip() for x in (text or "").split(",") if x.strip()]


def top_files(d):
    return sorted(f for f in os.listdir(d) if os.path.isfile(os.path.join(d, f)))


def load_cases(golden, patterns=None):
    """Cases under golden as dicts: case, dir, outputs (top-level files), manifest (or None), measured, reason,
    programs, rules. A golden path that is a file is one measured case named 'default'."""
    if os.path.isfile(golden):
        return [{"case": "default", "dir": os.path.dirname(golden) or ".", "outputs": [os.path.basename(golden)], "manifest": None,
                 "measured": True, "reason": None, "programs": [], "rules": [], "single_file": True}]
    if not os.path.isdir(golden):
        return None
    entries = sorted(os.listdir(golden))
    subdirs = [e for e in entries if os.path.isdir(os.path.join(golden, e))]
    if not subdirs:
        if not top_files(golden):
            return []
        return [{"case": "default", "dir": golden, "outputs": top_files(golden), "manifest": None, "measured": True,
                 "reason": None, "programs": [], "rules": []}]
    out = []
    for c in subdirs:
        if patterns is not None and not any(fnmatch.fnmatchcase(c, p) for p in patterns):
            continue
        d = os.path.join(golden, c)
        mpath = os.path.join(d, CASE["manifest"])
        manifest = None
        if os.path.isfile(mpath):
            try:
                with open(mpath, encoding="utf-8") as f:
                    manifest = json.load(f)
            except (OSError, ValueError) as e:
                manifest = {"_error": str(e)}
        m = manifest if isinstance(manifest, dict) else {}
        out.append({"case": c, "dir": d, "outputs": top_files(d), "manifest": manifest,
                    "measured": m.get(CASE["measured"]) is not False, "reason": m.get(CASE["reason"]),
                    "programs": [str(p).upper() for p in m.get(CASE["programs"]) or []],
                    "rules": [str(r) for r in m.get(CASE["rules"]) or []]})
    return out


def check(cases, programs):
    errors = []
    measured = [c for c in cases if c["measured"]]
    for c in cases:
        where = os.path.join(c["dir"], CASE["manifest"])
        if isinstance(c["manifest"], dict) and "_error" in c["manifest"]:
            errors.append(f"{c['case']}: {where} is not valid JSON ({c['manifest']['_error']})")
        if c["measured"] and not c["outputs"]:
            errors.append(f"{c['case']}: measured case with no golden output files at the top of {c['dir']} "
                          f"(capture them, or set \"{CASE['measured']}\": false with a \"{CASE['reason']}\" in {where})")
        if not c["measured"]:
            if c["outputs"]:
                errors.append(f"{c['case']}: \"{CASE['measured']}\": false but {c['dir']} has output files ({', '.join(c['outputs'][:3])})")
            if not str(c["reason"] or "").strip():
                errors.append(f"{c['case']}: not measured without a \"{CASE['reason']}\" in {where}")
    if cases and not any(c["outputs"] for c in measured):
        errors.append("no measured case has golden outputs: phase 5 needs at least one captured case before phase 7 can measure parity")
    for p in programs or []:
        if not any(p in c["programs"] for c in cases):
            errors.append(f"{p}: no parity case names this program in \"{CASE['programs']}\" (add a case, or a not-measured case "
                          f"with \"{CASE['measured']}\": false and a \"{CASE['reason']}\")")
    return errors


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    c = sub.add_parser("check", help="phase 5 coverage gate")
    c.add_argument("--golden", required=True)
    c.add_argument("--cases", help="comma-separated case names or globs (one migration scope's cases); default: every case")
    c.add_argument("--programs", help="comma-separated programs that must each appear in some case")
    a = ap.parse_args(argv)
    patterns = split_list(a.cases) if a.cases is not None else None
    programs = [p.upper() for p in split_list(a.programs)]
    cases = load_cases(a.golden, patterns)
    if cases is None:
        print(f"ERROR: golden path not found: {a.golden}")
        return 1
    if not cases:
        print(f"ERROR: no case under {a.golden}" + (f" matches --cases {a.cases}" if a.cases is not None else ""))
        return 1
    errors = check(cases, programs)
    measured = [x for x in cases if x["measured"]]
    covered = [p for p in programs if any(p in x["programs"] for x in measured)]
    print(json.dumps({"cases": len(cases), "measured": len(measured), "not_measured": len(cases) - len(measured),
                      "programs": len(programs), "programs_measured": len(covered), "errors": len(errors)}, indent=2))
    for x in cases:
        if not x["measured"]:
            print(f"NOT MEASURED  {x['case']}: {x['reason']}")
    for e in errors:
        print("ERROR: " + e)
    if not errors:
        print(f"OK: parity harness coverage ({len(measured)} of {len(cases)} case(s) measured"
              + (f", {len(covered)} of {len(programs)} program(s) in a measured case" if programs else "") + ")")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
