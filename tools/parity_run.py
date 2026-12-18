#!/usr/bin/env python3
"""One command for parity: run the migrated code on the golden inputs, compare, write the evidence.

  1. runs parity.actualCommand from modernize.config.json (it reads each case's
     golden/<case>/inputs/ and writes <parity.actualPath>/<case>/...), unless --no-run
  2. runs tools/parity.py with the approved normalisations and layouts
     (<artifacts>/parity/parity.config.json) and the rule catalog, and writes
       <out>/report.md      the headline numbers and the first divergence
       <out>/report.json    the same, machine-readable
       <out>/diffs/<case>/<file>.diff | .bytes.txt | .fields.txt
                            unified, byte-level and field-level diffs of every differing file
  3. applies <out>/exceptions.json (tools/parity_exceptions.py) only while a named human's signed
     approval covers its exact bytes (`modernize.mjs approve exceptions [--scope <id>]`); otherwise it says
     why the file is not applied and parity is measured over every case

Same inputs, same artifacts: nothing in them depends on the clock or the machine.
The phase 7 gate runs this command; run it locally or in CI the same way.

Usage:
  python3 tools/parity_run.py [--config modernize.config.json] [--out modernization/parity]
                              [--cases 'poc-*'] [--programs P1,P2] [--threshold 95] [--no-run] [--scope poc]
Exit codes: parity.py's (0 meets the threshold, 1 below it, 2 usage error), or the actual
command's exit code when it fails.
"""
import argparse
import json
import os
import shlex
import subprocess
import sys

from approvals import exceptions_problem, exceptions_record

TOOLS = os.path.dirname(os.path.abspath(__file__))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--config", default="modernize.config.json")
    ap.add_argument("--out", help="directory for report.md, report.json and diffs/ (default: <artifacts>/parity)")
    ap.add_argument("--cases", help="case names or globs (one scope's cases)")
    ap.add_argument("--programs", help="programs of the scope, for program coverage")
    ap.add_argument("--threshold", type=float, help="functional parity %% required (default: parity.thresholdPct)")
    ap.add_argument("--no-run", action="store_true", help="compare existing migrated outputs without running parity.actualCommand")
    ap.add_argument("--scope", help="the migration scope, whose approved <out>/exceptions.json the comparison applies")
    a = ap.parse_args()
    if not os.path.isfile(a.config):
        print(f"config not found: {a.config}", file=sys.stderr)
        return 2
    with open(a.config, encoding="utf-8") as f:
        cfg = json.load(f)
    root = os.path.dirname(os.path.abspath(a.config))
    parity, paths = cfg.get("parity", {}), cfg.get("paths", {})
    art = paths.get("artifacts", "modernization")
    out = a.out or os.path.join(art, "parity")

    if not a.no_run:
        cmd = parity.get("actualCommand")
        if not cmd:
            print("parity.actualCommand is not set in the config; set it or pass --no-run", file=sys.stderr)
            return 2
        print(f"$ {cmd}", flush=True)
        r = subprocess.run(["bash", "-c", cmd], cwd=root)
        if r.returncode != 0:
            print(f"parity.actualCommand failed (exit {r.returncode}); no comparison made", file=sys.stderr)
            return r.returncode

    args = [sys.executable, os.path.join(TOOLS, "parity.py"),
            "--golden", parity.get("goldenPath", "golden"), "--actual", parity.get("actualPath", "migrated-out"),
            "--threshold", str(a.threshold if a.threshold is not None else parity.get("thresholdPct", 95)),
            "--config", os.path.join(art, "parity", "parity.config.json"),
            "--report", os.path.join(out, "report.md"), "--json", os.path.join(out, "report.json"),
            "--diff-dir", os.path.join(out, "diffs")]
    if os.path.exists(os.path.join(root, art, "rules")):
        args += ["--catalog", os.path.join(art, "rules")]
    if a.cases:
        args += ["--cases", a.cases]
    if a.programs:
        args += ["--programs", a.programs]
    exc = os.path.join(out, "exceptions.json")
    if os.path.isfile(os.path.join(root, exc)):
        why = exceptions_problem(os.path.abspath(a.config), a.scope, os.path.join(root, exc))
        if why:
            print(f"{exc} is NOT applied: {why}. A named human approves it with: modernize.mjs approve exceptions"
                  + (f" --scope {a.scope}" if a.scope else "") + ' --by "Name, role"', flush=True)
        else:
            with open(os.path.join(root, art, ".runner-state.json"), encoding="utf-8") as f:
                rec, _ = exceptions_record(json.load(f), a.scope)
            by = rec["approved_by"] + (f" (delegated by {rec['delegated_by']})" if rec.get("delegated_by") else "")
            print(f"{exc} applied: approved by {by} at {rec['approved_at']}", flush=True)
            args += ["--exceptions", exc, "--exceptions-approved-by", by]
    print("$ " + " ".join(shlex.quote(x) for x in ["python3"] + args[1:]), flush=True)
    return subprocess.run(args, cwd=root).returncode


if __name__ == "__main__":
    sys.exit(main())
