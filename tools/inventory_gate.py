#!/usr/bin/env python3
"""Phase 1 gate: check that inventory.json is sound and FINDINGS.md explains it.

Usage:
  python3 tools/inventory_gate.py --inventory modernization/inventory/inventory.json \
      --findings modernization/inventory/FINDINGS.md [--legacy legacy]

Fails (exit 1) when any of these is true:
  * inventory.json is not schema mainframe-inventory/v3, has no technology profile, or a fact has no
    usable file:line (with --legacy: the cited file must exist and the line must be inside it);
  * FINDINGS.md is missing a required section or still contains template placeholders;
  * a product in the technology profile with less than deep kit support (partial, detected only,
    not supported) is not named in the FINDINGS.md section "Technology profile";
  * an item the tool could not settle is not mentioned in FINDINGS.md: unknown members, parse gaps,
    programs referenced but missing, programs with no inbound reference, unresolved copybooks and
    programs, unresolved dynamic targets, missing PROCs and control members, scheduled jobs without
    JCL, and Db2 tables used without a definition;
  * a table row in FINDINGS.md has no file:line citation, or cites a file or line that does not exist.

Deterministic, offline, Python 3 standard library only.
"""
import argparse
import json
import os
import re
import sys

SCHEMA = "mainframe-inventory/v3"
TECH_SECTION = "Technology profile"

REQUIRED_SECTIONS = [
    "Summary",
    TECH_SECTION,
    "Classified unknown members",
    "Parse gaps",
    "Unresolved references",
    "Programs referenced but missing",
    "Programs with no inbound reference",
    "Online entry points",
    "Batch jobs and schedule",
    "Data stores and users",
    "Shared copybooks",
    "Build and runtime options",
    "Programs by complexity",
    "Open questions",
]

PLACEHOLDER = re.compile(r"<(?:system name|[a-z][a-z /_-]*)>|\bTODO\b|\bTBD\b|\bFIXME\b|^\s*-\s*\w[\w ]*:\s*N\b", re.M)
CITATION = re.compile(r"`?((?:[A-Za-z0-9_$#@.-]+/)+[A-Za-z0-9_$#@.-]+|[A-Za-z0-9_$#@-]+\.[A-Za-z0-9]+):(\d+)(?:-(\d+))?`?")


def walk_facts(obj):
    if isinstance(obj, dict):
        if "file" in obj and "line" in obj:
            yield obj
        for v in obj.values():
            yield from walk_facts(v)
    elif isinstance(obj, list):
        for v in obj:
            yield from walk_facts(v)


class Files:
    """Resolves a cited path against the legacy tree, its parent, or the working directory."""

    def __init__(self, legacy, extra_roots):
        self.roots = []
        if legacy:
            legacy = os.path.abspath(legacy.rstrip("/"))
            self.roots += [os.path.dirname(legacy), legacy]
        self.roots += extra_roots + [os.getcwd()]
        self.lengths = {}

    def length(self, rel):
        if rel in self.lengths:
            return self.lengths[rel]
        n = None
        for root in self.roots:
            p = os.path.join(root, rel)
            if os.path.isfile(p):
                with open(p, "r", encoding="latin-1") as fh:
                    n = sum(1 for _ in fh)
                break
        self.lengths[rel] = n
        return n


def must_explain(inv):
    """(category, name) pairs the findings must mention by name."""
    x = inv.get("xref", {})
    s = inv.get("summary", {})
    items = []
    for m in inv.get("members", []):
        if m.get("kind") == "unknown":
            items.append(("unknown member", os.path.basename(m["file"])))
    for g in inv.get("parse_gaps", []):
        items.append(("parse gap", os.path.basename(g["file"])))
    for m in x.get("programs_missing", []):
        items.append(("program referenced but missing", m["name"]))
    for p in x.get("programs_unreferenced", []):
        items.append(("program with no inbound reference", p))
    for ref in s.get("unresolved_references", {}):
        items.append(("unresolved reference", ref.split(":", 1)[-1]))
    for d in x.get("unresolved_dynamic_targets", []):
        items.append(("unresolved dynamic target", d["data_name"]))
    for p in x.get("procs_missing", []):
        items.append(("missing PROC", p))
    for r in inv.get("referenced_members_missing", []):
        items.append(("missing control member", r["member"]))
    for j in x.get("scheduler", {}).get("scheduled_without_jcl", []):
        items.append(("scheduled job without JCL", j))
    for t in x.get("db2", {}).get("used_not_defined", []):
        items.append(("Db2 table without DDL/DCLGEN", t))
    seen, out = set(), []
    for it in items:
        if it not in seen:
            seen.add(it)
            out.append(it)
    return out


def check_inventory(inv, files, problems, check_lines):
    if inv.get("schema") != SCHEMA:
        problems.append("inventory.json schema is %r, expected %r (re-run tools/inventory.py)" % (inv.get("schema"), SCHEMA))
        return
    for key in ("members", "programs", "jobs", "cics", "bms", "vsam", "db2", "ims", "mq", "scheduler", "xref",
                "technology_profile"):
        if key not in inv:
            problems.append("inventory.json has no %r section" % key)
    bad = 0
    for f in walk_facts(inv):
        line = f.get("line")
        if not isinstance(line, int) or line < 1 or not f.get("file"):
            bad += 1
            if bad <= 10:
                problems.append("fact without a usable file:line: %s" % json.dumps(f, sort_keys=True)[:160])
            continue
        if check_lines:
            n = files.length(f["file"])
            if n is None or line > n:
                bad += 1
                if bad <= 10:
                    problems.append("fact cites %s:%d which does not exist" % (f["file"], line))
    if bad > 10:
        problems.append("... %d facts with bad citations in total" % bad)


def sections(text):
    heads = [(m.start(), m.group(2).strip()) for m in re.finditer(r"^(#{2,3})\s+(.+)$", text, re.M)]
    return heads


def section_text(text, title):
    """Body of the first `## title...` section, up to the next `## ` heading."""
    m = re.search(r"^##\s+%s.*$" % re.escape(title), text, re.M | re.I)
    if not m:
        return ""
    end = re.search(r"^##\s", text[m.end():], re.M)
    return text[m.end(): m.end() + end.start() if end else len(text)]


def mentions(text_upper, name):
    return re.search(r"(?<![A-Z0-9_#@$-])%s(?![A-Z0-9_#@$-])" % re.escape(name.upper()), text_upper) is not None


def check_findings(text, inv, files, problems):
    heads = [h.lower() for _, h in sections(text)]
    for req in REQUIRED_SECTIONS:
        if not any(h.startswith(req.lower()) for h in heads):
            problems.append("FINDINGS.md is missing the section '## %s'" % req)
    for m in PLACEHOLDER.finditer(text):
        line = text.count("\n", 0, m.start()) + 1
        problems.append("FINDINGS.md:%d still has a template placeholder: %r" % (line, m.group(0).strip()))

    upper = text.upper()
    for cat, name in must_explain(inv):
        if not mentions(upper, name):
            problems.append("FINDINGS.md does not mention %s %s" % (cat, name))
    tech = section_text(text, TECH_SECTION).upper()
    for g in inv.get("technology_profile", {}).get("gaps", []):
        if not mentions(tech, g["name"]):
            problems.append("FINDINGS.md section '%s' does not name technology gap %s (kit support: %s)"
                            % (TECH_SECTION, g["name"], g["support"]))

    in_code = False
    for n, line in enumerate(text.splitlines(), 1):
        if line.strip().startswith("```"):
            in_code = not in_code
        if in_code or not line.lstrip().startswith("|"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if all(re.fullmatch(r":?-{3,}:?", c) for c in cells if c):
            continue
        if n < len(text.splitlines()) and re.match(r"^\s*\|\s*:?-{3,}", text.splitlines()[n]):
            continue  # header row
        cites = CITATION.findall(line)
        if not cites:
            problems.append("FINDINGS.md:%d table row has no file:line citation: %s" % (n, line.strip()[:100]))
            continue
        for path, start, end in cites:
            length = files.length(path)
            if length is None:
                problems.append("FINDINGS.md:%d cites %s, which is not a file in the export" % (n, path))
            elif int(start) < 1 or int(end or start) > length:
                problems.append("FINDINGS.md:%d cites %s:%s but the file has %d lines" % (n, path, end or start, length))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--inventory", required=True)
    ap.add_argument("--findings", required=True)
    ap.add_argument("--legacy", help="legacy source root; enables line-range checks for every citation")
    a = ap.parse_args()

    problems = []
    try:
        with open(a.inventory) as fh:
            inv = json.load(fh)
    except (OSError, ValueError) as e:
        print("FAIL: cannot read %s: %s" % (a.inventory, e))
        return 1
    try:
        with open(a.findings, encoding="utf-8") as fh:
            text = fh.read()
    except OSError as e:
        print("FAIL: cannot read %s: %s" % (a.findings, e))
        return 1

    inv_dir = os.path.dirname(os.path.abspath(a.inventory))
    files = Files(a.legacy, [inv_dir, os.path.dirname(os.path.abspath(a.findings))])
    check_inventory(inv, files, problems, check_lines=bool(a.legacy))
    check_findings(text, inv, files, problems)

    if problems:
        print("FAIL: phase 1 inventory gate (%d problems)" % len(problems))
        for p in problems:
            print("  - " + p)
        return 1
    n = sum(1 for _ in walk_facts(inv))
    print("OK: phase 1 inventory gate (%d cited facts, %d items explained, %d technology gaps named, %d sections)"
          % (n, len(must_explain(inv)), len(inv["technology_profile"]["gaps"]), len(REQUIRED_SECTIONS)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
