#!/usr/bin/env python3
"""Check parity cases against the case contract (schema parity-case/v1).

The contract (defined in the parity-testing skill, section "Case contract") is the interface
between the golden command (phase 5) and the migrated runner (phase 6):

  <golden>/<case>/<outputs>           every top-level file is a golden output; nothing else lives there
  <golden>/<case>/inputs/case.json    the case manifest (templates/parity-case.json)
  <golden>/<case>/inputs/<files>      the inputs, byte for byte as the legacy program read them
  <actual>/<case>/<outputs>           the migrated run writes the same file names

Errors: a case without inputs/case.json, a manifest that doesn't parse or breaks the schema, a
top-level file the manifest doesn't list as an output (a stray case.json, say) or a listed output
that is missing, an input file that is listed but missing or present but not listed, a fixed-length
file whose size isn't a multiple of its record_length, a line file without a final newline, a json
file that doesn't parse, and a not-measured case ("measured": false) that has outputs or no reason.
With --actual, every listed output of a measured case must exist under <actual>/<case>/ and no
other file may sit there. Checking no case at all is an error too: an empty golden path, a --cases
filter that matches nothing, or a --cases entry without wildcards that names a missing case.

Usage:
  python3 tools/parity_cases.py check --golden golden [--actual migrated-out] [--cases 'poc-*'] [--json out.json]

Exit codes: 0 no errors, 1 errors, 2 usage error. Output is deterministic.
"""
import argparse
import fnmatch
import json
import os
import re
import sys

SCHEMA = "parity-case/v1"
MANIFEST = "case.json"
INPUTS = "inputs"
KINDS = ("batch", "online")
FORMATS = ("fixed", "line", "json", "sql", "binary")
SOURCES = ("production-capture", "legacy-rerun", "online-recording")
CASE_RX = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]*$")
PROGRAM_RX = re.compile(r"^[A-Z0-9@#$][A-Z0-9@#$-]{0,29}$")


def files_in(d):
    return sorted(f for f in os.listdir(d) if os.path.isfile(os.path.join(d, f))) if os.path.isdir(d) else []


def check_file(path, spec, where):
    """Shape checks for one input or output file against its manifest entry."""
    errors = []
    fmt, data = spec.get("format"), open(path, "rb").read()
    if fmt == "fixed":
        n = spec.get("record_length")
        if not isinstance(n, int) or n <= 0:
            return errors
        if len(data) % n:
            errors.append("%s: %d bytes is not a whole number of %d-byte records (fixed-length files have no "
                          "newlines between records)" % (where, len(data), n))
    elif fmt == "line" and data and not data.endswith(b"\n"):
        errors.append("%s: a line file ends every record, the last one included, with a newline" % where)
    elif fmt == "json":
        try:
            json.loads(data.decode(spec.get("encoding") or "utf-8"))
        except (ValueError, LookupError) as e:
            errors.append("%s: not valid JSON (%s)" % (where, e))
    return errors


def check_entries(m, key, rel):
    errors, out = [], {}
    entries = m.get(key)
    if not isinstance(entries, list):
        return ["%s: %s must be a list" % (rel, key)], out
    for i, e in enumerate(entries):
        at = "%s: %s[%d]" % (rel, key, i)
        if not isinstance(e, dict) or not isinstance(e.get("file"), str) or not e["file"]:
            errors.append("%s needs a file name" % at)
            continue
        if "/" in e["file"] or "\\" in e["file"] or e["file"] in (MANIFEST, INPUTS):
            errors.append("%s: file %r must be a plain file name, not %s" % (at, e["file"], MANIFEST if e["file"] == MANIFEST else "a path"))
            continue
        if e["file"] in out:
            errors.append("%s: %s is listed twice" % (at, e["file"]))
        if e.get("format") not in FORMATS:
            errors.append("%s: format must be one of %s" % (at, ", ".join(FORMATS)))
        if e.get("format") == "fixed" and not (isinstance(e.get("record_length"), int) and e["record_length"] > 0):
            errors.append("%s: a fixed-length file needs a positive integer record_length" % at)
        if e.get("encoding") is not None:
            try:
                "".encode(e["encoding"])
            except (LookupError, TypeError):
                errors.append("%s: unknown encoding %r" % (at, e["encoding"]))
        out[e["file"]] = e
    return errors, out


def check_case(golden, name, actual=None):
    """Returns (summary dict, errors) for one case directory."""
    cdir = os.path.join(golden, name)
    rel = "%s/%s" % (os.path.basename(os.path.normpath(golden)), name)
    mpath = os.path.join(cdir, INPUTS, MANIFEST)
    summary = {"case": name, "measured": None, "programs": [], "rules": [], "outputs": []}
    if not CASE_RX.match(name):
        return summary, ["%s: case names are letters, digits, '.', '_' and '-'" % rel]
    if not os.path.isfile(mpath):
        hint = " (found %s at the top of the case; it belongs in %s/)" % (MANIFEST, INPUTS) \
            if os.path.isfile(os.path.join(cdir, MANIFEST)) else ""
        return summary, ["%s: missing %s/%s%s" % (rel, INPUTS, MANIFEST, hint)]
    mrel = "%s/%s/%s" % (rel, INPUTS, MANIFEST)
    try:
        with open(mpath, encoding="utf-8") as f:
            m = json.load(f)
    except ValueError as e:
        return summary, ["%s: not valid JSON (%s)" % (mrel, e)]
    if not isinstance(m, dict):
        return summary, ["%s: must be a JSON object" % mrel]
    errors = []
    if m.get("schema") != SCHEMA:
        errors.append("%s: schema must be %r" % (mrel, SCHEMA))
    if m.get("case") != name:
        errors.append("%s: case is %r but the directory is %r" % (mrel, m.get("case"), name))
    if m.get("kind") not in KINDS:
        errors.append("%s: kind must be one of %s" % (mrel, ", ".join(KINDS)))
    progs = m.get("programs")
    if not isinstance(progs, list) or not progs or not all(isinstance(p, str) and PROGRAM_RX.match(p) for p in progs):
        errors.append("%s: programs must be a non-empty list of upper-case program ids" % mrel)
        progs = []
    measured = m.get("measured", True)
    if not isinstance(measured, bool):
        errors.append("%s: measured must be true or false" % mrel)
        measured = True
    if not measured and not (isinstance(m.get("reason"), str) and m["reason"].strip()):
        errors.append("%s: a not-measured case needs a reason" % mrel)
    rules = m.get("rules", [])
    if not isinstance(rules, list) or not all(isinstance(r, str) for r in rules):
        errors.append("%s: rules must be a list of rule ids" % mrel)
        rules = []
    if m.get("source") is not None and m["source"] not in SOURCES:
        errors.append("%s: source must be one of %s" % (mrel, ", ".join(SOURCES)))
    for key in ("env", "entry"):
        if not isinstance(m.get(key, {}), dict):
            errors.append("%s: %s must be an object" % (mrel, key))
    e_in, inputs = check_entries(m, "inputs", mrel)
    e_out, outputs = check_entries(m, "outputs", mrel)
    errors += e_in + e_out
    if not measured and outputs:
        errors.append("%s: a not-measured case lists no outputs" % mrel)

    top = files_in(cdir)
    dirs = sorted(d for d in os.listdir(cdir) if os.path.isdir(os.path.join(cdir, d)) and d != INPUTS)
    for d in dirs:
        errors.append("%s/%s/: only %s/ may sit beside the outputs; parity.py ignores other folders" % (rel, d, INPUTS))
    for f in top:
        if f not in outputs:
            errors.append("%s/%s: top-level files are compared as outputs, but the manifest doesn't list it%s"
                          % (rel, f, "" if measured else " (a not-measured case has no outputs)"))
    for f, spec in sorted(outputs.items()):
        p = os.path.join(cdir, f)
        if not os.path.isfile(p):
            errors.append("%s/%s: listed output is missing" % (rel, f))
        elif spec.get("format") in FORMATS:
            errors += check_file(p, spec, "%s/%s" % (rel, f))
    have = [f for f in files_in(os.path.join(cdir, INPUTS)) if f != MANIFEST]
    for f in have:
        if f not in inputs:
            errors.append("%s/%s/%s: input file not listed in the manifest" % (rel, INPUTS, f))
    for f, spec in sorted(inputs.items()):
        p = os.path.join(cdir, INPUTS, f)
        if not os.path.isfile(p):
            errors.append("%s/%s/%s: listed input is missing" % (rel, INPUTS, f))
        elif spec.get("format") in FORMATS:
            errors += check_file(p, spec, "%s/%s/%s" % (rel, INPUTS, f))

    if actual is not None and measured:
        adir = os.path.join(actual, name)
        arel = "%s/%s" % (os.path.basename(os.path.normpath(actual)), name)
        got = files_in(adir)
        for f in sorted(outputs):
            if f not in got:
                errors.append("%s/%s: the migrated run did not write this output" % (arel, f))
        for f in got:
            if f not in outputs:
                errors.append("%s/%s: not an output of the case; write exactly the files the manifest lists" % (arel, f))
    summary.update(measured=measured, programs=list(progs), rules=list(rules), outputs=sorted(outputs),
                   reason=m.get("reason") if not measured else None)
    return summary, errors


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    c = sub.add_parser("check", help="validate case directories against parity-case/v1")
    c.add_argument("--golden", required=True)
    c.add_argument("--actual", help="also check the migrated run's output folder")
    c.add_argument("--cases", help="comma-separated case names or globs (one migration scope's cases); default: every case")
    c.add_argument("--json", help="write per-case results here")
    a = ap.parse_args(argv)
    if not os.path.isdir(a.golden):
        print("golden path is not a directory of cases: %s" % a.golden, file=sys.stderr)
        return 2
    names = sorted(d for d in os.listdir(a.golden) if os.path.isdir(os.path.join(a.golden, d)))
    errors = []
    if a.cases is not None:
        pats = [p.strip() for p in a.cases.split(",") if p.strip()]
        errors += ["--cases names %s, but there is no case directory %s/%s" % (p, os.path.basename(os.path.normpath(a.golden)), p)
                   for p in pats if not any(ch in p for ch in "*?[") and p not in names]
        names = [n for n in names if any(fnmatch.fnmatchcase(n, p) for p in pats)]
    else:
        errors += ["%s/%s: golden files belong in case directories (<golden>/<case>/)" % (os.path.basename(os.path.normpath(a.golden)), f)
                   for f in files_in(a.golden)]
    if not names:
        errors.append("no golden case %s in %s: a harness with no case checks nothing" % (
            "matches --cases %s" % a.cases if a.cases is not None else "directory", a.golden))
    results = []
    for n in names:
        s, e = check_case(a.golden, n, a.actual)
        results.append(dict(s, errors=e))
        errors += e
    measured = sum(1 for r in results if r["measured"])
    summary = {"cases": len(results), "measured": measured, "not_measured": sum(1 for r in results if r["measured"] is False),
               "errors": len(errors)}
    if a.json:
        os.makedirs(os.path.dirname(os.path.abspath(a.json)), exist_ok=True)
        with open(a.json, "w", encoding="utf-8") as f:
            json.dump({"schema": SCHEMA, "summary": summary, "cases": results}, f, indent=2)
            f.write("\n")
    print(json.dumps(summary, indent=2))
    for e in errors:
        print("ERROR: %s" % e, file=sys.stderr)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
