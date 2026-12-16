#!/usr/bin/env python3
"""Phase 4 - Data mapping: COBOL copybook -> PostgreSQL DDL + Java record + mapping.

Parses a record-layout copybook (levels 01-49, PIC, USAGE, OCCURS, REDEFINES,
88-levels, FILLER) and emits a *first-draft* mapping the data-mapping skill then
refines with a human:

  * <name>.sql             CREATE TABLE draft (snake_case columns, exact NUMERIC
                           precision/scale from the PIC, CHAR/VARCHAR for X)
  * <Name>Record.java      Java record with BigDecimal for every decimal field
  * <name>.mapping.json    field-by-field mapping with byte offsets/lengths, the
                           conversion rule, and open questions (REDEFINES,
                           OCCURS, 88-levels -> CHECK constraints / enums)

Rules encoded (the opinionated defaults, see .cursor/rules/postgres-target.mdc):
  PIC 9(n)V9(m) [COMP-3]   -> NUMERIC(n+m, m)   / BigDecimal   (never float/double)
  PIC S9(n) COMP/COMP-5    -> SMALLINT/INTEGER/BIGINT by digits / short/int/long
  PIC X(n)                 -> CHAR(n) if n <= 8 else VARCHAR(n) / String
  9(6)/9(8) date-like names-> kept as source type + flagged (no invented century)
  OCCURS n                 -> child table <table>_<group> (flagged for review)
  REDEFINES                -> flagged; never silently dropped
  88-level values          -> CHECK constraint candidate

Usage:
  python3 tools/copybook_to_ddl.py legacy/copybooks/ACCTREC.CPY --out modernization/data
"""
import argparse
import json
import os
import re
import sys

LINE = re.compile(r"^\s*(\d{2})\s+([A-Z0-9-]+|FILLER)(.*)$", re.I)
PIC = re.compile(r"\bPIC(?:TURE)?\s+(?:IS\s+)?(\S+)", re.I)
USAGE = re.compile(r"\b(COMP-3|COMPUTATIONAL-3|COMP-5|COMP-4|COMP|BINARY|PACKED-DECIMAL|COMP-1|COMP-2)\b", re.I)
OCCURS = re.compile(r"\bOCCURS\s+(\d+)(?:\s+TO\s+(\d+))?", re.I)
REDEF = re.compile(r"\bREDEFINES\s+([A-Z0-9-]+)", re.I)
VALUE = re.compile(r"\bVALUES?\s+(?:ARE\s+|IS\s+)?(.+?)\.?\s*$", re.I)
DATE_HINT = re.compile(r"(DATE|DT|YYMMDD|CCYYMMDD|YMD|TS|TIME)", re.I)


def logical_lines(path):
    buf, start = "", 0
    for n, raw in enumerate(open(path, encoding="latin-1"), 1):
        raw = raw.rstrip("\n")
        if len(raw) >= 7 and raw[6] in "*/":
            continue
        code = raw[7:72] if re.match(r"^[\d ]{6}[ -]", raw) and len(raw) > 7 else raw
        if not code.strip():
            continue
        if not buf:
            start = n
        buf += " " + code.strip()
        if buf.rstrip().endswith("."):
            yield start, buf.strip()
            buf = ""
    if buf.strip():
        yield start, buf.strip()


def expand_pic(pic):
    pic = pic.upper().rstrip(".")
    out = ""
    for m in re.finditer(r"([A-Z9$,./+*-])(?:\((\d+)\))?", pic):
        out += m.group(1) * int(m.group(2) or 1)
    return out


def describe(pic, usage):
    e = expand_pic(pic)
    signed = e.startswith("S")
    e = e.lstrip("S")
    if set(e) <= {"X", "A"}:
        return {"cobol_class": "alphanumeric", "length": len(e), "bytes": len(e)}
    if "V" in e or set(e) <= {"9", "P"}:
        intp, _, frac = e.partition("V")
        digits, scale = intp.count("9"), frac.count("9")
        u = (usage or "DISPLAY").upper()
        if u in ("COMP-3", "COMPUTATIONAL-3", "PACKED-DECIMAL"):
            nbytes = (digits + scale) // 2 + 1
        elif u in ("COMP", "COMP-4", "COMP-5", "BINARY"):
            t = digits + scale
            nbytes = 2 if t <= 4 else 4 if t <= 9 else 8
        else:
            nbytes = digits + scale
        return {"cobol_class": "numeric", "digits": digits, "scale": scale, "signed": signed,
                "usage": u, "bytes": nbytes}
    return {"cobol_class": "edited", "picture": pic, "length": len(e), "bytes": len(e)}


def snake(name):
    return name.lower().replace("-", "_")


def camel(name, upper=False):
    parts = name.lower().split("-")
    s = parts[0] + "".join(p.capitalize() for p in parts[1:])
    return s[0].upper() + s[1:] if upper else s


def map_field(f, prefix_strip):
    d = f["desc"]
    col = snake(f["name"])
    if prefix_strip and col.startswith(prefix_strip):
        col = col[len(prefix_strip):] or col
    notes = []
    if d["cobol_class"] == "alphanumeric":
        sql = f"CHAR({d['length']})" if d["length"] <= 8 else f"VARCHAR({d['length']})"
        java = "String"
        conv = "trim trailing spaces on read; right-pad on legacy write"
    elif d["cobol_class"] == "numeric":
        if d["scale"] == 0 and d["usage"] in ("COMP", "COMP-4", "COMP-5", "BINARY"):
            sql = "SMALLINT" if d["digits"] <= 4 else "INTEGER" if d["digits"] <= 9 else "BIGINT"
            java = "short" if d["digits"] <= 4 else "int" if d["digits"] <= 9 else "long"
            conv = "binary big-endian on legacy files"
        elif d["scale"] == 0 and d["digits"] <= 18:
            sql = f"NUMERIC({d['digits']},0)" if d["digits"] > 18 else ("INTEGER" if d["digits"] <= 9 else "BIGINT")
            java = "int" if d["digits"] <= 9 else "long"
            conv = "zoned decimal on legacy files" if d["usage"] == "DISPLAY" else "packed decimal on legacy files"
        else:
            sql = f"NUMERIC({d['digits'] + d['scale']},{d['scale']})"
            java = "java.math.BigDecimal"
            conv = (f"implied decimal: scale {d['scale']}; " if d["scale"] else "") + \
                   ("packed decimal (COMP-3) on legacy files" if d["usage"] in ("COMP-3", "COMPUTATIONAL-3", "PACKED-DECIMAL") else "zoned decimal on legacy files") + \
                   "; BigDecimal only, never float/double"
        if not d["signed"] and d["cobol_class"] == "numeric":
            notes.append("unsigned in source: add CHECK (>= 0) or confirm negatives are impossible")
        if DATE_HINT.search(f["name"]) and d["scale"] == 0:
            notes.append("date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century")
    else:
        sql, java, conv = f"VARCHAR({d['length']})", "String", "edited picture: presentation format, usually not stored"
        notes.append("edited PIC in a record layout: confirm it is really persisted")
    if f.get("redefines"):
        notes.append(f"REDEFINES {f['redefines']}: alternate view of the same bytes; choose one representation or a discriminator column")
    if f.get("occurs_in"):
        notes.append(f"inside OCCURS group {f['occurs_in']}: normally a child table, not repeated columns")
    if f.get("conditions"):
        notes.append("88-levels present: candidate CHECK constraint / Java enum")
    return {"column": col, "sql_type": sql, "java_field": camel(f["name"]), "java_type": java,
            "conversion": conv, "notes": notes}


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("copybook")
    ap.add_argument("--out", required=True)
    ap.add_argument("--table", help="table name (default: copybook name)")
    ap.add_argument("--package", default="com.example.modernization.records")
    a = ap.parse_args()

    fields, groups, offset = [], [], 0
    occurs_stack = []  # (level, name, count)
    last_by_level = {}
    for n, stmt in logical_lines(a.copybook):
        m = LINE.match(stmt)
        if not m:
            continue
        level, name, rest = int(m.group(1)), m.group(2).upper(), m.group(3)
        while occurs_stack and level <= occurs_stack[-1][0]:
            occurs_stack.pop()
        if level == 88:
            v = VALUE.search(rest)
            if fields:
                fields[-1].setdefault("conditions", []).append({"name": name, "values": v.group(1) if v else "", "line": n})
            continue
        if level == 66:
            continue
        pm, um, om, rm = PIC.search(rest), USAGE.search(rest), OCCURS.search(rest), REDEF.search(rest)
        if om:
            occurs_stack.append((level, name, int(om.group(2) or om.group(1)), bool(om.group(2))))
        if not pm:
            groups.append({"level": level, "name": name, "line": n, "redefines": rm.group(1).upper() if rm else None,
                           "occurs": int(om.group(1)) if om else None})
            last_by_level[level] = name
            continue
        desc = describe(pm.group(1), um.group(1) if um else None)
        f = {"level": level, "name": name, "line": n, "pic": pm.group(1).rstrip("."), "desc": desc,
             "offset": offset, "redefines": rm.group(1).upper() if rm else None,
             "occurs_in": occurs_stack[-1][1] if occurs_stack else None}
        if not rm:
            mult = 1
            for o in occurs_stack:
                mult *= o[2]
            offset += desc["bytes"] * (mult if not occurs_stack or occurs_stack[-1][1] == name else 1)
        fields.append(f)

    base = os.path.splitext(os.path.basename(a.copybook))[0]
    table = a.table or snake(base)
    data = [f for f in fields if f["name"] != "FILLER"]
    prefix = ""  # keep full COBOL names as column names; renaming is a reviewed decision
    mapped = []
    for f in data:
        mf = map_field(f, prefix)
        mapped.append({"cobol_name": f["name"], "level": f["level"], "picture": f["pic"], "source_line": f["line"],
                       "byte_offset": f["offset"], "byte_length": f["desc"]["bytes"], **mf,
                       "conditions": f.get("conditions", [])})
    os.makedirs(a.out, exist_ok=True)
    ddl = [f"-- DRAFT generated from {os.path.basename(a.copybook)} by tools/copybook_to_ddl.py",
           "-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.",
           f"CREATE TABLE {table} ("]
    cols = []
    for m in mapped:
        if m["conditions"]:
            vals = ", ".join(c["values"] for c in m["conditions"])
            cols.append(f"    {m['column']} {m['sql_type']} NOT NULL  -- 88-levels: {vals}")
        else:
            cols.append(f"    {m['column']} {m['sql_type']} NOT NULL")
    ddl.append(",\n".join(cols))
    ddl.append(");")
    flagged = [m for m in mapped if m["notes"]]
    if flagged:
        ddl.append("\n-- REVIEW REQUIRED:")
        ddl += [f"--   {m['column']}: {'; '.join(m['notes'])}" for m in flagged]
    open(os.path.join(a.out, f"{table}.sql"), "w").write("\n".join(ddl) + "\n")
    cls = camel(base, upper=True) + "Record"
    jl = [f"package {a.package};", "", f"/** DRAFT record generated from copybook {os.path.basename(a.copybook)} (source of truth). */",
          f"public record {cls}("]
    for i, m in enumerate(mapped):
        comma = "," if i < len(mapped) - 1 else ""
        jl.append(f"    {m['java_type']} {m['java_field']}{comma}  // {m['cobol_name']} PIC {m['picture']} @{m['byte_offset']}+{m['byte_length']}")
    jl.append(") {}")
    open(os.path.join(a.out, f"{cls}.java"), "w").write("\n".join(jl) + "\n")
    json.dump({"schema": "copybook-mapping/v1", "copybook": a.copybook, "table": table,
               "record_length_bytes": offset, "groups": groups, "fields": mapped,
               "status": "DRAFT - requires data-owner review"}, open(os.path.join(a.out, f"{table}.mapping.json"), "w"), indent=2)
    print(json.dumps({"copybook": base, "fields": len(mapped), "record_length_bytes": offset,
                      "flagged_for_review": len(flagged)}))
    return 0


if __name__ == "__main__":
    sys.exit(main())
