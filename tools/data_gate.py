#!/usr/bin/env python3
"""Phase 4 gate: the data mapping is decided, not just drafted, and the Flyway migrations are usable.

Usage:
  python3 tools/data_gate.py --mapping modernization/data/DATA_MAPPING.md \
      --migrations migrated/src/main/resources/db/migration --drafts modernization/data \
      [--scope=<id> --scope-dir=<artifacts>/scopes/<id>] [--config modernize.config.json]

Fails (exit 1) when any of these is true:
  * DATA_MAPPING.md is missing a section of templates/data-mapping.md, still contains template
    placeholders, or its "Stores in scope" table has no row;
  * with a scope: a data store the scope owns (closure.json) is not named in "Stores in scope";
  * a draft field that tools/copybook_to_ddl.py flagged for review (REDEFINES, OCCURS, 88-levels,
    unsigned, date-like) has no row in "Field decisions requiring review" with a decision and a
    reason. Rows are "table.column" or "table.*", where table is the draft table or a PostgreSQL
    table mapped from the same layout. Drafts in scope are the scope's owned copybooks, or without a
    scope the layouts named in "Stores in scope";
  * there is no V<version>__<description>.sql migration, two migrations share a version, or (with a
    scope that owns data stores) no migration is named V<n>__<scope>_<name>.sql;
  * a migration still contains "REVIEW REQUIRED", uses MONEY, uses a floating-point type for a column
    without a "Field decisions" row whose Decision names that type, or has unbalanced parentheses or
    no terminating semicolon (comments ignored);
  * commands.migrate is set in the config and exits non-zero. It applies the migrations to a
    throwaway database (for example Flyway against a disposable PostgreSQL); without it the gate
    says so and checks the files only.

Deterministic, offline (except what commands.migrate does), Python 3 standard library only.
"""
import argparse
import glob
import json
import os
import re
import subprocess
import sys

SECTIONS = ["Stores in scope", "Field decisions requiring review", "Conversion", "Unload / load / reconcile", "Flyway migrations"]
PLACEHOLDER = re.compile(r"<(?:system name|e\.g\.[^>]*)>|\bTODO\b|\bTBD\b|\bFIXME\b")
MIGRATION = re.compile(r"^V(\d+(?:[._]\d+)*)__(\w+)\.sql$")
FLOAT = re.compile(r"\b(REAL|DOUBLE\s+PRECISION|FLOAT[48]?|MONEY)\b", re.I)


def sections(md):
    out, cur = {}, None
    for line in md.splitlines():
        m = re.match(r"^##\s+(.+?)\s*$", line)
        if m:
            cur = m.group(1)
            out[cur] = []
        elif cur:
            out[cur].append(line)
    return out


def rows(lines):
    """Data rows of the first Markdown table in lines, as lists of stripped cells; empty rows dropped."""
    table = [l.strip() for l in lines if l.strip().startswith("|")]
    out = []
    for l in table[2:]:
        cells = [c.strip() for c in l.strip("|").split("|")]
        if any(cells):
            out.append(cells)
    return out


def strip_sql_comments(sql):
    sql = re.sub(r"/\*.*?\*/", " ", sql, flags=re.S)
    return re.sub(r"--[^\n]*", " ", sql)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--mapping", required=True)
    ap.add_argument("--migrations", required=True)
    ap.add_argument("--drafts", help="directory with the tools/copybook_to_ddl.py drafts (*.mapping.json)")
    ap.add_argument("--scope", default="")
    ap.add_argument("--scope-dir", default="")
    ap.add_argument("--config", help="modernize.config.json; runs commands.migrate when it is set")
    a = ap.parse_args(argv)
    errors, notes = [], []

    if not os.path.isfile(a.mapping):
        print("ERROR  missing %s (write it from templates/data-mapping.md)" % a.mapping)
        return 1
    md = open(a.mapping, encoding="utf-8").read()
    sec = sections(md)
    for s in SECTIONS:
        if s not in sec:
            errors.append("%s: missing section \"## %s\"" % (a.mapping, s))
    for n, line in enumerate(md.splitlines(), 1):
        if PLACEHOLDER.search(line):
            errors.append("%s:%d: template placeholder left: %s" % (a.mapping, n, line.strip()[:120]))
    stores = rows(sec.get("Stores in scope", []))
    if not stores:
        errors.append("%s: \"Stores in scope\" has no rows" % a.mapping)
    stores_text = "\n".join(" | ".join(r) for r in stores).upper()

    closure = {}
    if a.scope_dir:
        p = os.path.join(a.scope_dir, "closure.json")
        if os.path.isfile(p):
            closure = json.load(open(p, encoding="utf-8"))
        else:
            errors.append("%s not found: close the scope first (scope.py close)" % p)
    owned_stores = [d["store"] for d in closure.get("data_stores", []) if d.get("owner") == a.scope]
    for st in owned_stores:
        if st.split(":", 1)[-1].upper() not in stores_text:
            errors.append("data store %s is owned by scope %s but not in \"Stores in scope\"" % (st, a.scope))

    # flagged draft fields need a recorded decision
    decisions = {}
    for r in rows(sec.get("Field decisions requiring review", [])):
        key = re.sub(r"^\*\*(.*)\*\*$", r"\1", r[0].strip()).strip("` ").lower()
        decisions[key] = r
    owned_copy = {c["copybook"].upper() for c in (closure.get("copybooks") or {}).get("owned", [])}
    for f in sorted(glob.glob(os.path.join(a.drafts or "", "*.mapping.json"))) if a.drafts else []:
        doc = json.load(open(f, encoding="utf-8"))
        table = doc.get("table", "")
        layout = os.path.splitext(os.path.basename(doc.get("copybook") or doc.get("dclgen") or table))[0].upper()
        mentioned = [r for r in stores if layout in " ".join(r).upper() or table.upper() in " ".join(r).upper()]
        if not (layout in owned_copy if closure else mentioned):
            continue
        names = {table.lower()} | {r[3].strip("` ").lower() for r in mentioned if len(r) > 3 and r[3].strip()}
        for fld in doc.get("fields", []):
            if not fld.get("notes"):
                continue
            col = fld["column"].lower()
            row = next((decisions[k] for k in ["%s.%s" % (t, col) for t in names] + ["%s.*" % t for t in names] if k in decisions), None)
            if row is None:
                errors.append("%s.%s (%s, %s): flagged for review (%s) but no row in \"Field decisions requiring review\"" % (
                    table, col, layout, os.path.basename(f), "; ".join(fld["notes"])[:160]))
            elif len(row) < 4 or not row[2] or not row[3]:
                errors.append("%s: the field decision for %s.%s needs a Decision and a Reason" % (a.mapping, table, col))

    # migrations
    files = sorted(os.path.basename(p) for p in glob.glob(os.path.join(a.migrations, "*.sql")))
    versions, valid = {}, []
    for f in files:
        m = MIGRATION.match(f)
        if not m:
            errors.append("%s: not a Flyway versioned migration name (V<version>__<description>.sql)" % f)
            continue
        valid.append(f)
        v = tuple(int(x) for x in re.split(r"[._]", m.group(1)))
        if v in versions:
            errors.append("%s and %s share version %s" % (versions[v], f, m.group(1)))
        versions[v] = f
    if not versions:
        errors.append("no Flyway migrations (V<n>__<name>.sql) in %s" % a.migrations)
    mine = [f for f in valid if a.scope and MIGRATION.match(f).group(2).lower().startswith(a.scope.lower() + "_")]
    if a.scope and owned_stores and not mine:
        errors.append("no migration for scope %s: name them V<n>__%s_<name>.sql" % (a.scope, a.scope))
    for f in mine if a.scope else valid:
        sql = open(os.path.join(a.migrations, f), encoding="utf-8", errors="replace").read()
        if "REVIEW REQUIRED" in sql:
            errors.append("%s: still contains REVIEW REQUIRED notes; resolve each and record it in DATA_MAPPING.md" % f)
        body = strip_sql_comments(sql)
        for n, m, col in ((n, m, (re.search(r"\"?(\w+)\"?\s+(?:TYPE\s+)?$", line[:m.start()], re.I) or [None, ""])[1].lower())
                          for n, line in enumerate(body.splitlines(), 1) for m in FLOAT.finditer(line)):
            kind = m.group(1).split()[0].upper()
            if kind != "MONEY" and any(k.endswith("." + col) and kind in (r[2] or "").upper() for k, r in decisions.items()):
                continue
            errors.append("%s:%d: %s column type; decimals and money use NUMERIC(p,s) (a genuine floating-point column needs a "
                          "\"Field decisions\" row whose Decision names the type)" % (f, n, m.group(1).upper()))
        if body.count("(") != body.count(")"):
            errors.append("%s: unbalanced parentheses" % f)
        if body.strip() and not body.strip().endswith(";"):
            errors.append("%s: the last statement has no terminating semicolon" % f)

    migrate = None
    if a.config and os.path.isfile(a.config):
        migrate = (json.load(open(a.config, encoding="utf-8")).get("commands") or {}).get("migrate")
    if migrate and not errors:
        r = subprocess.run(["bash", "-c", migrate], capture_output=True, text=True)
        if r.returncode != 0:
            errors.append("commands.migrate failed (exit %d): %s\n%s" % (r.returncode, migrate, (r.stdout + r.stderr)[-2000:]))
    elif not migrate:
        notes.append("commands.migrate is not set: the migrations were checked as files, not applied to a database")

    print(json.dumps({"stores": len(stores), "migrations": len(valid), "scope_migrations": len(mine),
                      "migrate_command": bool(migrate), "errors": len(errors)}, indent=2))
    for e in errors:
        print("ERROR  " + e)
    for n in notes:
        print("NOTE   " + n)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
