#!/usr/bin/env python3
"""Phase 1 - Inventory / discovery.

Deterministic, stdlib-only scan of a mainframe source tree. Classifies every
member (COBOL, copybook, PL/I, Assembler, JCL, BMS map, IMS DBD/PSB, CICS CSD,
Db2 DCLGEN/DDL) and extracts the facts the later phases need: program ids,
lines of code, COPY/%INCLUDE members, static CALLs, CICS LINK/XCTL targets,
CICS maps, embedded SQL tables, IMS DL/I usage, file SELECT/ASSIGN names, and
JCL job steps.

The output is evidence, not interpretation: every fact carries file + line so a
reviewer (or the business-rule-extraction phase) can trace it back to source.

Usage:
  python3 tools/inventory.py --src legacy/ --out modernization/inventory/inventory.json
"""
import argparse
import json
import os
import re
import sys
from collections import Counter, defaultdict

EXT_KIND = {
    ".cbl": "cobol", ".cob": "cobol", ".cobol": "cobol", ".ccp": "cobol",
    ".cpy": "copybook", ".copy": "copybook",
    ".pli": "pli", ".pl1": "pli", ".pl": None,  # .pl is ambiguous (Perl); content-sniffed
    ".inc": "pli_include",
    ".asm": "assembler", ".mac": "assembler_macro", ".mlc": "assembler", ".hlasm": "assembler",
    ".jcl": "jcl", ".prc": "jcl_proc", ".proc": "jcl_proc",
    ".bms": "bms",
    ".dbd": "ims_dbd", ".psb": "ims_psb",
    ".csd": "cics_csd",
    ".dcl": "db2_dclgen", ".ddl": "db2_ddl", ".sql": "db2_ddl",
    ".ctl": "control", ".dat": "data", ".ps": "data", ".txt": None,
}
DIR_HINT = {  # directory names commonly used in mainframe exports
    "cbl": "cobol", "cobol": "cobol", "src": None, "cpy": "copybook", "copybooks": "copybook",
    "copylib": "copybook", "cpy-bms": "copybook", "jcl": "jcl", "proc": "jcl_proc",
    "bms": "bms", "asm": "assembler", "pli": "pli", "csd": "cics_csd", "dcl": "db2_dclgen",
    "ddl": "db2_ddl", "dbd": "ims_dbd", "psb": "ims_psb", "ctl": "control", "data": "data",
}
SKIP_DIRS = {".git", "node_modules", "target", "build", "migrated", "modernization", ".cursor"}

RE = {
    "program_id": re.compile(r"\bPROGRAM-ID\.\s*['\"]?([A-Z0-9#@$-]+)", re.I),
    "copy": re.compile(r"\bCOPY\s+['\"]?([A-Z0-9#@$-]+)", re.I),
    "sql_include": re.compile(r"EXEC\s+SQL\s+INCLUDE\s+([A-Z0-9#@$-]+)", re.I),
    "call_static": re.compile(r"\bCALL\s+['\"]([A-Z0-9#@$-]+)['\"]", re.I),
    "call_dynamic": re.compile(r"\bCALL\s+([A-Z][A-Z0-9-]*)\b(?!\s*['\"])", re.I),
    "cics": re.compile(r"EXEC\s+CICS\s+([A-Z]+)", re.I),
    "cics_prog": re.compile(r"\b(LINK|XCTL)\b[^.]*?\bPROGRAM\s*\(\s*['\"]?([A-Z0-9#@$-]+)['\"]?\s*\)", re.I),
    "cics_map": re.compile(r"\bMAPSET\s*\(\s*['\"]?([A-Z0-9#@$-]+)", re.I),
    "cics_file": re.compile(r"\b(?:FILE|DATASET)\s*\(\s*['\"]?([A-Z0-9#@$-]+)", re.I),
    "sql_table": re.compile(r"\b(?:FROM|JOIN|INTO|UPDATE|INSERT\s+INTO|DELETE\s+FROM)\s+([A-Z][A-Z0-9_]*\.)?([A-Z][A-Z0-9_]+)", re.I),
    "dli": re.compile(r"\bCALL\s+['\"](CBLTDLI|AIBTDLI|PLITDLI|AERTDLI)['\"]|EXEC\s+DLI\b", re.I),
    "mq": re.compile(r"\bCALL\s+['\"](MQ[A-Z]+)['\"]", re.I),
    "select": re.compile(r"\bSELECT\s+(?:OPTIONAL\s+)?([A-Z0-9-]+)\s+ASSIGN\s+(?:TO\s+)?['\"]?([A-Z0-9#@$:-]+)", re.I),
    "goto": re.compile(r"\bGO\s+TO\b", re.I),
    "comp3": re.compile(r"\bCOMP(?:UTATIONAL)?-3\b", re.I),
    "redefines": re.compile(r"\bREDEFINES\b", re.I),
    "occurs_depending": re.compile(r"\bOCCURS\b[^.]*\bDEPENDING\b", re.I),
    "alter": re.compile(r"\bALTER\s+[A-Z0-9-]+\s+TO\b", re.I),
    # PL/I
    "pli_proc": re.compile(r"^\s*([A-Z0-9_#@$]+)\s*:\s*PROC(?:EDURE)?\b", re.I),
    "pli_include": re.compile(r"%INCLUDE\s+([A-Z0-9_#@$]+)", re.I),
    "pli_call": re.compile(r"\bCALL\s+([A-Z0-9_#@$]+)", re.I),
    # Assembler
    "asm_csect": re.compile(r"^([A-Z0-9#@$]+)\s+(?:CSECT|RSECT|START)\b", re.I),
    "asm_copy": re.compile(r"^\s*\S*\s+COPY\s+([A-Z0-9#@$]+)", re.I),
    "asm_call": re.compile(r"\b(?:CALL|LINK|XCTL|LOAD)\s+(?:EP=)?\(?([A-Z0-9#@$]+)", re.I),
    # JCL
    "jcl_job": re.compile(r"^//([A-Z0-9#@$]+)\s+JOB\b", re.I),
    "jcl_step": re.compile(r"^//([A-Z0-9#@$]+)?\s+EXEC\s+(?:PGM=([A-Z0-9#@$]+)|(?:PROC=)?([A-Z0-9#@$]+))", re.I),
    "jcl_dsn": re.compile(r"\bDSN=([A-Z0-9#@$.()&+-]+)", re.I),
    "jcl_dd": re.compile(r"^//([A-Z0-9#@$]+)\s+DD\b", re.I),
    "jcl_sysin_pgm": re.compile(r"\bRUN\s+PROGRAM\s*\(\s*([A-Z0-9#@$]+)", re.I),
}
# IBM runtime / middleware members that are never in an application export.
SYSTEM_PREFIXES = ("DFH", "CMQ", "CEE", "CBLTDLI", "AIBTDLI", "PLITDLI", "MQ", "DSN", "IGZ", "ILBO", "SQLCA", "SQLDA")
SQL_NOISE = {"SQLCA", "SQLDA", "DUAL", "SYSIBM", "TABLE", "WHERE", "SELECT", "VALUES", "SET"}


def kind_of(path, text_head):
    base = os.path.basename(path)
    ext = os.path.splitext(base)[1].lower()
    k = EXT_KIND.get(ext, "unknown")
    if k is None or k == "unknown":
        parent = os.path.basename(os.path.dirname(path)).lower()
        k = DIR_HINT.get(parent) or "unknown"
    if k in ("unknown", "data") or ext == "":
        up = text_head.upper()
        if "IDENTIFICATION DIVISION" in up or "PROGRAM-ID" in up:
            k = "cobol"
        elif re.search(r"^//\S+\s+JOB\b", up, re.M):
            k = "jcl"
        elif re.search(r":\s*PROC(EDURE)?\s+OPTIONS\s*\(", up):
            k = "pli"
        elif re.search(r"^\S+\s+(CSECT|DFHMSD)\b", up, re.M):
            k = "bms" if "DFHMSD" in up else "assembler"
    return k


def cobol_code_lines(lines):
    """Yield (lineno, code) for fixed-format COBOL, skipping comments/blank.

    Columns 1-6 sequence, 7 indicator, 8-72 code. Falls back to free format
    when lines do not look fixed-format.
    """
    for i, raw in enumerate(lines, 1):
        line = raw.rstrip("\n")
        if len(line) >= 7 and line[6] in "*/":
            continue
        if line.lstrip().startswith("*>"):
            continue
        code = line[7:72] if len(line) > 7 else ""
        if not code.strip():
            # free-format fallback
            code = line if not re.match(r"^\s*\d{6}", line) else code
        if code.strip():
            yield i, code


def add(facts, key, value, path, line):
    facts[key].append({"name": value.upper(), "file": path, "line": line})


def scan_cobol(path, lines, rel):
    facts = defaultdict(list)
    loc = 0
    flags = Counter()
    program_id = None
    for n, code in cobol_code_lines(lines):
        loc += 1
        if program_id is None:
            m = RE["program_id"].search(code)
            if m:
                program_id = m.group(1).upper().rstrip(".")
        for m in RE["copy"].finditer(code):
            add(facts, "copybooks", m.group(1), rel, n)
        for m in RE["sql_include"].finditer(code):
            if m.group(1).upper() != "SQLCA":
                add(facts, "copybooks", m.group(1), rel, n)
        for m in RE["call_static"].finditer(code):
            add(facts, "calls", m.group(1), rel, n)
        for m in RE["call_dynamic"].finditer(code):
            if m.group(1).upper() not in ("CBLTDLI",):
                add(facts, "dynamic_calls", m.group(1), rel, n)
        for m in RE["cics"].finditer(code):
            add(facts, "cics_commands", m.group(1), rel, n)
        for m in RE["dli"].finditer(code):
            add(facts, "ims_dli", m.group(1) or "EXEC DLI", rel, n)
        for m in RE["mq"].finditer(code):
            add(facts, "mq_calls", m.group(1), rel, n)
        for m in RE["select"].finditer(code):
            add(facts, "files", m.group(2), rel, n)
        for key in ("goto", "comp3", "redefines", "occurs_depending", "alter"):
            if RE[key].search(code):
                flags[key] += 1
    # multi-line constructs: join code for CICS/SQL
    joined = []
    for n, code in cobol_code_lines(lines):
        joined.append((n, code))
    text = " ".join(c for _, c in joined)
    first_line = {}
    for n, c in joined:
        for w in re.findall(r"[A-Z0-9#@$-]{2,}", c.upper()):
            first_line.setdefault(w, n)
    for m in RE["cics_prog"].finditer(text):
        add(facts, "cics_programs", m.group(2), rel, first_line.get(m.group(2).upper(), 0))
    for m in RE["cics_map"].finditer(text):
        add(facts, "cics_maps", m.group(1), rel, first_line.get(m.group(1).upper(), 0))
    for m in RE["cics_file"].finditer(text):
        add(facts, "cics_files", m.group(1), rel, first_line.get(m.group(1).upper(), 0))
    for block in re.findall(r"EXEC\s+SQL(.*?)END-EXEC", text, re.I | re.S):
        if re.match(r"\s*(INCLUDE|DECLARE\s+\S+\s+CURSOR\s+WITH|WHENEVER)", block, re.I) and "SELECT" not in block.upper():
            continue
        for m in RE["sql_table"].finditer(block):
            t = m.group(2).upper()
            if t not in SQL_NOISE and not t.startswith(":"):
                add(facts, "sql_tables", t, rel, first_line.get(t, 0))
    kind_detail = "online" if facts["cics_commands"] else "batch"
    return {
        "program_id": program_id or os.path.splitext(os.path.basename(path))[0].upper(),
        "language": "cobol",
        "runtime": kind_detail,
        "loc": loc,
        "complexity_flags": dict(flags),
        "facts": {k: dedupe(v) for k, v in facts.items()},
    }


def scan_pli(path, lines, rel):
    facts = defaultdict(list)
    loc, pid = 0, None
    for n, raw in enumerate(lines, 1):
        s = raw.strip()
        if not s or s.startswith("/*") and s.endswith("*/"):
            continue
        loc += 1
        m = RE["pli_proc"].search(raw)
        if m and pid is None:
            pid = m.group(1).upper()
        for m in RE["pli_include"].finditer(raw):
            add(facts, "copybooks", m.group(1), rel, n)
        for m in RE["pli_call"].finditer(raw):
            add(facts, "calls", m.group(1), rel, n)
        for m in RE["cics"].finditer(raw):
            add(facts, "cics_commands", m.group(1), rel, n)
        for m in RE["dli"].finditer(raw):
            add(facts, "ims_dli", m.group(1) or "EXEC DLI", rel, n)
    return {"program_id": pid or os.path.splitext(os.path.basename(path))[0].upper(),
            "language": "pli", "runtime": "online" if facts["cics_commands"] else "batch",
            "loc": loc, "complexity_flags": {}, "facts": {k: dedupe(v) for k, v in facts.items()}}


def scan_asm(path, lines, rel):
    facts = defaultdict(list)
    loc, pid = 0, None
    for n, raw in enumerate(lines, 1):
        if not raw.strip() or raw.startswith("*") or raw.startswith(".*"):
            continue
        loc += 1
        m = RE["asm_csect"].search(raw)
        if m and pid is None:
            pid = m.group(1).upper()
        for m in RE["asm_copy"].finditer(raw):
            add(facts, "copybooks", m.group(1), rel, n)
        for m in RE["asm_call"].finditer(raw):
            if not re.fullmatch(r"R\d{1,2}|REGISTER|EP|SF|MF", m.group(1).upper()):
                add(facts, "calls", m.group(1), rel, n)
    return {"program_id": pid or os.path.splitext(os.path.basename(path))[0].upper(),
            "language": "assembler", "runtime": "batch", "loc": loc, "complexity_flags": {},
            "facts": {k: dedupe(v) for k, v in facts.items()}}


def scan_jcl(path, lines, rel):
    job, steps, dsns = None, [], []
    for n, raw in enumerate(lines, 1):
        if raw.startswith("//*"):
            continue
        m = RE["jcl_job"].search(raw)
        if m and not job:
            job = m.group(1).upper()
        m = RE["jcl_step"].search(raw)
        if m:
            steps.append({"step": (m.group(1) or "").upper(), "program": (m.group(2) or "").upper() or None,
                          "proc": (m.group(3) or "").upper() or None, "file": rel, "line": n})
        m = RE["jcl_sysin_pgm"].search(raw)
        if m:
            steps.append({"step": "SYSIN", "program": m.group(1).upper(), "proc": None, "file": rel, "line": n,
                          "via": "IKJEFT01/DSN RUN PROGRAM"})
        for m in RE["jcl_dsn"].finditer(raw):
            dsns.append({"name": m.group(1).upper(), "file": rel, "line": n})
    return {"job": job or os.path.splitext(os.path.basename(path))[0].upper(), "steps": steps,
            "datasets": dedupe(dsns)}


def dedupe(items):
    seen, out = set(), []
    for it in items:
        key = it.get("name"), it.get("line")
        if key in seen:
            continue
        seen.add(key)
        out.append(it)
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--src", required=True, help="root of the legacy source tree")
    ap.add_argument("--out", required=True, help="path for inventory.json")
    ap.add_argument("--report", help="optional Markdown summary path")
    a = ap.parse_args()

    members, programs, jobs = [], [], []
    for root, dirs, files in os.walk(a.src):
        dirs[:] = sorted(d for d in dirs if d not in SKIP_DIRS)
        for f in sorted(files):
            p = os.path.join(root, f)
            rel = os.path.relpath(p, os.path.dirname(os.path.abspath(a.src.rstrip("/"))))
            try:
                with open(p, "r", encoding="latin-1") as fh:
                    lines = fh.readlines()
            except OSError:
                continue
            k = kind_of(p, "".join(lines[:80]))
            members.append({"file": rel, "kind": k, "lines": len(lines)})
            if k == "cobol":
                programs.append(dict(file=rel, **scan_cobol(p, lines, rel)))
            elif k == "pli":
                programs.append(dict(file=rel, **scan_pli(p, lines, rel)))
            elif k == "assembler":
                programs.append(dict(file=rel, **scan_asm(p, lines, rel)))
            elif k in ("jcl", "jcl_proc"):
                jobs.append(dict(file=rel, **scan_jcl(p, lines, rel)))

    copybook_names = {os.path.splitext(os.path.basename(m["file"]))[0].upper()
                      for m in members if m["kind"] in ("copybook", "pli_include", "assembler_macro", "db2_dclgen")}
    program_ids = {p["program_id"] for p in programs}
    unresolved = Counter()
    system_refs = Counter()
    dynamic_refs = Counter()
    for p in programs:
        p["facts"]["copybooks"] = [c for c in p["facts"].get("copybooks", []) if c["name"] not in ("REPLACING", "OF", "IN")]
        for c in p["facts"].get("copybooks", []):
            if c["name"] in copybook_names:
                continue
            if c["name"].startswith(SYSTEM_PREFIXES):
                system_refs["copybook:" + c["name"]] += 1
            else:
                unresolved["copybook:" + c["name"]] += 1
        for c in p["facts"].get("calls", []) + p["facts"].get("cics_programs", []):
            if c["name"] in program_ids:
                continue
            if c["name"].startswith(SYSTEM_PREFIXES):
                system_refs["program:" + c["name"]] += 1
            elif "-" in c["name"]:
                # a COBOL data-name, i.e. the target is resolved at run time
                dynamic_refs["program:" + c["name"]] += 1
            else:
                unresolved["program:" + c["name"]] += 1

    by_kind = Counter(m["kind"] for m in members)
    loc_by_lang = Counter()
    for p in programs:
        loc_by_lang[p["language"]] += p["loc"]
    summary = {
        "members_by_kind": dict(sorted(by_kind.items())),
        "programs": len(programs),
        "programs_batch": sum(1 for p in programs if p["runtime"] == "batch"),
        "programs_online": sum(1 for p in programs if p["runtime"] == "online"),
        "code_loc_by_language": dict(loc_by_lang),
        "jobs": len(jobs),
        "sql_tables": sorted({t["name"] for p in programs for t in p["facts"].get("sql_tables", [])}),
        "uses_ims": sorted({p["program_id"] for p in programs if p["facts"].get("ims_dli")}),
        "uses_mq": sorted({p["program_id"] for p in programs if p["facts"].get("mq_calls")}),
        "unresolved_references": dict(sorted(unresolved.items())),
        "system_references": dict(sorted(system_refs.items())),
        "dynamic_references": dict(sorted(dynamic_refs.items())),
    }
    out = {"schema": "mainframe-inventory/v1", "source_root": a.src, "summary": summary,
           "members": members, "programs": programs, "jobs": jobs}
    os.makedirs(os.path.dirname(os.path.abspath(a.out)), exist_ok=True)
    with open(a.out, "w") as fh:
        json.dump(out, fh, indent=2)

    if a.report:
        r = ["# Inventory report", "", f"Source root: `{a.src}`", "",
             "| Metric | Value |", "|---|---|"]
        r += [f"| Programs | {summary['programs']} ({summary['programs_batch']} batch, {summary['programs_online']} online) |",
              f"| Code LOC by language | {', '.join(f'{k}: {v}' for k, v in summary['code_loc_by_language'].items())} |",
              f"| JCL jobs/procs | {summary['jobs']} |",
              f"| Embedded SQL tables | {len(summary['sql_tables'])} |",
              f"| Programs using IMS DL/I | {len(summary['uses_ims'])} |",
              f"| Programs using MQ | {len(summary['uses_mq'])} |",
              f"| Unresolved references (missing from export) | {len(summary['unresolved_references'])} |",
              f"| Dynamic call/XCTL targets (resolved at run time) | {len(summary['dynamic_references'])} |",
              f"| IBM system/middleware references | {len(summary['system_references'])} |", "",
              "## Members by kind", "", "| Kind | Count |", "|---|---|"]
        r += [f"| {k} | {v} |" for k, v in summary["members_by_kind"].items()]
        r += ["", "## Programs (largest first)", "", "| Program | Lang | Runtime | LOC | Copybooks | Calls | CICS LINK/XCTL | SQL tables | Flags |", "|---|---|---|---|---|---|---|---|---|"]
        for p in sorted(programs, key=lambda x: -x["loc"]):
            f = p["facts"]
            fl = ", ".join(f"{k}={v}" for k, v in p["complexity_flags"].items())
            r.append(f"| {p['program_id']} | {p['language']} | {p['runtime']} | {p['loc']} | {len(f.get('copybooks', []))} | "
                     f"{len({c['name'] for c in f.get('calls', [])})} | {len({c['name'] for c in f.get('cics_programs', [])})} | "
                     f"{len({c['name'] for c in f.get('sql_tables', [])})} | {fl} |")
        if summary["unresolved_references"]:
            r += ["", "## Unresolved references (ask the owning team for these members)", ""]
            r += [f"- `{k}` ({v} refs)" for k, v in summary["unresolved_references"].items()]
        os.makedirs(os.path.dirname(os.path.abspath(a.report)), exist_ok=True)
        with open(a.report, "w") as fh:
            fh.write("\n".join(r) + "\n")
    print(json.dumps(summary, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
