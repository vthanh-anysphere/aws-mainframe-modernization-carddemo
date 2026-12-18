#!/usr/bin/env python3
"""Phase 7 - approved parity exceptions (schema parity-exceptions/v1).

Some cases cannot reach parity where the migration runs: they need the mainframe, a recorded CICS or MQ
session, or a Db2 behaviour the emulator does not have. Each such case goes into
<artifacts>/parity[/<scope>]/exceptions.json with a reason and an owner (templates/parity-exceptions.json).
A named human approves the file as it is (`modernize.mjs approve exceptions [--scope <id>]`), which signs its
bytes. The phase 7 gate (tools/parity_run.py) then measures parity over the cases the file does not except,
and reports the full number beside it. An exceptions file that is not approved, does not verify, or changed
since approval is not applied, so --force is never the way past phase 7.

  {
    "schema": "parity-exceptions/v1",
    "exceptions": [
      {"case": "poc-open-failure", "reason": "needs z/OS abend behaviour", "owner": "Name, role",
       "follow_up": "capture on the mainframe test LPAR"},
      {"program": "PGMX", "reason": "no case can run off the mainframe", "owner": "Name, role"}
    ]
  }

An entry names a case (a case folder under the golden path) or a program (the "(no case) PGM" placeholder
parity.py adds for a program no case names). reason and owner are required.

Usage:
  python3 tools/parity_exceptions.py check --file modernization/parity/poc/exceptions.json --golden golden \
      [--cases 'poc-*'] [--programs 'PGM1,PGM2']
Exit codes: 0 valid, 1 invalid, 2 usage error. Python 3 stdlib only.
"""
import argparse
import json
import os
import sys

from parity_coverage import load_cases, split_list

SCHEMA = "parity-exceptions/v1"
PLACEHOLDER = "(no case) "


def load(path):
    """(entries, errors) for an exceptions file."""
    try:
        with open(path, encoding="utf-8") as f:
            doc = json.load(f)
    except (OSError, ValueError) as e:
        return [], ["%s: %s" % (path, e)]
    if not isinstance(doc, dict) or doc.get("schema") != SCHEMA:
        return [], ["%s: schema must be %s" % (path, SCHEMA)]
    entries = doc.get("exceptions")
    if not isinstance(entries, list) or not entries:
        return [], ["%s: exceptions must be a non-empty list" % path]
    errors, out = [], []
    for i, e in enumerate(entries):
        where = "%s: exceptions[%d]" % (path, i)
        if not isinstance(e, dict):
            errors.append("%s is not an object" % where)
            continue
        if bool(e.get("case")) == bool(e.get("program")):
            errors.append("%s names exactly one of case or program" % where)
        for k in ("reason", "owner"):
            if not str(e.get(k) or "").strip():
                errors.append("%s has no %s" % (where, k))
        key = e.get("case") or PLACEHOLDER + str(e.get("program") or "").upper()
        if key in [x["key"] for x in out]:
            errors.append("%s repeats %s" % (where, key))
        out.append(dict(e, key=key))
    return out, errors


def check(entries, golden, patterns, programs):
    """Errors for entries that name no case of this scope."""
    cases = load_cases(golden, patterns) or []
    names = {c["case"] for c in cases}
    named = {p for c in cases for p in c["programs"]}
    errors = []
    for e in entries:
        if e.get("case") and e["case"] not in names:
            errors.append("exception for case %s: no such case under %s%s" % (e["case"], golden, " matching --cases" if patterns else ""))
        if e.get("program"):
            p = str(e["program"]).upper()
            if programs and p not in programs:
                errors.append("exception for program %s: not a program of this scope (%s)" % (p, ", ".join(programs)))
            elif p in named:
                errors.append("exception for program %s: a case names it; except that case instead" % p)
    return errors


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    c = sub.add_parser("check")
    c.add_argument("--file", required=True)
    c.add_argument("--golden", required=True)
    c.add_argument("--cases")
    c.add_argument("--programs")
    a = ap.parse_args(argv)
    if not os.path.isfile(a.file):
        print("no exceptions file: %s" % a.file, file=sys.stderr)
        return 2
    entries, errors = load(a.file)
    errors += check(entries, a.golden, split_list(a.cases) if a.cases is not None else None, [p.upper() for p in split_list(a.programs)])
    for e in errors:
        print("ERROR: %s" % e)
    print("%s: %d exception(s), %d error(s)" % (a.file, len(entries), len(errors)))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
