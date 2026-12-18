#!/usr/bin/env python3
"""Phase 1 - Inventory / discovery.

Deterministic, stdlib-only scan of a mainframe source export. It classifies
every member and parses every place application behaviour lives:

  programs   COBOL, PL/I, Assembler: PROGRAM-ID, LOC, COPY/%INCLUDE, static and
             dynamic CALLs, EXEC CICS/SQL/DLI (statements split across lines are
             joined), file SELECT/ASSIGN and FD record copybooks, IMS, MQ queue
             usage, data-names resolved to their VALUE/MOVE literals, compiler
             options (CBL/PROCESS), complexity flags
  CICS CSD   transactions -> programs, programs, mapsets, files with DSNs,
             TD queues, TS models, Db2 entries, lists and groups
  BMS        mapsets, maps, fields with position, length and attributes
  JCL        jobs, steps, PROCs (in-stream and catalogued) expanded with
             symbolic overrides, DD/DSN/DISP, COND and IF/THEN/ELSE, utility
             steps (IDCAMS, SORT, IEBGENER, IKJEFT01 DSN RUN, DFSRRC00, Db2
             utilities, compile/link) with their control cards
  VSAM       IDCAMS DEFINE CLUSTER/AIX/PATH/GDG (keys, record sizes), REPRO,
             DELETE, LISTCAT listings
  Db2        DDL tables/columns/keys/indexes/views, DCLGEN tables and host
             variables, stored procedures with external program names
  IMS        DBD segments/fields, PSB PCBs/SENSEGs, APPLCTN/TRANSACT
  MQ         MQSC queue/process definitions and queue names used by programs
  Scheduler  one plug-in module per product in tools/schedulers/ (Control-M, CA-7,
             IWS for z/OS, IWS distributed, ESP, AutoSys parsed; Zeke, Automic
             detected): jobs, predecessors, triggers, conditions

It then cross-references them: programs referenced but missing from the export,
programs never referenced, datasets linking jobs, files and programs, copybooks
shared across programs and files, transactions, mapsets, Db2 tables, IMS PSBs,
queues and scheduled jobs. Finally tools/tech_detect.py builds the technology
profile: which product is used for each component (JCL and JES flavour,
scheduler, online monitor, data stores, transfer, languages, utilities, security,
compiler and runtime), with evidence and the kit's support level for each.

The output is evidence, not interpretation: every fact carries file + line
(physical line, 1-based) so a reviewer can trace it back to source.

Usage:
  python3 tools/inventory.py --src legacy/ --out modernization/inventory/inventory.json \
      [--report modernization/inventory/INVENTORY.md]
"""
import argparse
import json
import os
import re
import sys
from collections import Counter, defaultdict

import legacy_parsers as lp
import schedulers
import tech_detect

SCHEMA = "mainframe-inventory/v3"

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
    ".dcl": "db2_dclgen", ".dclgen": "db2_dclgen", ".ddl": "db2_ddl", ".sql": "db2_ddl",
    ".mqsc": "mqsc", ".mqs": "mqsc",
    ".ctl": "control", ".cntl": "control", ".sysin": "control", ".parm": "control",
    ".dat": "data", ".ps": "data", ".vsam": "data", ".seq": "data",
    ".txt": None, ".lst": None, ".xml": None, ".json": None, ".list": None,
    ".md": "documentation", ".rst": "documentation", ".html": "documentation", ".htm": "documentation",
    ".pdf": "documentation", ".png": "documentation", ".jpg": "documentation", ".jpeg": "documentation",
    ".gif": "documentation", ".svg": "documentation", ".docx": "documentation", ".xlsx": "documentation",
    ".pptx": "documentation",
}
DIR_HINT = {  # directory names commonly used in mainframe exports
    "cbl": "cobol", "cobol": "cobol", "src": None, "cpy": "copybook", "copybooks": "copybook",
    "copylib": "copybook", "cpy-bms": "copybook", "jcl": "jcl", "proc": "jcl_proc", "procs": "jcl_proc",
    "proclib": "jcl_proc", "bms": "bms", "asm": "assembler", "maclib": "assembler_macro",
    "macros": "assembler_macro", "pli": "pli", "csd": "cics_csd", "dcl": "db2_dclgen", "dclgen": "db2_dclgen",
    "ddl": "db2_ddl", "dbd": "ims_dbd", "psb": "ims_psb", "ctl": "control", "cntl": "control",
    "ctlcard": "control", "ctlcards": "control", "sysin": "control", "parmlib": "control", "data": "data",
    "mqsc": "mqsc",
}
SKIP_DIRS = {".git", "node_modules", "target", "build", "migrated", "modernization", ".cursor"}
SNIFF_KINDS = {"unknown", "data", "control"}
PROGRAM_KINDS = {"cobol", "pli", "assembler"}
NOT_PARSED = {"data", "documentation", "unknown", "empty", "copybook", "pli_include", "assembler_macro", "control",
              "vse_jcl"}
CONTROL_DDS = {"SYSIN", "SYSTSIN", "SORTCNTL", "DFSPARM", "SYSLIN", "CEEOPTS", "TOOLIN", "SYSUDUMP"}
SQL_NOISE = {"SQLCA", "SQLDA", "DUAL", "TABLE", "WHERE", "SELECT", "VALUES", "SET", "FINAL", "NEW", "OLD"}
FIGURATIVE = {"SPACE", "SPACES", "ZERO", "ZEROS", "ZEROES", "LOW-VALUE", "LOW-VALUES", "HIGH-VALUE",
              "HIGH-VALUES", "QUOTE", "QUOTES", "NULL", "NULLS", "ALL", "FUNCTION", "LENGTH"}


# ---------------------------------------------------------------------------
# Classification

def kind_of(path, text_head):
    k = _kind_of(path, text_head)
    if k in ("jcl", "jcl_proc") and tech_detect.VSE_JCL.search(text_head.upper()):
        return "vse_jcl"
    return k


def _kind_of(path, text_head):
    base = os.path.basename(path)
    ext = os.path.splitext(base)[1].lower()
    k = EXT_KIND.get(ext, "unknown")
    if k is None or k == "unknown":
        parent = os.path.basename(os.path.dirname(path)).lower()
        k = DIR_HINT.get(parent) or "unknown"
    if k in SNIFF_KINDS or ext in ("", ".txt", ".lst", ".xml", ".json", ".list") or k in ("jcl",):
        up = text_head.upper()
        if k == "jcl":
            if not re.search(r"^//\S+\s+JOB\b", up, re.M) and re.search(r"^//\S*\s+PROC\b", up, re.M):
                return "jcl_proc"
            return k
        if re.search(r"^.{6}[ D].*\b(IDENTIFICATION|ID)\s+DIVISION\b", up, re.M) or "PROGRAM-ID" in up:
            return "cobol"
        if re.search(r":\s*PROC(EDURE)?\s+OPTIONS\s*\(", up):
            return "pli"
        s = lp.sniff(up)
        if s is None or s.startswith("scheduler_"):
            s = schedulers.sniff(up) or s
        if s:
            return s
        if re.search(r"^\S+\s+CSECT\b", up, re.M):
            return "assembler"
    return k


# ---------------------------------------------------------------------------
# COBOL

def cobol_code_lines(lines):
    """Yield (lineno, code) for fixed-format COBOL, skipping comments/blank.

    Columns 1-6 sequence, 7 indicator, 8-72 code."""
    for i, raw in enumerate(lines, 1):
        line = raw.rstrip("\r\n").expandtabs(8)
        if len(line) >= 7 and line[6] in "*/":
            continue
        if line.lstrip().startswith("*>"):
            continue
        code = line[7:72] if len(line) > 7 else ""
        if "*>" in code:
            code = code[:code.index("*>")]
        if code.strip():
            yield i, code


def mask_literals(code):
    """Replace the inside of quoted literals with NUL so keyword searches skip them."""
    out, q = [], None
    for ch in code:
        if q:
            if ch == q:
                q = None
                out.append(ch)
            else:
                out.append("\0")
        elif ch in "'\"":
            q = ch
            out.append(ch)
        else:
            out.append(ch)
    return "".join(out)


class Source:
    """Joined code text of one program with literal masking and line mapping."""

    def __init__(self, code_lines):
        self.lm = lp.LineMap()
        masked = []
        for n, c in code_lines:
            self.lm.add(n, c)
            masked.append(mask_literals(c))
        self.text = self.lm.text()
        self.masked = "\n".join(masked)

    def line(self, pos):
        return self.lm.line_at(pos)

    def literal_at(self, qpos):
        """Original text of the literal whose opening quote is at qpos."""
        q = self.masked[qpos]
        end = self.masked.find(q, qpos + 1)
        end = len(self.masked) if end < 0 else end
        return self.text[qpos + 1:end]


VALUE_RX = re.compile(r"(?<![\w-])(\d{1,2})\s+([A-Z0-9][A-Z0-9-]*)\b([^.]*?)\bVALUES?\s+(?:IS\s+|ARE\s+)?(['\"])", re.I)
MOVE_LIT_RX = re.compile(r"(?<![\w-])MOVE\s+(['\"])", re.I)
MOVE_NAME_RX = re.compile(r"(?<![\w-])MOVE\s+([A-Z][A-Z0-9-]*)\s+TO\s+([A-Z][A-Z0-9-]*)", re.I)
NAME_AFTER_TO = re.compile(r"\s*TO\s+([A-Z][A-Z0-9-]*)", re.I)
IDENT = r"[A-Z][A-Z0-9-]*(?:\s*\([^()]*\))?(?:\s+(?:OF|IN)\s+[A-Z][A-Z0-9-]*)*"
IDENT_RX = re.compile(IDENT, re.I)
MOVE_STOP = {"MOVE", "IF", "ELSE", "END-IF", "CALL", "PERFORM", "SET", "ADD", "SUBTRACT", "MULTIPLY", "DIVIDE",
             "COMPUTE", "DISPLAY", "GO", "GOBACK", "EXIT", "STRING", "UNSTRING", "INITIALIZE", "EVALUATE", "WHEN",
             "END-EVALUATE", "END-PERFORM", "END-CALL", "CONTINUE", "EXEC", "READ", "WRITE", "REWRITE", "OPEN",
             "CLOSE", "INSPECT", "ACCEPT", "STOP", "NOT", "AND", "OR", "THEN", "UNTIL", "VARYING", "SEARCH"}
# MQI fields through which a COBOL program hands an object name to MQ (CMQODV / CMQMDV), matched by
# data-name suffix so prefixes changed with COPY ... REPLACING still match.
MQ_NAME_FIELDS = (("-OBJECTNAME", "queue"), ("-REPLYTOQ", "queue"), ("-OBJECTQMGRNAME", "queue manager"),
                  ("-REPLYTOQMGR", "queue manager"))


def data_name_of(ident):
    """`MQOD-OBJECTNAME OF REQ-OD` or `WS-Q(I)` -> the data-name without qualifiers or subscripts."""
    return re.sub(r"\s*\(.*$", "", re.split(r"\s+(?:OF|IN)\s+", ident.upper())[0]).strip()


def mq_field_role(name):
    for suffix, role in MQ_NAME_FIELDS:
        if name.endswith(suffix) or name == suffix[1:]:
            return role
    return None


def move_statements(src, plain):
    """Yield (offset, source, targets) for each MOVE in literal-masked text.

    source is ('lit', text), ('name', data-name) or None (figurative constant, number);
    targets are data-names with qualifiers (OF/IN) and subscripts dropped."""
    for m in re.finditer(r"(?<![\w-])MOVE\s+", plain, re.I):
        p = m.end()
        if p < len(plain) and plain[p] in "'\"":
            end = plain.find(plain[p], p + 1)
            if end < 0:
                continue
            source, p = ("lit", src.literal_at(p).strip()), end + 1
        else:
            im = IDENT_RX.match(plain, p) or re.compile(r"\S+").match(plain, p)
            if not im:
                continue
            base = data_name_of(im.group(0))
            source = ("name", base) if re.match(r"[A-Z]", base) and base not in FIGURATIVE else None
            p = im.end()
        t = re.compile(r"\s+TO\s+", re.I).match(plain, p)
        if not t:
            continue
        q, targets = t.end(), []
        while True:
            im = IDENT_RX.match(plain, q)
            if not im or data_name_of(im.group(0)) in MOVE_STOP:
                break
            targets.append(data_name_of(im.group(0)))
            sep = re.compile(r"[\s,]+").match(plain, im.end())
            if not sep:
                break
            q = sep.end()
        yield m.start(), source, targets


def value_map(src, replacing=()):
    vals = defaultdict(set)
    for m in VALUE_RX.finditer(src.masked):
        if m.group(1) == "88":
            continue
        name = m.group(2).upper()
        for a, b in replacing:
            name = name.replace(a, b)
        vals[name].add(src.literal_at(m.end() - 1).strip())
    return vals


def parse_replacing(seg):
    pairs = re.findall(r"==(.*?)==\s+BY\s+==(.*?)==", seg, re.I | re.S)
    if not pairs:
        pairs = re.findall(r"(?:LEADING\s+|TRAILING\s+)?([A-Z0-9:-]+)\s+BY\s+([A-Z0-9:-]+)", seg, re.I)
    return [(a.strip().upper(), b.strip().upper()) for a, b in pairs if a.strip()]


def section_spans(src):
    marks = [(m.start(), m.group(1).upper()) for m in
             re.finditer(r"(?<![\w-])(FILE|WORKING-STORAGE|LOCAL-STORAGE|LINKAGE)\s+SECTION\b", src.masked, re.I)]
    marks += [(m.start(), "PROCEDURE") for m in re.finditer(r"(?<![\w-])PROCEDURE\s+DIVISION\b", src.masked, re.I)]
    return sorted(marks)


def section_at(marks, pos):
    cur = "IDENTIFICATION/ENVIRONMENT"
    for p, name in marks:
        if p <= pos:
            cur = name
        else:
            break
    return cur


def parse_exec_options(body):
    toks = lp.paren_keywords(body)
    words, opts = [], {}
    for k, v, off in toks:
        if k is None:
            continue
        if v is None and not opts:
            words.append(k)
        elif v is not None:
            opts.setdefault(k, (v, off))
        else:
            opts.setdefault(k, (None, off))
    return words, opts


def sql_tables(stmt):
    """Tables named in one SQL statement, with the statement verb."""
    up = re.sub(r"\s+", " ", stmt.upper().replace("\0", "X"))
    out = []
    for m in re.finditer(r"\b(?:INSERT INTO|DELETE FROM|UPDATE|MERGE INTO|LOCK TABLE|JOIN|TRUNCATE(?: TABLE)?)"
                         r"\s+([A-Z][A-Z0-9_#@$]*(?:\.[A-Z][A-Z0-9_#@$]*)?)", up):
        out.append((m.group(1), m.start(1)))
    for m in re.finditer(r"\bFROM\s+(.*?)(?=\bWHERE\b|\bGROUP\b|\bORDER\b|\bHAVING\b|\bFETCH\b|\bUNION\b|"
                         r"\bFOR\b|\bWITH\b|\bINTO\b|\bEXCEPT\b|\bINTERSECT\b|\bJOIN\b|\bINNER\b|\bLEFT\b|"
                         r"\bRIGHT\b|\bFULL\b|\bON\b|\)|$)", up):
        off = m.start(1)
        for part in m.group(1).split(","):
            w = part.strip().split(" ")
            if w and re.fullmatch(r"[A-Z][A-Z0-9_#@$]*(?:\.[A-Z][A-Z0-9_#@$]*)?", w[0]):
                out.append((w[0], off + m.group(1).find(part)))
    res = []
    ctes = lp.cte_names(up)
    for q, off in out:
        parts = q.split(".")
        t = parts[-1]
        if t in SQL_NOISE or (len(parts) > 1 and parts[0] == "SYSIBM") or (len(parts) == 1 and t in ctes):
            continue
        res.append((t, parts[0] if len(parts) > 1 else None, off))
    return res


class Resolver:
    """Resolves COBOL data-names used as CICS/CALL/MQ arguments to literal values."""

    def __init__(self, src, copy_values):
        self.values = value_map(src)
        for vm in copy_values:
            for k, v in vm.items():
                self.values[k] |= v
        self.moves = defaultdict(set)
        self.move_names = defaultdict(set)
        for m in MOVE_LIT_RX.finditer(src.masked):
            q = m.end() - 1
            lit = src.literal_at(q).strip()
            end = src.masked.find(src.masked[q], q + 1)
            t = NAME_AFTER_TO.match(src.masked, end + 1) if end > 0 else None
            if t:
                self.moves[t.group(1).upper()].add(lit)
        for m in MOVE_NAME_RX.finditer(src.masked):
            s, t = m.group(1).upper(), m.group(2).upper()
            if s not in FIGURATIVE:
                self.move_names[t].add(s)

    def candidates(self, name):
        name = name.upper().split()[0]
        c = set(self.values.get(name, ())) | self.moves.get(name, set())
        for s in self.move_names.get(name, ()):
            c |= self.values.get(s, set()) | self.moves.get(s, set())
        return sorted(x for x in c if x)

    def arg(self, raw):
        """raw option text -> dict(name, data_name?, candidates?)."""
        raw = (raw or "").strip()
        if not raw:
            return None
        if raw[0] in "'\"":
            return {"name": lp.unquote(raw).strip().upper(), "literal": True}
        dn = re.split(r"\s+(?:OF|IN)\s+", raw.upper())[0].strip()
        dn = re.sub(r"\(.*$", "", dn).strip()
        cands = [c.upper() for c in self.candidates(dn)]
        if len(cands) == 1:
            return {"name": cands[0], "data_name": dn, "resolved_from": "VALUE/MOVE"}
        d = {"name": dn, "data_name": dn}
        if cands:
            d["candidates"] = cands
        return d


def add(facts, key, rel, line, **kw):
    if "name" in kw and isinstance(kw["name"], str):
        kw["name"] = kw["name"].upper()
    facts[key].append(dict(kw, file=rel, line=line))


def scan_cobol(lines, rel, copy_lookup):
    facts = defaultdict(list)
    code = list(cobol_code_lines(lines))
    src = Source(code)
    loc = len(code)
    masked, text = src.masked, src.text
    program_id, pid_line = None, 1
    m = re.search(r"\bPROGRAM-ID\s*\.?\s*['\"]?([A-Z0-9#@$-]+)", text, re.I)
    if m:
        program_id = m.group(1).upper().rstrip(".")
        pid_line = src.line(m.start())
    marks = section_spans(src)

    # EXEC blocks first, so CALL/SELECT/MOVE scans can skip them
    blocks = []
    for bm in re.finditer(r"(?<![\w-])EXEC\s+(CICS|SQL|DLI)\b(.*?)(?:END-EXEC|$)", masked, re.I | re.S):
        blocks.append((bm.start(), bm.end(), bm.group(1).upper(), bm.start(2), bm.end(2)))
    plain = list(masked)
    for s, e, _, _, _ in blocks:
        for i in range(s, e):
            if plain[i] != "\n":
                plain[i] = " "
    plain = "".join(plain)

    # COPY statements with section context, REPLACING and FD ownership
    fds = [(fm.start(), fm.group(2).upper()) for fm in
           re.finditer(r"(?<![\w-])(FD|SD)\s+([A-Z0-9-]+)", plain, re.I)]
    copy_values = []
    for cm in re.finditer(r"(?<![\w-])COPY\s+", plain, re.I):
        nm = re.match(r"['\"]?([A-Z0-9#@$-]+)['\"]?", text[cm.end():], re.I)
        if not nm:
            continue
        name = nm.group(1).upper()
        if name in ("REPLACING", "OF", "IN"):
            continue
        tail_end = plain.find(".", cm.end() + nm.end())
        seg = text[cm.end() + nm.end(): tail_end if tail_end > 0 else len(text)]
        sect = section_at(marks, cm.start())
        f = {"context": sect}
        if re.search(r"\bREPLACING\b", seg, re.I):
            f["replacing"] = True
        if sect == "FILE":
            owner = [n for p, n in fds if p < cm.start()]
            if owner:
                f["fd"] = owner[-1]
        add(facts, "copybooks", rel, src.line(cm.start()), name=name, **f)
        cb = copy_lookup(name)
        if cb is not None:
            copy_values.append(value_map(cb, parse_replacing(seg) if f.get("replacing") else ()))
    res = Resolver(src, copy_values)

    # EXEC CICS / SQL / DLI
    for s, e, kind, bs, be in blocks:
        line = src.line(s)
        body = text[bs:be]
        if kind == "CICS":
            words, opts = parse_exec_options(body)
            verb = words[0] if words else "?"
            command = " ".join(words[:2]) if len(words) > 1 and words[1] in (
                "TS", "TD", "MAP", "TEXT", "CONTROL", "CONDITION", "ABEND", "AID", "PAGE", "CHANNEL") else verb
            add(facts, "cics_commands", rel, line, name=verb, command=command)
            if verb in ("LINK", "XCTL", "LOAD", "RELEASE") and "PROGRAM" in opts:
                a = res.arg(opts["PROGRAM"][0])
                if a:
                    add(facts, "cics_programs", rel, line, verb=verb, **a)
            if "MAPSET" in opts or ("MAP" in opts and verb in ("SEND", "RECEIVE")):
                a = res.arg(opts["MAPSET"][0]) if "MAPSET" in opts else res.arg(opts["MAP"][0])
                mp = res.arg(opts["MAP"][0]) if "MAP" in opts else None
                if a:
                    extra = {"map": mp["name"]} if mp else {}
                    add(facts, "cics_maps", rel, line, verb=verb, **dict(a, **extra))
            for key in ("FILE", "DATASET"):
                if key in opts and opts[key][0] is not None:
                    a = res.arg(opts[key][0])
                    if a:
                        add(facts, "cics_files", rel, line, verb=verb, **a)
            if verb in ("READQ", "WRITEQ", "DELETEQ"):
                q = opts.get("QUEUE") or opts.get("QNAME")
                if q and q[0]:
                    a = res.arg(q[0])
                    qkind = words[1] if len(words) > 1 and words[1] in ("TS", "TD") else "TS"
                    add(facts, "cics_queues", rel, line, verb=verb, queue_type=qkind, **a)
            if verb in ("START", "RETURN") and "TRANSID" in opts and opts["TRANSID"][0]:
                a = res.arg(opts["TRANSID"][0])
                if a:
                    add(facts, "cics_transids", rel, line, verb=verb, **a)
        elif kind == "SQL":
            stmt = body.strip()
            up = re.sub(r"\s+", " ", stmt.upper())
            if up.startswith("INCLUDE"):
                nm = re.match(r"INCLUDE\s+['\"]?([A-Z0-9#@$-]+)", stmt, re.I)
                if nm and nm.group(1).upper() not in ("SQLCA", "SQLDA"):
                    add(facts, "copybooks", rel, line, name=nm.group(1), context="EXEC SQL INCLUDE")
                continue
            if up.startswith(("WHENEVER", "BEGIN DECLARE", "END DECLARE")) or re.match(r"DECLARE \S+ TABLE", up):
                continue
            verb = up.split(" ")[0] if up else "?"
            if verb == "DECLARE":
                verb = "CURSOR"
            if verb == "CALL":
                pm = re.match(r"CALL\s+([A-Z0-9_#@$.:]+)", up)
                if pm:
                    add(facts, "sql_procedures", rel, line, name=pm.group(1).split(".")[-1])
            for t, qual, _ in sql_tables(stmt):
                add(facts, "sql_tables", rel, line, name=t, op=verb, **({"qualifier": qual} if qual else {}))
        elif kind == "DLI":
            words, opts = parse_exec_options(body)
            segs = [lp.unquote(v).upper() for k, (v, _) in opts.items() if k == "SEGMENT" and v]
            add(facts, "ims_dli", rel, line, name="EXEC DLI", function=words[0] if words else None,
                **({"segments": segs} if segs else {}))

    # CALL statements outside EXEC blocks
    mq_conns = []
    for cm in re.finditer(r"(?<![\w-])CALL\s+(['\"]|[A-Z][A-Z0-9-]*)", plain, re.I):
        line = src.line(cm.start())
        if cm.group(1) in ("'", '"'):
            name = src.literal_at(cm.start(1)).strip().upper()
            if not name:
                continue
            add(facts, "calls", rel, line, name=name)
            if name in ("CBLTDLI", "AIBTDLI", "AERTDLI"):
                add(facts, "ims_dli", rel, line, name=name)
            if name.startswith("MQ") and re.fullmatch(r"MQ[A-Z0-9]+", name):
                add(facts, "mq_calls", rel, line, name=name)
            if name in ("MQCONN", "MQCONNX"):
                um = re.compile(r"\s+USING\s+(?:BY\s+REFERENCE\s+)?(%s)" % IDENT, re.I).match(
                    plain, masked.find(cm.group(1), cm.start(1) + 1) + 1)
                if um:
                    mq_conns.append((line, data_name_of(um.group(1)), name))
        else:
            dn = cm.group(1).upper()
            if dn in ("CBLTDLI",):
                continue
            a = res.arg(dn)
            add(facts, "dynamic_calls", rel, line, **a)

    # ENTRY statements (alternate entry points)
    for em in re.finditer(r"(?<![\w-])ENTRY\s+(['\"])", plain, re.I):
        add(facts, "entries", rel, src.line(em.start()), name=src.literal_at(em.start(1)).strip())

    # SELECT ... ASSIGN with organisation, keys and status
    selects = {}
    for sm in re.finditer(r"(?<![\w-])SELECT\s+(?:OPTIONAL\s+)?([A-Z0-9-]+)\s+ASSIGN\s+(?:TO\s+)?(['\"]|[A-Z0-9#@$:-]+)",
                          plain, re.I):
        sel = sm.group(1).upper()
        assign = src.literal_at(sm.start(2)).strip().upper() if sm.group(2) in ("'", '"') else sm.group(2).upper()
        end = plain.find(".", sm.end())
        clause = re.sub(r"\s+", " ", plain[sm.end(): end if end > 0 else len(plain)].upper())
        line = src.line(sm.start())
        add(facts, "files", rel, line, name=assign)
        dd = assign.split("-")[-1]
        d = {"select": sel, "assign": assign, "dd": dd}
        om = re.search(r"\b(LINE SEQUENTIAL|INDEXED|SEQUENTIAL|RELATIVE)\b", clause)
        d["organization"] = om.group(1) if om else "SEQUENTIAL"
        am = re.search(r"\bACCESS(?: MODE)?(?: IS)? (SEQUENTIAL|RANDOM|DYNAMIC)\b", clause)
        if am:
            d["access"] = am.group(1)
        keys = re.findall(r"\b(ALTERNATE )?RECORD KEY(?: IS)? ([A-Z0-9-]+)( WITH DUPLICATES)?", clause)
        for alt, k, dup in keys:
            if alt:
                d.setdefault("alternate_keys", []).append({"name": k, "duplicates": bool(dup)})
            else:
                d["record_key"] = k
        stm = re.search(r"\bSTATUS(?: IS)? ([A-Z0-9-]+)", clause)
        if stm:
            d["file_status"] = stm.group(1)
        selects[sel] = d
        add(facts, "file_selects", rel, line, name=sel, **{k: v for k, v in d.items() if k != "select"})
    for c in facts.get("copybooks", []):
        if c.get("fd") and c["fd"] in selects:
            c["file_select"] = c["fd"]
    # OPEN modes per SELECT, so readers can be told from writers (INPUT reads; OUTPUT, I-O, EXTEND write)
    opens = defaultdict(list)
    for om in re.finditer(r"(?<![\w-])OPEN\s+(?=(?:INPUT|OUTPUT|I-O|EXTEND)(?![\w-]))", plain, re.I):
        stop = plain.find(".", om.end())
        mode, line = None, src.line(om.start())
        for tok in re.findall(r"[A-Z0-9-]+", plain[om.end(): stop if stop > 0 else om.end() + 2000].upper()):
            if tok in ("INPUT", "OUTPUT", "I-O", "EXTEND"):
                mode = tok
            elif tok in selects and mode:
                opens[tok].append({"mode": mode, "line": line})
            elif tok not in ("WITH", "NO", "REWIND", "LOCK", "REVERSED"):
                break
    for fsel in facts.get("file_selects", []):
        fsel["record_copybooks"] = sorted({c["name"] for c in facts.get("copybooks", []) if c.get("fd") == fsel["name"]})
        if opens.get(fsel["name"]):
            fsel["open_modes"] = sorted({o["mode"] for o in opens[fsel["name"]]})
            fsel["open_lines"] = sorted({o["line"] for o in opens[fsel["name"]]})

    # MQ: a name reaches MQ only when it is moved into an MQI name field (MQOD-OBJECTNAME, MQMD-REPLYTOQ, ...)
    # or passed to MQCONN. A data-name is traced back through MOVEs to VALUE/MOVE literals; a name that
    # nothing in the program assigns (trigger message, received message, file, linkage) is set at run time.
    mq_moves, mq_sets = defaultdict(list), []
    for pos, source, targets in move_statements(src, plain):
        for t in targets:
            if source:
                mq_moves[t].append(source)
                role = mq_field_role(t)
                if role:
                    mq_sets.append((src.line(pos), t, role, source))

    def trace(dn):
        lits, origins, seen, todo = set(), set(), set(), [dn]
        while todo:
            n = todo.pop()
            if n in seen:
                continue
            seen.add(n)
            vals = {v for v in res.values.get(n, ()) if v}
            lits |= vals
            ins = mq_moves.get(n, [])
            for kind, v in ins:
                if kind == "name":
                    todo.append(v)
                elif v:
                    lits.add(v)
            if not vals and not ins:
                origins.add(n)
        return sorted({v.upper() for v in lits}), sorted(origins)

    def mq_ref(key, line, via, source, skip_unset=False):
        if source[0] == "lit":
            if source[1]:
                add(facts, key, rel, line, name=source[1], literal=True, via=via % "literal")
            return
        dn = source[1]
        lits, origins = trace(dn)
        if skip_unset and not lits and origins == [dn]:
            return
        d = {"data_name": dn, "via": via % dn}
        if len(lits) == 1 and not origins:
            d.update(name=lits[0], resolved_from="VALUE/MOVE")
        else:
            d["name"] = dn
            if lits:
                d["candidates"] = lits
            if origins:
                d.update(dynamic=True, set_from=origins)
        add(facts, key, rel, line, **d)

    for line, target, role, source in mq_sets:
        mq_ref("mq_queues" if role == "queue" else "mq_queue_managers", line, "MOVE %s TO " + target, source)
    for line, dn, verb in mq_conns:
        # An MQCONN name nobody assigns is usually VALUE SPACES: the default queue manager.
        mq_ref("mq_queue_managers", line, "CALL '%s' USING %%s" % verb, ("name", dn), skip_unset=True)
    if facts.get("mq_calls"):
        for c in facts.get("copybooks", []):
            if c["name"].startswith("CMQ"):
                add(facts, "mq_structures", rel, c["line"], name=c["name"])

    # Complexity flags: count statements, ignoring literals
    flags = Counter()
    for (n, c) in code:
        mc = mask_literals(c)
        if re.search(r"(?<![\w-])GO\s+TO\b", mc, re.I):
            flags["goto"] += 1
        if re.search(r"\bCOMP(?:UTATIONAL)?-3\b|\bPACKED-DECIMAL\b", mc, re.I):
            flags["comp3"] += 1
        if re.search(r"\bREDEFINES\b", mc, re.I):
            flags["redefines"] += 1
        if re.search(r"(?<![\w-])ALTER\s+[A-Z0-9-]+\s+TO\b", mc, re.I):
            flags["alter"] += 1
    for om in re.finditer(r"\bOCCURS\b[^.]*?\bDEPENDING\s+ON\s+([A-Z0-9-]+)", plain, re.I):
        if om.group(1).upper() == "EIBCALEN":
            flags["commarea_odo"] += 1
        else:
            flags["occurs_depending"] += 1

    options = []
    for n, raw in enumerate(lines[:40], 1):
        t = raw.rstrip("\r\n")
        om = re.match(r"^(?:.{6} |\s*)(CBL|PROCESS)\s+(.+)$", t, re.I)
        if om:
            body = om.group(2)[:65].strip()
            options.append({"source": om.group(1).upper(), "options": body, "file": rel, "line": n})
        if re.search(r"\b(IDENTIFICATION|ID)\s+DIVISION", t, re.I):
            break

    runtime = "online" if facts.get("cics_commands") else "batch"
    out_facts = {k: dedupe(v) for k, v in facts.items()}
    return {"program_id": program_id or os.path.splitext(os.path.basename(rel))[0].upper(), "line": pid_line,
            "language": "cobol", "runtime": runtime, "loc": loc, "complexity_flags": dict(flags),
            "compile_options": options, "facts": out_facts}


# ---------------------------------------------------------------------------
# PL/I

def scan_pli(lines, rel):
    facts = defaultdict(list)
    lm = lp._sql_text(lines, dash_comments=False)
    text = lm.text()
    masked = mask_literals(text)
    loc = sum(1 for p in lm.parts if p.strip())
    pid, pid_line = None, 1
    m = re.search(r"^\s*([A-Z0-9_#@$]+)\s*:\s*PROC(?:EDURE)?\b", masked, re.I | re.M)
    if m:
        pid, pid_line = m.group(1).upper(), lm.line_at(m.start())
    plain = list(masked)
    for bm in re.finditer(r"\bEXEC\s+(CICS|SQL|DLI)\b(.*?);", masked, re.I | re.S):
        kind, body, line = bm.group(1).upper(), text[bm.start(2):bm.end(2)], lm.line_at(bm.start())
        for i in range(bm.start(), bm.end()):
            if plain[i] != "\n":
                plain[i] = " "
        if kind == "CICS":
            words, opts = parse_exec_options(body)
            verb = words[0] if words else "?"
            add(facts, "cics_commands", rel, line, name=verb)
            if verb in ("LINK", "XCTL") and "PROGRAM" in opts:
                add(facts, "cics_programs", rel, line, name=lp.unquote(opts["PROGRAM"][0]), verb=verb)
            for key in ("FILE", "DATASET"):
                if key in opts and opts[key][0]:
                    add(facts, "cics_files", rel, line, name=lp.unquote(opts[key][0]), verb=verb)
        elif kind == "SQL":
            up = re.sub(r"\s+", " ", body.strip().upper())
            if up.startswith("INCLUDE"):
                nm = up.split(" ")[1] if len(up.split(" ")) > 1 else ""
                if nm and nm not in ("SQLCA", "SQLDA"):
                    add(facts, "copybooks", rel, line, name=nm)
            elif not up.startswith(("WHENEVER", "DECLARE")) or " CURSOR " in up:
                for t, qual, _ in sql_tables(body):
                    add(facts, "sql_tables", rel, line, name=t, op=up.split(" ")[0])
        else:
            add(facts, "ims_dli", rel, line, name="EXEC DLI")
    plain = "".join(plain)
    for im in re.finditer(r"%INCLUDE\s+(?:[A-Z0-9_#@$]+\s*\(\s*)?([A-Z0-9_#@$]+)", plain, re.I):
        add(facts, "copybooks", rel, lm.line_at(im.start()), name=im.group(1))
    for cm in re.finditer(r"(?<![\w#@$])CALL\s+([A-Z0-9_#@$]+)", plain, re.I):
        name = cm.group(1).upper()
        line = lm.line_at(cm.start())
        add(facts, "calls", rel, line, name=name)
        if name in ("PLITDLI", "AIBTDLI"):
            add(facts, "ims_dli", rel, line, name=name)
        if re.fullmatch(r"MQ[A-Z0-9]+", name):
            add(facts, "mq_calls", rel, line, name=name)
    options = [{"source": "*PROCESS", "options": raw[8:].strip()[:200], "file": rel, "line": n}
               for n, raw in enumerate(lines[:40], 1) if raw.upper().lstrip().startswith(("*PROCESS", "%PROCESS"))]
    return {"program_id": pid or os.path.splitext(os.path.basename(rel))[0].upper(), "line": pid_line,
            "language": "pli", "runtime": "online" if facts.get("cics_commands") else "batch",
            "loc": loc, "complexity_flags": {}, "compile_options": options,
            "facts": {k: dedupe(v) for k, v in facts.items()}}


def dedupe(items):
    seen, out = set(), []
    for it in items:
        key = it.get("name"), it.get("line"), it.get("verb"), it.get("op")
        if key in seen:
            continue
        seen.add(key)
        out.append(it)
    return out


def count_facts(obj):
    if isinstance(obj, dict):
        return (1 if "line" in obj and "file" in obj else 0) + sum(count_facts(v) for v in obj.values())
    if isinstance(obj, list):
        return sum(count_facts(v) for v in obj)
    return 0


def walk_facts(obj):
    if isinstance(obj, dict):
        if "file" in obj and "line" in obj:
            yield obj
        for v in obj.values():
            yield from walk_facts(v)
    elif isinstance(obj, list):
        for v in obj:
            yield from walk_facts(v)


def base_name(rel):
    return os.path.splitext(os.path.basename(rel))[0].upper()


# ---------------------------------------------------------------------------
# Main

def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--src", required=True, help="root of the legacy source tree")
    ap.add_argument("--out", required=True, help="path for inventory.json")
    ap.add_argument("--report", help="optional Markdown summary path")
    a = ap.parse_args()
    inv = build_inventory(a.src)
    os.makedirs(os.path.dirname(os.path.abspath(a.out)), exist_ok=True)
    with open(a.out, "w") as fh:
        json.dump(inv, fh, indent=2)
    if a.report:
        os.makedirs(os.path.dirname(os.path.abspath(a.report)), exist_ok=True)
        with open(a.report, "w") as fh:
            fh.write(render_report(inv))
    print(json.dumps(inv["summary"], indent=2))
    return 0


def build_inventory(src_root):
    # Pass 1: read and classify
    members, texts = [], {}
    for root, dirs, files in os.walk(src_root):
        dirs[:] = sorted(d for d in dirs if d not in SKIP_DIRS)
        for f in sorted(files):
            p = os.path.join(root, f)
            rel = os.path.relpath(p, os.path.dirname(os.path.abspath(src_root.rstrip("/"))))
            try:
                with open(p, "r", encoding="latin-1") as fh:
                    lines = fh.readlines()
            except OSError:
                continue
            k = kind_of(p, "".join(lines[:200])) if any(l.strip() for l in lines) else "empty"
            members.append({"file": rel, "kind": k, "lines": len(lines)})
            texts[rel] = lines

    by_base = defaultdict(list)
    for m in members:
        by_base[base_name(m["file"])].append(m)
    copy_kinds = ("copybook", "pli_include", "assembler_macro", "db2_dclgen")
    copybook_files = {}
    for m in members:
        if m["kind"] in copy_kinds:
            copybook_files.setdefault(base_name(m["file"]), m["file"])
    copy_cache = {}

    def copy_lookup(name):
        rel = copybook_files.get(name)
        if rel is None:
            return None
        if rel not in copy_cache:
            copy_cache[rel] = Source(list(cobol_code_lines(texts[rel])))
        return copy_cache[rel]
    macro_names = {base_name(m["file"]) for m in members if m["kind"] == "assembler_macro"}

    # Pass 2: parse every member by kind
    programs, jobs = [], []
    cics = defaultdict(list)
    bms_sets, vsam, db2, ims, mq_objects, sched_jobs, controls = [], defaultdict(list), defaultdict(list), \
        defaultdict(list), [], [], []
    parse_gaps = []
    coverage = defaultdict(lambda: {"members": 0, "parsed": 0, "facts": 0})

    def merge(dst, part, keys):
        for k in keys:
            dst[k].extend(part.get(k, []))

    for m in members:
        rel, k, lines = m["file"], m["kind"], texts[m["file"]]
        cov = coverage[k]
        cov["members"] += 1
        produced = None
        try:
            if k == "cobol":
                produced = dict(file=rel, **scan_cobol(lines, rel, copy_lookup))
                programs.append(produced)
                dcl = lp.parse_dclgen(lines, rel)
                if dcl["tables"]:
                    for t in dcl["tables"]:
                        t["inline_in_program"] = produced["program_id"]
                    db2["tables"].extend(dcl["tables"])
            elif k == "pli":
                produced = dict(file=rel, **scan_pli(lines, rel))
                programs.append(produced)
            elif k == "assembler":
                r = lp.scan_asm(lines, rel, macro_names)
                produced = dict(file=rel, language="assembler", runtime="online" if r["facts"]["cics_commands"]
                                else "batch", complexity_flags={}, **r)
                produced["facts"] = {kk: v for kk, v in r["facts"].items() if v}
                programs.append(produced)
            elif k in ("jcl", "jcl_proc"):
                produced = dict(file=rel, **lp.scan_jcl(lines, rel))
                jobs.append(produced)
            elif k == "cics_csd":
                produced = lp.parse_csd(lines, rel)
                for kk, v in produced.items():
                    if isinstance(v, list):
                        cics[kk].extend(v)
                if produced["unrecognised"]:
                    parse_gaps.append({"file": rel, "kind": k,
                                       "reason": "%d CSD commands not recognised" % produced["unrecognised"]})
            elif k == "bms":
                produced = lp.parse_bms(lines, rel)
                bms_sets.extend(produced["mapsets"])
            elif k == "idcams":
                produced = lp.parse_idcams([(n, t) for n, t in enumerate(lines, 1)], rel)
                merge(vsam, produced, ("clusters", "alternate_indexes", "paths", "gdgs", "nonvsam", "operations",
                                       "rc_logic"))
                if produced["unrecognised"]:
                    parse_gaps.append({"file": rel, "kind": k,
                                       "reason": "%d IDCAMS commands not recognised" % produced["unrecognised"]})
            elif k == "catalog_listing":
                produced = lp.parse_listcat(lines, rel)
                merge(vsam, produced, ("clusters", "alternate_indexes", "paths", "gdgs", "nonvsam"))
                for mm in produced["mismatches"]:
                    parse_gaps.append({"file": rel, "kind": k,
                                       "reason": "LISTCAT summary at line %d reports %d %s entries but %d were "
                                                 "parsed" % (mm["line"], mm["reported"], mm["entry_type"],
                                                             mm["listed"])})
            elif k == "db2_ddl":
                produced = lp.parse_ddl(lines, rel)
                merge(db2, produced, ("tables", "indexes", "views", "aliases", "procedures", "triggers",
                                      "tablespaces", "sequences"))
                if produced["unrecognised"]:
                    parse_gaps.append({"file": rel, "kind": k,
                                       "reason": "%d SQL statements not recognised" % produced["unrecognised"]})
            elif k == "db2_dclgen":
                produced = lp.parse_dclgen(lines, rel)
                db2["tables"].extend(produced["tables"])
            elif k in ("ims_dbd", "ims_psb", "ims_gen"):
                produced = lp.parse_ims(lines, rel)
                merge(ims, produced, ("dbds", "psbs", "applications", "transactions"))
            elif k == "mqsc":
                produced = lp.parse_mqsc(lines, rel)
                mq_objects.extend(produced["objects"])
            elif schedulers.by_kind(k):
                produced = schedulers.by_kind(k).parse(lines, rel)
                sched_jobs.extend(produced["jobs"])
                parse_gaps.extend({"file": rel, "kind": k, "reason": g} for g in produced["gaps"])
            elif k == "sort_control":
                produced = dict(file=rel, type="sort", **lp.parse_sort([(n, t) for n, t in enumerate(lines, 1)], rel))
                controls.append(produced)
            elif k == "tso_control":
                produced = dict(file=rel, type="systsin",
                                **lp.parse_systsin([(n, t) for n, t in enumerate(lines, 1)], rel))
                controls.append(produced)
            elif k == "copybook":
                if re.search(r"EXEC\s+SQL\s+DECLARE\s+\S+\s+TABLE", "".join(lines), re.I):
                    produced = lp.parse_dclgen(lines, rel)
                    db2["tables"].extend(produced["tables"])
        except Exception as e:  # keep going; the gap is reported and the gate requires it to be explained
            parse_gaps.append({"file": rel, "kind": k, "reason": "parser error: %s: %s" % (type(e).__name__, e)})
            produced = None
        n = count_facts(produced) if produced is not None else 0
        cov["facts"] += n
        if n:
            cov["parsed"] += 1
        elif k not in NOT_PARSED and not any(g["file"] == rel for g in parse_gaps):
            parse_gaps.append({"file": rel, "kind": k, "reason": "no facts recognised"})

    # Pass 3: JCL - control members, PROC expansion, embedded IDCAMS
    control_members = {}
    for m in members:
        if m["kind"] in ("control", "sort_control", "tso_control", "idcams", "db2_ddl", "unknown", "data"):
            control_members.setdefault(base_name(m["file"]), m["file"])
    proc_index = {}
    for j in jobs:
        if j["kind"] in ("proc", "fragment"):
            proc_def = {"name": j["job"], "defaults": (j.get("proc") or {}).get("defaults", {}),
                        "steps": j["steps"], "file": j["file"], "line": j["line"]}
            proc_index.setdefault(j["job"], proc_def)
            proc_index.setdefault(base_name(j["file"]), proc_def)
    instream = {(p["file"], (p["name"] or "").upper()): p for j in jobs for p in j["procs"]}

    def lookup(name, file):
        return instream.get((file, name)) or proc_index.get(name)

    referenced_members = []

    def cards_for(dds):
        out = {}
        for d in dds:
            ddn = (d.get("dd") or d.get("concat_of") or "").split(".")[-1]
            if not d.get("member") or not (ddn in CONTROL_DDS or ddn.endswith("CNTL")):
                continue
            rel = control_members.get(d["member"])
            if rel:
                d["member_file"] = rel
                out.setdefault(ddn, {"file": rel, "cards": [(n, t) for n, t in enumerate(texts[rel], 1)]})
            elif by_base.get(d["member"]):
                d["member_file"] = by_base[d["member"]][0]["file"]
            else:
                d["member_missing"] = True
                referenced_members.append({"name": d["member"], "dd": ddn, "dataset": d.get("dataset")})
        return out

    for j in jobs:
        syms = dict(j["symbols"])
        if j.get("proc"):
            syms.update(j["proc"]["defaults"])
        for s in j["steps"]:
            mc = cards_for(s["dds"])
            if s.get("program"):
                lp.analyze_step(s, syms, j["file"], mc)
            elif s.get("proc"):
                d = lookup(s["proc"], j["file"])
                if d:
                    s["proc_found"] = True
                    s["expanded_steps"] = lp.expand_proc_call(s, d, j["symbols"], lookup, cards_for)
                else:
                    s["proc_found"] = False
        for p in j["procs"]:
            for s in p["steps"]:
                if s.get("program"):
                    lp.analyze_step(s, dict(syms, **p["defaults"]), j["file"], cards_for(s["dds"]))

    def all_steps(job):
        for s in job["steps"]:
            yield s, None
            stack = [(e, s) for e in s.get("expanded_steps", [])]
            while stack:
                e, parent = stack.pop(0)
                yield e, s
                stack[0:0] = [(x, s) for x in e.get("expanded_steps", [])]

    program_ids = {p["program_id"] for p in programs}
    for p in programs:
        for e in p["facts"].get("entries", []):
            program_ids.add(e["name"])
    program_ids |= {base_name(p["file"]) for p in programs}

    build_options = []
    for p in programs:
        for o in p.get("compile_options", []):
            build_options.append(dict(o, program=p["program_id"], kind="compile"))
    for j in jobs:
        programs_run = []
        datasets = []
        for s, parent in all_steps(j):
            ctrl = s.get("control", {})
            for key in ("clusters", "alternate_indexes", "paths", "gdgs", "nonvsam", "operations", "rc_logic"):
                vsam[key].extend(dict(x, job=j["job"]) for x in ctrl.get("idcams", {}).get(key, []))
            prog = s.get("program")
            sname = "%s.%s" % (parent["step"], s["step"]) if parent else s["step"]
            where = {"file": j["file"], "line": (parent or s)["line"]}
            via_proc = {"proc": s["proc"], "proc_file": s["file"], "proc_line": s["line"]} if parent else {}
            if prog and not lp.is_system_program(prog) and not prog.startswith("*."):
                programs_run.append(dict(program=prog, step=sname, via="EXEC PGM", **dict(where, **via_proc)))
            for inv in s.get("invokes", []):
                programs_run.append(dict(program=inv["program"], step=sname, via=inv["via"],
                                         file=inv["file"], line=inv["line"],
                                         **({"psb": inv["psb"]} if inv.get("psb") else {})))
            if ctrl.get("options") or ctrl.get("runtime_options") or ctrl.get("linkedit"):
                kind = s.get("utility") or ("runtime" if ctrl.get("runtime_options") else "step")
                build_options.append({"kind": kind, "job": j["job"], "step": sname,
                                      "program": prog, "options": ctrl.get("options"),
                                      "runtime_options": (ctrl.get("runtime_options") or {}).get("text"),
                                      "linkedit": ctrl.get("linkedit"), "file": s["file"], "line": s["line"]})
            for b in ctrl.get("systsin", {}).get("binds", []):
                build_options.append({"kind": "db2-bind", "job": j["job"], "step": sname, "plan": b.get("plan"),
                                      "package": b.get("package"), "members": b.get("members"),
                                      "file": b["file"], "line": b["line"]})
            for d in s.get("dds", []):
                if d.get("dsn"):
                    datasets.append({"name": d.get("dataset") or d["dsn"], "dsn": d["dsn"], "dd": d.get("dd"),
                                     "step": sname, "disp": d.get("disp"), "file": s["file"], "line": d["line"]})
        j["programs_run"] = programs_run
        j["datasets"] = lp_dedupe(datasets)
        lp.clean_steps(j["steps"])
        for p in j["procs"]:
            lp.clean_steps(p["steps"])

    for c in controls:
        for b in c.get("binds", []):
            build_options.append({"kind": "db2-bind", "plan": b.get("plan"), "package": b.get("package"),
                                  "members": b.get("members"), "file": b["file"], "line": b["line"]})

    inv = {
        "schema": SCHEMA, "source_root": src_root,
        "members": members, "programs": programs, "jobs": jobs,
        "cics": {"csd": dict(cics)},
        "bms": {"mapsets": bms_sets},
        "vsam": dict(vsam), "db2": dict(db2), "ims": dict(ims),
        "mq": {"objects": mq_objects},
        "scheduler": {"jobs": sched_jobs},
        "control_members": controls,
        "build_options": build_options,
        "parse_gaps": parse_gaps,
        "referenced_members_missing": sorted({(r["name"], r["dd"]) for r in referenced_members}),
    }
    inv["referenced_members_missing"] = [{"member": a, "dd": b} for a, b in inv["referenced_members_missing"]]
    inv["xref"] = cross_reference(inv, program_ids, copybook_files)
    inv["summary"] = summarize(inv, coverage)
    inv["technology_profile"] = tech_detect.profile(inv, texts)
    inv["summary"]["technology_products"] = len(inv["technology_profile"]["products"])
    inv["summary"]["technology_gaps"] = len(inv["technology_profile"]["gaps"])
    order = ["schema", "source_root", "summary", "technology_profile", "members", "programs", "jobs", "cics", "bms",
             "vsam", "db2", "ims", "mq", "scheduler", "control_members", "build_options", "xref", "parse_gaps",
             "referenced_members_missing"]
    return {k: inv[k] for k in order}


def lp_dedupe(items):
    seen, out = set(), []
    for it in items:
        key = (it.get("name"), it.get("dd"), it.get("step"), it.get("line"), it.get("file"))
        if key not in seen:
            seen.add(key)
            out.append(it)
    return out


# ---------------------------------------------------------------------------
# Cross-reference

def _cands(f):
    """Names a program-reference fact can point at (literal, resolved or candidates)."""
    if f.get("candidates"):
        return list(f["candidates"])
    return [f["name"]] if f.get("name") else []


def cross_reference(inv, program_ids, copybook_files):
    programs = {p["program_id"]: p for p in inv["programs"]}
    csd = inv["cics"]["csd"]
    trans_prog = {t["transid"]: t for t in csd.get("transactions", [])}
    ims_trans = {t["code"]: t for t in inv["ims"].get("transactions", [])}

    refs = defaultdict(list)   # program -> [{via, from, file, line}]
    edges = defaultdict(set)   # program -> programs it can reach directly
    entry = set()

    def ref(name, via, src, f, line, entry_point=False, from_prog=None):
        if not name or "-" in name and name not in program_ids:
            return
        refs[name].append({"via": via, "from": src, "file": f, "line": line,
                           **({"from_program": from_prog} if from_prog else {})})
        if entry_point:
            entry.add(name)
        if from_prog and from_prog != name:
            edges[from_prog].add(name)

    for t in csd.get("transactions", []):
        if t.get("program"):
            ref(t["program"], "CICS transaction", t["transid"], t["file"], t["line"], entry_point=True)
    for p in csd.get("programs", []):
        refs[p["name"]].append({"via": "CSD DEFINE PROGRAM", "from": p.get("group"), "file": p["file"],
                                "line": p["line"], "definition_only": True})
    for u in csd.get("urimaps", []):
        if u.get("program"):
            ref(u["program"], "CICS URIMAP", u["name"], u["file"], u["line"], entry_point=True)
    for j in inv["jobs"]:
        is_job = j.get("kind") == "job"
        for r in j.get("programs_run", []):
            ref(r["program"], ("JCL " if is_job else "PROC ") + r["via"], j["job"], r["file"], r["line"],
                entry_point=is_job)
    for pr in inv["db2"].get("procedures", []):
        if pr.get("external_name"):
            ref(pr["external_name"], "Db2 stored procedure", pr["name"], pr["file"], pr["line"], entry_point=True)
    for a in inv["ims"].get("applications", []):
        if a.get("psb"):
            ref(a["psb"], "IMS APPLCTN", a["psb"], a["file"], a["line"], entry_point=True)

    def trans_target(tid):
        t = trans_prog.get(tid)
        if t and t.get("program"):
            return t["program"]
        t = ims_trans.get(tid)
        return t.get("psb") if t else None

    for o in inv["mq"]["objects"]:
        if o["type"] == "PROCESS" and o.get("applicid"):
            tgt = trans_target(o["applicid"].upper()) or o["applicid"].upper()
            ref(tgt, "MQ trigger PROCESS", o["name"], o["file"], o["line"], entry_point=True)
    for q in csd.get("tdqueues", []):
        if q.get("transid") and trans_target(q["transid"]):
            ref(trans_target(q["transid"]), "TD queue trigger", q["name"], q["file"], q["line"], entry_point=True)

    for pid, p in programs.items():
        f = p["facts"]
        for c in f.get("calls", []):
            ref(c["name"], "CALL", pid, c["file"], c["line"], from_prog=pid)
        for c in f.get("dynamic_calls", []):
            for n in c.get("candidates", []) or ([c["name"]] if c.get("resolved_from") else []):
                ref(n, "dynamic CALL candidate", pid, c["file"], c["line"], from_prog=pid)
        for c in f.get("cics_programs", []):
            via = "CICS " + c.get("verb", "LINK") + (" candidate" if c.get("candidates") else "")
            for n in _cands(c):
                ref(n, via, pid, c["file"], c["line"], from_prog=pid)
        for c in f.get("cics_transids", []):
            for tid in _cands(c):
                tgt = trans_target(tid)
                if tgt:
                    ref(tgt, "CICS %s TRANSID %s" % (c["verb"], tid), pid, c["file"], c["line"], from_prog=pid)

    inv_refs = {k: v for k, v in refs.items()}
    missing = []
    for name, rs in sorted(inv_refs.items()):
        if name in program_ids or lp.is_system_program(name):
            continue
        missing.append({"name": name, "references": rs[:20], "reference_count": len(rs),
                        "definition_only": all(r.get("definition_only") for r in rs)})
    reached_by = {}
    for pid in programs:
        inbound = [r for r in refs.get(pid, []) if not r.get("definition_only") and r.get("from_program") != pid]
        reached_by[pid] = inbound
    no_inbound = sorted(pid for pid, rs in reached_by.items() if not rs)
    reachable = set()
    frontier = [e for e in entry if e in programs]
    while frontier:
        x = frontier.pop()
        if x in reachable:
            continue
        reachable.add(x)
        frontier.extend(y for y in edges.get(x, ()) if y in programs and y not in reachable)
    dynamic_unresolved = sorted({(pid, c["name"]) for pid, p in programs.items()
                                 for key in ("dynamic_calls", "cics_programs")
                                 for c in p["facts"].get(key, []) if c.get("data_name") and not c.get("resolved_from")
                                 and not c.get("candidates")})

    # Datasets: JCL DDs, IDCAMS definitions, CSD files, and the programs behind them
    ds = defaultdict(lambda: defaultdict(list))
    file_selects = {pid: {s["dd"]: s for s in p["facts"].get("file_selects", [])} for pid, p in programs.items()}
    expanded_procs = {s["proc"] for j in inv["jobs"] if j.get("kind") == "job"
                      for s in j["steps"] if s.get("proc_found")}
    dbd_by_dd = {}
    for d in inv["ims"].get("dbds", []):
        for x in d.get("datasets", []):
            if x.get("dd"):
                dbd_by_dd[x["dd"]] = d["name"]
    for j in inv["jobs"]:
        if j.get("kind") == "proc" and j["job"] in expanded_procs:
            continue
        step_prog = defaultdict(set)
        for r in j.get("programs_run", []):
            step_prog[r["step"]].add(r["program"])
        for d in j.get("datasets", []):
            name = d["name"]
            if name.startswith(("&&", "*.")):
                continue
            ds[name]["jobs"].append({"job": j["job"], "step": d["step"], "dd": d["dd"],
                                     "disp": (d.get("disp") or {}).get("status"), "file": d["file"], "line": d["line"]})
            ddn = (d["dd"] or "").split(".")[-1]
            if step_prog.get(d["step"]) and ddn in dbd_by_dd:
                ds[name]["ims"].append({"dbd": dbd_by_dd[ddn], "programs": sorted(step_prog[d["step"]]),
                                        "job": j["job"], "step": d["step"], "file": d["file"], "line": d["line"]})
            for pid in step_prog.get(d["step"], ()):
                sel = file_selects.get(pid, {}).get((d["dd"] or "").split(".")[-1])
                if sel:
                    ds[name]["programs"].append({"program": pid, "select": sel["name"], "dd": sel["dd"],
                                                 "record_copybooks": sel.get("record_copybooks", []),
                                                 "via": "JCL %s step %s" % (j["job"], d["step"]),
                                                 "file": sel["file"], "line": sel["line"]})
    comp_to_cluster = {}
    for c in inv["vsam"].get("clusters", []):
        if c.get("name"):
            ds[c["name"]]["definitions"].append({"type": "VSAM " + (c.get("organization") or "cluster"),
                                                 "keys": c.get("keys"), "recordsize": c.get("recordsize"),
                                                 "file": c["file"], "line": c["line"]})
            for comp in (c.get("data"), c.get("index")):
                if comp:
                    comp_to_cluster[comp] = c["name"]
    for x in inv["vsam"].get("alternate_indexes", []):
        if x.get("relate"):
            ds[x["relate"]]["alternate_indexes"].append({"name": x["name"], "keys": x.get("keys"),
                                                         "unique": x.get("unique"), "file": x["file"],
                                                         "line": x["line"]})
        if x.get("name"):
            ds[x["name"]]["definitions"].append({"type": "VSAM AIX", "relate": x.get("relate"),
                                                 "file": x["file"], "line": x["line"]})
    for x in inv["vsam"].get("paths", []):
        if x.get("name"):
            ds[x["name"]]["definitions"].append({"type": "VSAM PATH", "pathentry": x.get("pathentry"),
                                                 "file": x["file"], "line": x["line"]})
    for x in inv["vsam"].get("gdgs", []):
        if x.get("name"):
            ds[x["name"]]["definitions"].append({"type": "GDG base", "limit": x.get("limit"),
                                                 "file": x["file"], "line": x["line"]})
    for op in inv["vsam"].get("operations", []):
        for k in ("target", "in_dsn", "out_dsn"):
            if op.get(k) and "." in op[k]:
                ds[op[k]]["idcams"].append({"verb": op["verb"], "role": k, "file": op["file"], "line": op["line"]})
    cics_file_users = defaultdict(list)
    for pid, p in programs.items():
        for c in p["facts"].get("cics_files", []):
            for n in _cands(c):
                cics_file_users[n].append({"program": pid, "verb": c.get("verb"), "file": c["file"], "line": c["line"]})
    for cf in csd.get("files", []):
        if cf.get("dsname"):
            ds[cf["dsname"]]["cics_files"].append({"name": cf["name"], "operations": cf.get("operations"),
                                                   "file": cf["file"], "line": cf["line"]})
            for u in cics_file_users.get(cf["name"], []):
                ds[cf["dsname"]]["programs"].append(dict(u, via="CICS FILE " + cf["name"]))
    datasets = {}
    for name in sorted(ds):
        e = {k: v for k, v in ds[name].items()}
        if name in comp_to_cluster:
            e["component_of"] = comp_to_cluster[name]
        e["program_names"] = sorted({x["program"] for x in e.get("programs", [])})
        e["job_names"] = sorted({x["job"] for x in e.get("jobs", [])})
        datasets[name] = e
    csd_files_missing_dsn = [cf["name"] for cf in csd.get("files", []) if not cf.get("dsname")]

    # Copybooks: programs, record layouts of files, symbolic maps, DCLGEN tables
    bms_names = {m["name"] for m in inv["bms"]["mapsets"] if m.get("name")}
    dcl_by_member = defaultdict(list)
    for t in inv["db2"].get("tables", []):
        if t.get("source") == "dclgen":
            dcl_by_member[base_name(t["file"])].append(t["name"])
    cpy = defaultdict(lambda: {"programs": set(), "contexts": set(), "files": []})
    for pid, p in programs.items():
        for c in p["facts"].get("copybooks", []):
            e = cpy[c["name"]]
            e["programs"].add(pid)
            if c.get("context"):
                e["contexts"].add(c["context"])
            if c.get("file_select"):
                sel = next((s for s in p["facts"].get("file_selects", []) if s["name"] == c["file_select"]), None)
                if sel:
                    e["files"].append({"program": pid, "select": sel["name"], "dd": sel["dd"],
                                       "organization": sel.get("organization"), "file": c["file"], "line": c["line"]})
    dd_dataset = defaultdict(set)
    for name, e in datasets.items():
        for pr in e.get("programs", []):
            for rc in pr.get("record_copybooks", []):
                dd_dataset[rc].add(name)
    copybooks = {}
    for name in sorted(cpy):
        e = cpy[name]
        copybooks[name] = {"programs": sorted(e["programs"]), "program_count": len(e["programs"]),
                           "contexts": sorted(e["contexts"]), "files": e["files"],
                           "datasets": sorted(dd_dataset.get(name, ())),
                           "in_export": name in copybook_files,
                           "bms_mapset": name in bms_names or (name[:-1] in bms_names if len(name) > 1 else False),
                           "dclgen_tables": dcl_by_member.get(name, [])}
        copybooks[name]["shared"] = len(e["programs"]) > 1 or bool(e["files"]) or bool(copybooks[name]["datasets"])

    # Transactions
    started_by = defaultdict(list)
    for pid, p in programs.items():
        for c in p["facts"].get("cics_transids", []):
            for tid in _cands(c):
                started_by[tid].append({"program": pid, "verb": c["verb"], "file": c["file"], "line": c["line"]})
    grouplist = defaultdict(set)
    for l in csd.get("lists", []):
        grouplist[l["group"]].add(l["list"])
    transactions = []
    for t in csd.get("transactions", []):
        p = programs.get(t.get("program") or "")
        maps = sorted({n for c in (p or {}).get("facts", {}).get("cics_maps", []) for n in _cands(c)}) if p else []
        files = sorted({n for c in (p or {}).get("facts", {}).get("cics_files", []) for n in _cands(c)}) if p else []
        transactions.append({"transid": t["transid"], "program": t.get("program"), "program_in_export": bool(p),
                             "group": t.get("group"), "lists": sorted(grouplist.get(t.get("group"), ())),
                             "mapsets": maps, "cics_files": files, "started_by": started_by.get(t["transid"], []),
                             "file": t["file"], "line": t["line"]})
    groups_not_in_list = sorted({x.get("group") for k in ("transactions", "programs", "mapsets", "files")
                                 for x in csd.get(k, []) if x.get("group")} - set(grouplist)) if grouplist else []

    # Mapsets
    referenced_maps = defaultdict(list)
    for pid, p in programs.items():
        for c in p["facts"].get("cics_maps", []):
            for n in _cands(c):
                referenced_maps[n].append(pid)
    csd_maps = {m["name"] for m in csd.get("mapsets", [])}
    mapsets = {
        "defined_in_bms": sorted(bms_names),
        "referenced_without_bms_source": sorted(n for n in set(referenced_maps) | csd_maps
                                                if n not in bms_names and "-" not in n),
        "bms_not_in_csd": sorted(bms_names - csd_maps) if csd_maps else [],
        "bms_never_referenced": sorted(n for n in bms_names if n not in referenced_maps),
        "users": {k: sorted(set(v)) for k, v in sorted(referenced_maps.items())},
    }

    # Db2
    used = defaultdict(list)
    for pid, p in programs.items():
        for t in p["facts"].get("sql_tables", []):
            used[t["name"]].append({"program": pid, "op": t.get("op"), "file": t["file"], "line": t["line"]})
    for j in inv["jobs"]:
        for s in j["steps"]:
            for st in [s] + s.get("expanded_steps", []):
                for t in st.get("control", {}).get("sql", {}).get("tables", []):
                    used[t["name"]].append({"job": j["job"], "step": st["step"], "file": t["file"], "line": t["line"]})
    defined = defaultdict(list)
    for t in inv["db2"].get("tables", []):
        defined[t["name"]].append({"source": t.get("source"), "file": t["file"], "line": t["line"]})
    for v in inv["db2"].get("views", []) + inv["db2"].get("aliases", []):
        defined[v["name"]].append({"source": "view/alias", "file": v["file"], "line": v["line"]})
    db2x = {
        "tables_used": {k: {"users": v[:30], "programs": sorted({x["program"] for x in v if "program" in x}),
                            "jobs": sorted({x["job"] for x in v if "job" in x}),
                            "ops": sorted({x["op"] for x in v if x.get("op")})} for k, v in sorted(used.items())},
        "used_not_defined": sorted(set(used) - set(defined)),
        "defined_not_used": sorted(k for k, v in defined.items() if k not in used),
        "ddl_without_dclgen": sorted({t["name"] for t in inv["db2"].get("tables", []) if t.get("source") == "ddl"} -
                                     {t["name"] for t in inv["db2"].get("tables", []) if t.get("source") == "dclgen"}),
    }

    # IMS
    psbs = {p["name"]: p for p in inv["ims"].get("psbs", [])}
    dbds = {d["name"]: d for d in inv["ims"].get("dbds", [])}
    prog_psb = defaultdict(list)
    for j in inv["jobs"]:
        for r in j.get("programs_run", []):
            if r.get("psb"):
                prog_psb[r["program"]].append({"psb": r["psb"], "via": "%s (job %s)" % (r["via"], j["job"]),
                                               "file": r["file"], "line": r["line"]})
    for a in inv["ims"].get("applications", []):
        if a.get("psb"):
            prog_psb[a["psb"]].append({"psb": a["psb"], "via": "IMS APPLCTN", "file": a["file"], "line": a["line"]})
    for pid, p in programs.items():
        if p["facts"].get("ims_dli") and pid in psbs and not prog_psb.get(pid):
            prog_psb[pid].append({"psb": pid, "via": "PSB name equals program name (convention)",
                                  "file": psbs[pid]["file"], "line": psbs[pid]["line"]})
    imsx = {
        "program_psb": {k: v for k, v in sorted(prog_psb.items())},
        "psb_dbds": {n: sorted({c["dbd"] for c in p["pcbs"] if c.get("dbd") and c["type"] in ("DB", "GSAM")})
                     for n, p in sorted(psbs.items())},
        "psbs_referenced_not_in_export": sorted({x["psb"] for v in prog_psb.values() for x in v} - set(psbs)),
        "dbds_referenced_not_in_export": sorted({c["dbd"] for p in psbs.values() for c in p["pcbs"]
                                                 if c.get("dbd") and c["type"] in ("DB", "GSAM")} - set(dbds)),
        "dli_programs_without_psb": sorted(pid for pid, p in programs.items()
                                           if p["facts"].get("ims_dli") and not prog_psb.get(pid)),
    }

    # Queues
    tdq = {q["name"]: q for q in csd.get("tdqueues", [])}
    tsm = [t.get("prefix") or "" for t in csd.get("tsmodels", [])]
    qusers = defaultdict(list)
    for pid, p in programs.items():
        for c in p["facts"].get("cics_queues", []):
            for n in _cands(c):
                qusers[(c["queue_type"], n)].append({"program": pid, "verb": c["verb"], "file": c["file"],
                                                     "line": c["line"]})
    mq_defs = {o["name"]: o for o in inv["mq"]["objects"] if o["type"].startswith("Q")}
    mq_users, qmgr_users, mq_runtime = defaultdict(list), defaultdict(list), []
    for pid, p in programs.items():
        for key, users in (("mq_queues", mq_users), ("mq_queue_managers", qmgr_users)):
            for c in p["facts"].get(key, []):
                use = {"program": pid, "file": c["file"], "line": c["line"]}
                for n in c.get("candidates") or ([] if c.get("dynamic") else [c["name"]]):
                    users[n.upper()].append(use)
                if c.get("dynamic"):
                    mq_runtime.append(dict(use, kind="queue" if key == "mq_queues" else "queue manager",
                                           data_name=c["data_name"], set_from=c["set_from"]))
    queues = {
        "cics": [{"type": t, "name": n, "users": u,
                  "defined": (n in tdq) if t == "TD" else any(pre and n.startswith(pre) for pre in tsm)}
                 for (t, n), u in sorted(qusers.items())],
        "td_defined_not_used": sorted(n for n in tdq if ("TD", n) not in qusers),
        "mq": [{"name": n, "users": u, "defined_in_mqsc": n in mq_defs} for n, u in sorted(mq_users.items())],
        "mq_defined_not_used": sorted(n for n in mq_defs if n not in mq_users),
        "mq_runtime": mq_runtime,
        "mq_queue_managers": [{"name": n, "users": u} for n, u in sorted(qmgr_users.items())],
    }

    # Scheduler
    jcl_jobs = {}
    for j in inv["jobs"]:
        if j["kind"] == "job":
            jcl_jobs[j["job"]] = j["file"]
            jcl_jobs.setdefault(base_name(j["file"]), j["file"])
    sj = inv["scheduler"]["jobs"]
    deps = []
    producers = defaultdict(list)
    for x in sj:
        for oc in x.get("out_conditions") or []:
            if oc.get("sign", "+") == "+" and oc.get("name"):
                producers[oc["name"]].append(x)
    for x in sj:
        for ic in x.get("in_conditions") or []:
            for prod in producers.get(ic.get("name"), []):
                deps.append({"from": prod["name"], "to": x["name"], "via": "condition " + ic["name"],
                             "file": x["file"], "line": x["line"]})
        for pr in x.get("predecessors") or []:
            deps.append({"from": pr["job"], "to": x["name"], "via": "predecessor", "file": x["file"], "line": pr["line"]})
        for tr in x.get("triggers") or []:
            deps.append({"from": x["name"], "to": tr["job"], "via": "trigger", "file": x["file"], "line": tr["line"]})
    scheduled_names = {x["name"] for x in sj} | {x.get("member") for x in sj if x.get("member")}
    schedx = {
        "scheduled_jobs": len(sj),
        "dependencies": deps,
        "scheduled_without_jcl": sorted({x.get("member") or x["name"] for x in sj
                                         if (x.get("member") or x["name"]) not in jcl_jobs and x["name"] not in jcl_jobs}),
        "jcl_jobs_not_scheduled": sorted({j["job"] for j in inv["jobs"] if j["kind"] == "job"
                                          and j["job"] not in scheduled_names
                                          and base_name(j["file"]) not in scheduled_names}) if sj else [],
    }

    procs_missing = sorted({s["proc"] for j in inv["jobs"] for s in j["steps"]
                            if s.get("proc") and s.get("proc_found") is False})

    return {
        "programs_missing": missing,
        "programs_unreferenced": no_inbound,
        "programs_not_reachable_from_entry_points": sorted(set(programs) - reachable) if entry else [],
        "entry_points": sorted(e for e in entry if e in programs),
        "unresolved_dynamic_targets": [{"program": a, "data_name": b} for a, b in dynamic_unresolved],
        "procs_missing": procs_missing,
        "transactions": transactions,
        "csd_groups_not_in_any_list": groups_not_in_list,
        "csd_files_without_dsname": csd_files_missing_dsn,
        "mapsets": mapsets,
        "datasets": datasets,
        "copybooks": copybooks,
        "db2": db2x,
        "ims": imsx,
        "queues": queues,
        "scheduler": schedx,
    }


# ---------------------------------------------------------------------------
# Summary and report

def summarize(inv, coverage):
    programs = inv["programs"]
    copybook_names = {base_name(m["file"]) for m in inv["members"]
                      if m["kind"] in ("copybook", "pli_include", "assembler_macro", "db2_dclgen")}
    program_ids = {p["program_id"] for p in programs}
    bms_maps = {m["name"] for m in inv["bms"]["mapsets"] if m.get("name")}
    unresolved, system_refs, dynamic_refs, generated = Counter(), Counter(), Counter(), Counter()
    for p in programs:
        for c in p["facts"].get("copybooks", []):
            if c["name"] in copybook_names:
                continue
            if c["name"] in bms_maps:
                generated["copybook:" + c["name"]] += 1
                continue
            if c["name"].startswith(lp.SYSTEM_PREFIXES):
                system_refs["copybook:" + c["name"]] += 1
            else:
                unresolved["copybook:" + c["name"]] += 1
        for c in p["facts"].get("calls", []) + p["facts"].get("cics_programs", []):
            if c["name"] in program_ids:
                continue
            if lp.is_system_program(c["name"]):
                system_refs["program:" + c["name"]] += 1
            elif c.get("data_name") and not c.get("resolved_from"):
                dynamic_refs["program:" + c["name"]] += 1
            elif "-" in c["name"]:
                dynamic_refs["program:" + c["name"]] += 1
            else:
                unresolved["program:" + c["name"]] += 1
        for c in p["facts"].get("dynamic_calls", []):
            if not c.get("resolved_from"):
                dynamic_refs["program:" + c["name"]] += 1
    loc_by_lang = Counter()
    for p in programs:
        loc_by_lang[p["language"]] += p["loc"]
    x = inv["xref"]
    csd = inv["cics"]["csd"]
    steps = [s for j in inv["jobs"] for s in j["steps"]]
    util = Counter(s.get("utility") or ("proc" if s.get("proc") else "application") for s in steps)
    return {
        "members_by_kind": dict(sorted(Counter(m["kind"] for m in inv["members"]).items())),
        "artifact_coverage": {k: v for k, v in sorted(coverage.items())},
        "programs": len(programs),
        "programs_batch": sum(1 for p in programs if p["runtime"] == "batch"),
        "programs_online": sum(1 for p in programs if p["runtime"] == "online"),
        "code_loc_by_language": dict(loc_by_lang),
        "jobs": len(inv["jobs"]),
        "jcl_jobs": sum(1 for j in inv["jobs"] if j["kind"] == "job"),
        "jcl_procs": sum(1 for j in inv["jobs"] if j["kind"] != "job") + sum(len(j["procs"]) for j in inv["jobs"]),
        "jcl_steps": len(steps),
        "jcl_steps_by_type": dict(sorted(util.items())),
        "cics_transactions": len(csd.get("transactions", [])),
        "cics_csd_programs": len(csd.get("programs", [])),
        "cics_csd_files": len(csd.get("files", [])),
        "cics_tdqueues": len(csd.get("tdqueues", [])),
        "bms_mapsets": len(inv["bms"]["mapsets"]),
        "bms_maps": sum(len(m["maps"]) for m in inv["bms"]["mapsets"]),
        "bms_fields": sum(len(mp["fields"]) for m in inv["bms"]["mapsets"] for mp in m["maps"]),
        "vsam_clusters": len({c["name"] for c in inv["vsam"].get("clusters", [])}),
        "vsam_alternate_indexes": len({c["name"] for c in inv["vsam"].get("alternate_indexes", [])}),
        "gdg_bases": len({c["name"] for c in inv["vsam"].get("gdgs", [])}),
        "datasets": len(x["datasets"]),
        "db2_tables_defined": len({t["name"] for t in inv["db2"].get("tables", [])}),
        "sql_tables": sorted(x["db2"]["tables_used"]),
        "ims_dbds": len(inv["ims"].get("dbds", [])),
        "ims_psbs": len(inv["ims"].get("psbs", [])),
        "uses_ims": sorted({p["program_id"] for p in programs if p["facts"].get("ims_dli")}),
        "uses_mq": sorted({p["program_id"] for p in programs if p["facts"].get("mq_calls")}),
        "mq_objects_defined": len(inv["mq"]["objects"]),
        "mq_queue_names_in_programs": len(x["queues"]["mq"]),
        "scheduled_jobs": len(inv["scheduler"]["jobs"]),
        "scheduler_dependencies": len(x["scheduler"]["dependencies"]),
        "build_options": len(inv["build_options"]),
        "programs_missing": len(x["programs_missing"]),
        "programs_unreferenced": len(x["programs_unreferenced"]),
        "shared_copybooks": sum(1 for c in x["copybooks"].values() if c["shared"]),
        "parse_gaps": len(inv["parse_gaps"]),
        "unresolved_references": dict(sorted(unresolved.items())),
        "system_references": dict(sorted(system_refs.items())),
        "dynamic_references": dict(sorted(dynamic_refs.items())),
        "generated_references": dict(sorted(generated.items())),
    }


def _cite(f):
    return "`%s:%s`" % (f["file"], f["line"])


def render_report(inv):
    s, x = inv["summary"], inv["xref"]
    r = ["# Inventory report", "", "Source root: `%s` (schema `%s`). Generated by `tools/inventory.py`; facts only, "
         "every row cites a physical `file:line`." % (inv["source_root"], inv["schema"]), "",
         "| Metric | Value |", "|---|---|"]
    r += ["| Programs | %d (%d batch, %d online) |" % (s["programs"], s["programs_batch"], s["programs_online"]),
          "| Code LOC by language | %s |" % ", ".join("%s: %s" % kv for kv in s["code_loc_by_language"].items()),
          "| JCL members / jobs / PROCs / steps | %d / %d / %d / %d |" % (s["jobs"], s["jcl_jobs"], s["jcl_procs"],
                                                                         s["jcl_steps"]),
          "| CICS transactions (CSD) | %d |" % s["cics_transactions"],
          "| CSD programs / files / TD queues | %d / %d / %d |" % (s["cics_csd_programs"], s["cics_csd_files"],
                                                                   s["cics_tdqueues"]),
          "| BMS mapsets / maps / fields | %d / %d / %d |" % (s["bms_mapsets"], s["bms_maps"], s["bms_fields"]),
          "| VSAM clusters / AIX / GDG bases | %d / %d / %d |" % (s["vsam_clusters"], s["vsam_alternate_indexes"],
                                                                  s["gdg_bases"]),
          "| Datasets cross-referenced | %d |" % s["datasets"],
          "| Db2 tables defined (DDL/DCLGEN) / used in SQL | %d / %d |" % (s["db2_tables_defined"],
                                                                         len(s["sql_tables"])),
          "| IMS DBDs / PSBs / programs using DL/I | %d / %d / %d |" % (s["ims_dbds"], s["ims_psbs"],
                                                                        len(s["uses_ims"])),
          "| MQ objects defined / queue names in programs / programs using MQ | %d / %d / %d |" % (
              s["mq_objects_defined"], s["mq_queue_names_in_programs"], len(s["uses_mq"])),
          "| Scheduled jobs / dependencies | %d / %d |" % (s["scheduled_jobs"], s["scheduler_dependencies"]),
          "| Compiler / link / bind / runtime option sets | %d |" % s["build_options"],
          "| Programs referenced but missing from export | %d |" % s["programs_missing"],
          "| Programs with no inbound reference | %d |" % s["programs_unreferenced"],
          "| Unresolved copybook/program references | %d |" % len(s["unresolved_references"]),
          "| Dynamic call/XCTL targets (resolved at run time) | %d |" % len(s["dynamic_references"]),
          "| Members the tool could not fully parse | %d |" % s["parse_gaps"],
          "| Products detected / below deep support | %d / %d |" % (s["technology_products"], s["technology_gaps"]),
          ""]
    r += tech_detect.render(inv["technology_profile"]) + [""]
    r += ["## Members and parse coverage", "", "| Kind | Members | Parsed (>=1 fact) | Facts |", "|---|---|---|---|"]
    r += ["| %s | %d | %d | %d |" % (k, v["members"], v["parsed"], v["facts"])
          for k, v in s["artifact_coverage"].items()]
    if inv["parse_gaps"]:
        r += ["", "## Parse gaps (explain each in FINDINGS.md)", ""]
        r += ["- `%s` (%s): %s" % (g["file"], g["kind"], g["reason"]) for g in inv["parse_gaps"]]
    unknown = [m for m in inv["members"] if m["kind"] == "unknown"]
    if unknown:
        r += ["", "## Unclassified members (open and classify each in FINDINGS.md)", ""]
        hint = tech_detect.products_by_file(inv["technology_profile"])
        r += ["- `%s` (%d lines)%s" % (m["file"], m.get("lines", 0), "; technology profile: " +
                                        ", ".join(hint[m["file"]]) if hint.get(m["file"]) else "") for m in unknown]
    r += ["", "## Programs (largest first)", "",
          "| Program | Lang | Runtime | LOC | Copybooks (distinct) | Calls | CICS LINK/XCTL | SQL tables | Files | Flags |",
          "|---|---|---|---|---|---|---|---|---|---|"]
    for p in sorted(inv["programs"], key=lambda q: -q["loc"]):
        f = p["facts"]
        fl = ", ".join("%s=%s" % kv for kv in p["complexity_flags"].items())
        r.append("| %s | %s | %s | %d | %d | %d | %d | %d | %d | %s |" % (
            p["program_id"], p["language"], p["runtime"], p["loc"], len({c["name"] for c in f.get("copybooks", [])}),
            len({c["name"] for c in f.get("calls", [])}), len({c["name"] for c in f.get("cics_programs", [])}),
            len({c["name"] for c in f.get("sql_tables", [])}), len(f.get("file_selects", [])), fl))
    if x["programs_missing"]:
        r += ["", "## Programs referenced but missing from the export", "", "| Program | Referenced by |", "|---|---|"]
        for mp in x["programs_missing"]:
            refs = "; ".join("%s %s %s" % (q["via"], q["from"] or "", _cite(q)) for q in mp["references"][:4])
            r.append("| %s | %s%s |" % (mp["name"], refs, " (+%d more)" % (mp["reference_count"] - 4)
                                        if mp["reference_count"] > 4 else ""))
    if x["programs_unreferenced"]:
        r += ["", "## Programs with no inbound reference (no transaction, job step, CALL, LINK/XCTL or trigger)", ""]
        progs = {p["program_id"]: p for p in inv["programs"]}
        r += ["- %s (`%s`)" % (n, progs[n]["file"]) for n in x["programs_unreferenced"]]
    if x["unresolved_dynamic_targets"]:
        r += ["", "## Dynamic targets with no literal found", ""]
        r += ["- %s: `%s`" % (d["program"], d["data_name"]) for d in x["unresolved_dynamic_targets"]]
    if x["transactions"]:
        r += ["", "## CICS transactions", "", "| Transid | Program | In export | Mapsets | CICS files | Source |",
              "|---|---|---|---|---|---|"]
        for t in x["transactions"]:
            r.append("| %s | %s | %s | %s | %s | %s |" % (t["transid"], t["program"], "yes" if t["program_in_export"]
                                                         else "**no**", ", ".join(t["mapsets"]),
                                                         ", ".join(t["cics_files"]), _cite(t)))
    if inv["bms"]["mapsets"]:
        r += ["", "## BMS mapsets", "", "| Mapset | Maps | Input fields | Output fields | Literals | Source |",
              "|---|---|---|---|---|---|"]
        for m in inv["bms"]["mapsets"]:
            fields = [f for mp in m["maps"] for f in mp["fields"]]
            r.append("| %s | %s | %d | %d | %d | %s |" % (m["name"], ", ".join(mp["name"] or "?" for mp in m["maps"]),
                                                         sum(1 for f in fields if f["role"] == "input"),
                                                         sum(1 for f in fields if f["role"] == "output"),
                                                         sum(1 for f in fields if f["role"] == "literal"), _cite(m)))
    jobs = [j for j in inv["jobs"] if j["kind"] == "job"]
    if jobs:
        r += ["", "## Batch jobs", "", "| Job | Steps | Application programs run | Utilities | COND/IF | Source |",
              "|---|---|---|---|---|---|"]
        for j in jobs:
            utils = sorted({st.get("utility") for st0 in j["steps"] for st in [st0] + st0.get("expanded_steps", [])
                            if st.get("utility")})
            rc = sum(1 for st0 in j["steps"] for st in [st0] + st0.get("expanded_steps", [])
                     if st.get("cond") or st.get("if"))
            r.append("| %s | %d | %s | %s | %d | `%s:%s` |" % (j["job"], len(j["steps"]),
                                                              ", ".join(sorted({p["program"] for p in j["programs_run"]})),
                                                              ", ".join(utils), rc, j["file"], j["line"]))
    vs = inv["vsam"]
    if vs.get("clusters") or vs.get("alternate_indexes") or vs.get("gdgs"):
        r += ["", "## VSAM and GDG definitions", "", "| Name | Type | Keys (len,off) | Record size (avg,max) | Related | Source |",
              "|---|---|---|---|---|---|"]
        for c in vs.get("clusters", []):
            k, rs = c.get("keys") or {}, c.get("recordsize") or {}
            r.append("| %s | %s | %s | %s | | %s |" % (c["name"], c.get("organization") or "cluster",
                                                      "%s,%s" % (k.get("length"), k.get("offset")) if k else "",
                                                      "%s,%s" % (rs.get("average"), rs.get("maximum")) if rs else "",
                                                      _cite(c)))
        for c in vs.get("alternate_indexes", []):
            k = c.get("keys") or {}
            r.append("| %s | AIX%s | %s | | relates %s | %s |" % (c["name"], " unique" if c.get("unique") else "",
                                                                  "%s,%s" % (k.get("length"), k.get("offset")) if k else "",
                                                                  c.get("relate"), _cite(c)))
        for c in vs.get("paths", []):
            r.append("| %s | PATH | | | entry %s | %s |" % (c["name"], c.get("pathentry"), _cite(c)))
        for c in vs.get("gdgs", []):
            r.append("| %s | GDG | | | limit %s | %s |" % (c["name"], c.get("limit"), _cite(c)))
    linked = {k: v for k, v in x["datasets"].items() if v.get("program_names")}
    if linked:
        r += ["", "## Datasets linking jobs and programs", "", "| Dataset | Programs | Jobs | Defined by |", "|---|---|---|---|"]
        for k, v in linked.items():
            r.append("| %s | %s | %s | %s |" % (k, ", ".join(v["program_names"]), ", ".join(v["job_names"]),
                                                ", ".join("%s %s" % (d["type"], _cite(d)) for d in v.get("definitions", [])[:2])))
    db = inv["db2"]
    if db.get("tables") or s["sql_tables"]:
        r += ["", "## Db2 tables", "", "| Table | Columns | Primary key | Source | Used by |", "|---|---|---|---|---|"]
        seen = set()
        for t in db.get("tables", []):
            tu = x["db2"]["tables_used"].get(t["name"], {})
            used = tu.get("programs", []) + ["job " + j for j in tu.get("jobs", [])]
            r.append("| %s | %d | %s | %s %s | %s |" % (t["name"], len(t["columns"]), ",".join(t.get("primary_key") or []),
                                                      t.get("source"), _cite(t), ", ".join(used)))
            seen.add(t["name"])
        for t in x["db2"]["used_not_defined"]:
            r.append("| %s | ? | ? | **no DDL or DCLGEN in export** | %s |" % (
                t, ", ".join(x["db2"]["tables_used"][t]["programs"])))
    im = inv["ims"]
    if im.get("dbds") or im.get("psbs"):
        r += ["", "## IMS", ""]
        for d in im.get("dbds", []):
            r.append("- DBD %s (%s): segments %s %s" % (d["name"], d.get("access"),
                                                        " > ".join("%s(%s)" % (sg["name"], sg.get("parent") or "root")
                                                                   for sg in d["segments"]), _cite(d)))
        for p in im.get("psbs", []):
            r.append("- PSB %s: %s %s" % (p["name"], ", ".join("%s %s PROCOPT=%s" % (c["type"], c.get("dbd") or
                                                                                      c.get("lterm") or "", c.get("procopt"))
                                                               for c in p["pcbs"]), _cite(p)))
        for k, v in x["ims"]["program_psb"].items():
            r.append("- program %s uses PSB %s (%s)" % (k, ", ".join(sorted({q["psb"] for q in v})), v[0]["via"]))
    q = x["queues"]
    if q["cics"] or q["mq"] or inv["mq"]["objects"] or q["mq_runtime"] or q["mq_queue_managers"]:
        r += ["", "## Queues", "", "| Queue | Type | Programs | Defined |", "|---|---|---|---|"]
        for c in q["cics"]:
            r.append("| %s | CICS %s | %s | %s |" % (c["name"], c["type"], ", ".join(sorted({u["program"] for u in c["users"]})),
                                                    "yes" if c["defined"] else "no"))
        for c in q["mq"]:
            r.append("| %s | MQ | %s | %s |" % (c["name"], ", ".join(sorted({u["program"] for u in c["users"]})),
                                               "yes" if c["defined_in_mqsc"] else "no"))
        for o in inv["mq"]["objects"]:
            if o["name"] not in {c["name"] for c in q["mq"]}:
                r.append("| %s | MQ %s | | %s |" % (o["name"], o["type"], _cite(o)))
        for c in q["mq_queue_managers"]:
            r.append("| %s | MQ queue manager | %s | n/a |" % (c["name"], ", ".join(sorted({u["program"] for u in c["users"]}))))
        if q["mq_runtime"]:
            r += ["", "MQ names set at run time (data-names, not queue names; the value comes from outside the program):"]
            for d in q["mq_runtime"]:
                srcs = ", ".join("`%s`%s" % (n, " (trigger message)" if n.startswith("MQTM") else
                                             " (reply-to queue of a received message)" if "REPLYTOQ" in n else
                                             " (not assigned in the program)" if n == d["data_name"] else "")
                                 for n in d["set_from"])
                r.append("- %s `%s` (%s) from %s %s" % (d["program"], d["data_name"], d["kind"], srcs, _cite(d)))
    sc = inv["scheduler"]["jobs"]
    if sc:
        r += ["", "## Scheduler", "", "| Job | Scheduler | Schedule | Depends on | Source |", "|---|---|---|---|---|"]
        preds = defaultdict(set)
        for d in x["scheduler"]["dependencies"]:
            preds[d["to"]].add(d["from"])
        for j in sc:
            r.append("| %s | %s | %s | %s | %s |" % (j["name"], j["scheduler"],
                                                    json.dumps(j.get("schedule"))[:60] if j.get("schedule") else "",
                                                    ", ".join(sorted(preds.get(j["name"], ()))), _cite(j)))
        if x["scheduler"]["scheduled_without_jcl"]:
            r.append("")
            r.append("Scheduled but no JCL in export: %s" % ", ".join(x["scheduler"]["scheduled_without_jcl"]))
        if x["scheduler"]["jcl_jobs_not_scheduled"]:
            r.append("")
            r.append("JCL jobs not in any schedule: %s" % ", ".join(x["scheduler"]["jcl_jobs_not_scheduled"]))
    shared = {k: v for k, v in x["copybooks"].items() if v["shared"]}
    if shared:
        r += ["", "## Shared copybooks (contracts)", "", "| Copybook | Programs | Record layout of files | Datasets | Notes |",
              "|---|---|---|---|---|"]
        for k, v in sorted(shared.items(), key=lambda kv: -kv[1]["program_count"]):
            notes = []
            if v["bms_mapset"]:
                notes.append("BMS symbolic map")
            if v["dclgen_tables"]:
                notes.append("DCLGEN " + ",".join(v["dclgen_tables"]))
            if not v["in_export"]:
                notes.append("not in export")
            r.append("| %s | %d | %s | %s | %s |" % (k, v["program_count"],
                                                    ", ".join(sorted({"%s.%s" % (f["program"], f["select"]) for f in v["files"]})),
                                                    ", ".join(v["datasets"]), "; ".join(notes)))
    if inv["build_options"]:
        r += ["", "## Compiler, link, bind and runtime options", "", "| Kind | Program / step | Options | Source |",
              "|---|---|---|---|"]
        for o in inv["build_options"]:
            opts = o.get("options") or o.get("runtime_options") or ""
            if o.get("linkedit"):
                opts = (opts + " " + " ".join("%s %s" % (le["statement"], le["value"]) for le in o["linkedit"])).strip()
            if o["kind"] == "db2-bind":
                opts = " ".join("%s=%s" % (k.upper(), v) for k, v in
                                (("plan", o.get("plan")), ("package", o.get("package")),
                                 ("member", ",".join(o.get("members") or []))) if v)
            if o.get("job"):
                who = "%s.%s" % (o["job"], o["step"])
                if o.get("program") and not lp.is_system_program(o["program"]):
                    who += " (%s)" % o["program"]
            else:
                who = o.get("program") or ""
            r.append("| %s | %s | %s | %s |" % (o["kind"], who, str(opts).replace("|", "/")[:80], _cite(o)))
    if s["unresolved_references"]:
        r += ["", "## Unresolved references (ask the owning team for these members)", ""]
        r += ["- `%s` (%d refs)" % kv for kv in s["unresolved_references"].items()]
    if inv["referenced_members_missing"]:
        r += ["", "## Control-card members referenced by JCL but not in the export", ""]
        r += ["- `%s` (DD %s)" % (m["member"], m["dd"]) for m in inv["referenced_members_missing"]]
    return "\n".join(r) + "\n"


if __name__ == "__main__":
    sys.exit(main())
