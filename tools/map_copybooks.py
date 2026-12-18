#!/usr/bin/env python3
"""Phase 4 helper - draft a PostgreSQL table for every in-scope record layout and Db2 table.

Selects copybooks referenced by in-scope programs (from inventory.json),
skips IBM system members (DFH*, CMQ*, SQLCA...) and screen maps, and writes
one draft DDL / Java record / mapping per copybook (tools/copybook_to_ddl.py).

Db2 tables used by the programs are drafted from their declared columns (inventory.json db2.tables:
the CREATE TABLE in DDL when there is one, else the DCLGEN's EXEC SQL DECLARE TABLE), not from the
host structure, so a DCLGEN member (a .dcl file, or a DCLGEN copybook) yields the table it
declares. Column types are mapped Db2 -> PostgreSQL; types without an exact equivalent (floating
point, GRAPHIC, LOBs, ROWID, unknown) and a missing primary key are flagged REVIEW REQUIRED.

Writes an index of everything drafted to <out>/index.json.

Usage: python3 tools/map_copybooks.py --inventory modernization/inventory/inventory.json --legacy legacy --out modernization/data
"""
import argparse
import json
import os
import re
import subprocess
import sys

SYSTEM = ("DFH", "CMQ", "SQLCA", "SQLDA")
TYPE = re.compile(r"^\s*([A-Z ]+?)\s*(?:\(\s*(\d+)\s*(?:,\s*(\d+)\s*)?\))?\s*(?:FOR\s+\w+\s+DATA)?\s*$", re.I)


def db2_type(t):
    """(postgres type, java type, note or None) for a Db2 column type."""
    m = TYPE.match(t or "")
    if not m:
        return "TEXT", "String", "unrecognised Db2 type %s: choose the PostgreSQL type" % t
    base, p, s = re.sub(r"\s+", " ", m.group(1).upper()), m.group(2), m.group(3)
    if base in ("CHAR", "CHARACTER"):
        return "CHAR(%s)" % (p or 1), "String", None
    if base in ("VARCHAR", "CHARACTER VARYING", "CHAR VARYING", "LONG VARCHAR"):
        return ("VARCHAR(%s)" % p if p else "TEXT"), "String", None
    if base in ("DECIMAL", "DEC", "NUMERIC", "NUM"):
        return "NUMERIC(%s,%s)" % (p or 5, s or 0), "java.math.BigDecimal", None
    if base == "SMALLINT":
        return "SMALLINT", "short", None
    if base in ("INTEGER", "INT"):
        return "INTEGER", "int", None
    if base == "BIGINT":
        return "BIGINT", "long", None
    if base == "DATE":
        return "DATE", "java.time.LocalDate", None
    if base == "TIME":
        return "TIME(0)", "java.time.LocalTime", None
    if base == "TIMESTAMP":
        return "TIMESTAMP(%s)" % (p or 6), "java.time.LocalDateTime", None
    if base in ("REAL", "FLOAT", "DOUBLE", "DOUBLE PRECISION", "DECFLOAT"):
        return "NUMERIC", "java.math.BigDecimal", ("Db2 %s is floating point: keep NUMERIC (exact) unless the data owner decides the "
                                                   "values must round like the source; record the decision" % base)
    if base in ("GRAPHIC", "VARGRAPHIC", "DBCLOB"):
        return ("VARCHAR(%s)" % p if p else "TEXT"), "String", "%s holds DBCS data: confirm the code page conversion" % base
    if base in ("BLOB", "BINARY", "VARBINARY"):
        return "BYTEA", "byte[]", "%s: confirm the binary content and its conversion" % base
    if base == "CLOB":
        return "TEXT", "String", "CLOB: confirm size and code page"
    if base == "ROWID":
        return "TEXT", "String", "ROWID has no PostgreSQL equivalent: decide whether the application relies on it"
    return "TEXT", "String", "unrecognised Db2 type %s: choose the PostgreSQL type" % t


def snake(name):
    return re.sub(r"[^a-z0-9_]", "_", name.lower())


def camel(name, upper=False):
    parts = [p for p in re.split(r"[-_]", name.lower()) if p]
    s = parts[0] + "".join(p.capitalize() for p in parts[1:])
    return s[0].upper() + s[1:] if upper else s


def draft_table(t, out, also):
    table = snake(t["name"])
    fields = []
    for c in t.get("columns", []):
        sql, java, note = db2_type(c.get("type"))
        fields.append({"db2_name": c["name"], "db2_type": c.get("type"), "source_line": c.get("line"), "column": snake(c["name"]),
                       "sql_type": sql, "nullable": bool(c.get("nullable")), "java_field": camel(c["name"]), "java_type": java,
                       "notes": [note] if note else []})
    pk = [snake(k) for k in t.get("primary_key") or []]
    ddl = ["-- DRAFT generated from the Db2 %s of %s (%s:%s) by tools/map_copybooks.py" % (
               "DDL" if t.get("source") == "ddl" else "DCLGEN", t.get("qualified") or t["name"], t.get("file"), t.get("line")),
           "-- Review with the data-mapping skill before use.", "CREATE TABLE %s (" % table]
    cols = ["    %s %s%s" % (f["column"], f["sql_type"], "" if f["nullable"] else " NOT NULL") for f in fields]
    if pk:
        cols.append("    PRIMARY KEY (%s)" % ", ".join(pk))
    ddl += [",\n".join(cols), ");"]
    review = ["--   %s: %s" % (f["column"], "; ".join(f["notes"])) for f in fields if f["notes"]]
    if not pk:
        review.insert(0, "--   (table): no primary key declared in %s; take it from the Db2 catalog or the DDL" % t.get("file"))
    shape = lambda d: [(c["name"].upper(), re.sub(r"\s+", "", (c.get("type") or "").upper())) for c in d.get("columns", [])]
    for a in also:
        if shape(a) != shape(t):
            review.append("--   (table): %s:%s declares different columns or types; check which matches the Db2 catalog" % (a.get("file"), a.get("line")))
    if review:
        ddl += ["", "-- REVIEW REQUIRED:"] + review
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, table + ".sql"), "w", encoding="utf-8") as f:
        f.write("\n".join(ddl) + "\n")
    cls = camel(t["name"], upper=True) + "Row"
    jl = ["package com.example.modernization.records;", "",
          "/** DRAFT row of Db2 table %s, generated from %s (source of truth). */" % (t.get("qualified") or t["name"], t.get("file")),
          "public record %s(" % cls]
    for i, fl in enumerate(fields):
        jl.append("    %s %s%s  // %s %s" % (fl["java_type"], fl["java_field"], "," if i < len(fields) - 1 else "", fl["db2_name"], fl["db2_type"]))
    jl.append(") {}")
    with open(os.path.join(out, cls + ".java"), "w", encoding="utf-8") as f:
        f.write("\n".join(jl) + "\n")
    with open(os.path.join(out, table + ".mapping.json"), "w", encoding="utf-8") as f:
        json.dump({"schema": "copybook-mapping/v1", "db2_table": t.get("qualified") or t["name"], "dclgen": t.get("file"),
                   "definition": t.get("source"), "table": table, "primary_key": pk, "fields": fields,
                   "status": "DRAFT - requires data-owner review"}, f, indent=2)
    return {"db2_table": t.get("qualified") or t["name"], "from": t.get("file"), "definition": t.get("source"),
            "columns": len(fields), "flagged_for_review": sum(1 for fl in fields if fl["notes"]) + (0 if pk else 1)}


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--inventory", required=True)
    ap.add_argument("--legacy", required=True)
    ap.add_argument("--out", required=True)
    a = ap.parse_args()
    inv = json.load(open(a.inventory))
    used = {c["name"] for p in inv["programs"] for c in p["facts"].get("copybooks", [])}
    used_tables = {t["name"].split(".")[-1].upper() for p in inv["programs"] for t in p["facts"].get("sql_tables", [])}
    tables = [t for t in (inv.get("db2") or {}).get("tables", []) if t.get("columns")]
    dclgen_files = {t["file"] for t in tables if t.get("source") == "dclgen"}
    root = os.path.dirname(os.path.abspath(a.legacy.rstrip("/")))
    files = {}
    for m in inv["members"]:
        if m["kind"] != "copybook" or m["file"] in dclgen_files:
            continue
        name = os.path.splitext(os.path.basename(m["file"]))[0].upper()
        if name in used and not name.startswith(SYSTEM) and "bms" not in m["file"].lower():
            files[name] = os.path.join(root, m["file"])
    here = os.path.dirname(os.path.abspath(__file__))
    index = []
    for name, path in sorted(files.items()):
        r = subprocess.run([sys.executable, os.path.join(here, "copybook_to_ddl.py"), path, "--out", a.out],
                           capture_output=True, text=True)
        if r.returncode == 0 and r.stdout.strip():
            index.append(json.loads(r.stdout.strip().splitlines()[-1]))
        else:
            index.append({"copybook": name, "error": (r.stderr or "no output").strip()[:300]})
    by_name = {}
    for t in tables:
        by_name.setdefault(t["name"].upper(), []).append(t)
    db2 = []
    for name in sorted(by_name):
        member = {os.path.splitext(os.path.basename(t["file"]))[0].upper() for t in by_name[name]}
        if name not in used_tables and not (member & used):
            continue
        defs = sorted(by_name[name], key=lambda t: (t.get("source") != "ddl", t.get("file", "")))
        db2.append(draft_table(defs[0], a.out, defs[1:]))
    os.makedirs(a.out, exist_ok=True)
    json.dump({"copybooks": index, "db2_tables": db2}, open(os.path.join(a.out, "index.json"), "w"), indent=2)
    print(f"mapped {sum(1 for i in index if 'error' not in i)} copybooks, {len(db2)} Db2 tables, "
          f"{sum(1 for i in index if 'error' in i)} errors -> {a.out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
