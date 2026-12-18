#!/usr/bin/env python3
"""Parsers for the mainframe artifacts that hold application behaviour outside
program source.

Covers CICS CSD (DFHCSDUP input), BMS maps, JCL (jobs, PROCs, symbolic
parameters, DD/DISP, COND and IF/THEN/ELSE, utility control cards), IDCAMS,
LISTCAT listings, Db2 DDL and DCLGEN, IMS DBD/PSB and stage-1 APPLCTN/TRANSACT,
MQSC, scheduler exports (Control-M XML/JSON, CA-7 text) and Assembler.

Stdlib only and deterministic. Every parser takes the member's physical lines
and its path relative to the source root, and returns plain dicts. Every fact
carries `file` and `line` (physical, 1-based). inventory.py imports this module;
it is not meant to be run on its own.
"""
import copy
import json
import os
import re
import xml.etree.ElementTree as ET
from collections import defaultdict

NAME = r"[A-Z0-9#@$][A-Z0-9#@$-]*"

# ---------------------------------------------------------------------------
# Programs that ship with z/OS, its middleware, or common vendor tooling. A JCL
# step that runs one of these is a utility step, not application code.
UTILITIES = {
    "IDCAMS": "vsam", "IEBGENER": "copy", "ICEGENER": "copy", "IEBCOPY": "copy", "IEBUPDTE": "copy",
    "IEBCOMPR": "compare", "IEBPTPCH": "print", "IEBEDIT": "jcl-edit", "IEHLIST": "list", "IEHPROGM": "catalog",
    "IEFBR14": "allocate", "SORT": "sort", "ICEMAN": "sort", "DFSORT": "sort", "SYNCSORT": "sort",
    "ICETOOL": "sort", "SYNCTOOL": "sort", "IKJEFT01": "tso", "IKJEFT1A": "tso", "IKJEFT1B": "tso",
    "IRXJCL": "rexx", "BPXBATCH": "unix", "DFSRRC00": "ims", "DSNUTILB": "db2-utility",
    "DSNTIAUL": "db2-unload", "DSNTEP2": "db2-sql", "DSNTEP4": "db2-sql", "DSNTIAD": "db2-sql",
    "DSNHPC": "db2-precompile", "DSNHPSM": "db2-precompile", "IGYCRCTL": "compile-cobol",
    "IBMZPLI": "compile-pli", "IEL1AA": "compile-pli", "ASMA90": "assemble", "IEV90": "assemble",
    "IEWL": "link", "HEWL": "link", "IEWBLINK": "link", "HEWLH096": "link", "IEWLDRGO": "link",
    "DFHECP1$": "cics-translate", "DFHEAP1$": "cics-translate", "DFHEPP1$": "cics-translate",
    "DFHCSDUP": "cics-csd", "CSQUTIL": "mq-utility", "ADRDSSU": "backup", "FTP": "transfer",
    "IEBDG": "test-data", "AMASPZAP": "zap", "IKJEFT": "tso", "EZACFSM1": "tcpip", "SDSF": "sdsf",
}
SYSTEM_PREFIXES = ("DFH", "CMQ", "CEE", "CBLTDLI", "AIBTDLI", "PLITDLI", "AERTDLI", "MQ", "DSN", "IGZ",
                   "ILBO", "SQLCA", "SQLDA", "DFS", "IKJ", "IEF", "IEB", "IEH", "IEW", "ICE", "IGY", "ASMA",
                   "CSQ", "IRX", "HEWL", "BPX", "IDC", "EQA", "CEL")


def is_system_program(name):
    n = (name or "").upper()
    return n in UTILITIES or n.startswith(SYSTEM_PREFIXES)


# ---------------------------------------------------------------------------
# Low-level helpers shared by the parsers.

def strip_eol(s):
    return s.rstrip("\r\n")


def split_top(s, sep=","):
    """Split on `sep` outside parentheses and quotes."""
    out, cur, depth, q = [], [], 0, None
    for ch in s:
        if q:
            cur.append(ch)
            if ch == q:
                q = None
            continue
        if ch in "'\"":
            q = ch
        elif ch == "(":
            depth += 1
        elif ch == ")":
            depth -= 1
        if ch == sep and depth == 0:
            out.append("".join(cur).strip())
            cur = []
        else:
            cur.append(ch)
    tail = "".join(cur).strip()
    if tail or out:
        out.append(tail)
    return out


def matching_paren(s, i):
    depth, q = 0, None
    for j in range(i, len(s)):
        ch = s[j]
        if q:
            if ch == q:
                q = None
            continue
        if ch in "'\"":
            q = ch
        elif ch == "(":
            depth += 1
        elif ch == ")":
            depth -= 1
            if depth == 0:
                return j
    return -1


def unquote(v):
    v = (v or "").strip()
    if len(v) >= 2 and v[0] == v[-1] and v[0] in "'\"":
        return v[1:-1].replace(v[0] * 2, v[0])
    return v


def unparen(v):
    """'(A,B)' -> ['A', 'B']; 'A' -> ['A']."""
    v = (v or "").strip()
    if v.startswith("(") and matching_paren(v, 0) == len(v) - 1:
        return split_top(v[1:-1])
    return [v] if v else []


def keyword_params(ops):
    """Split JCL/macro operands into (positional list, KEY -> value dict)."""
    pos, kw = [], {}
    for o in ops:
        m = re.match(r"^([A-Z0-9#@$.]+)\s*=(.*)$", o, re.S | re.I)
        if m and not o.startswith(("'", "(", '"')):
            kw[m.group(1).upper()] = m.group(2).strip()
        else:
            pos.append(o)
    return pos, kw


_SEP = re.compile(r"[\s,;]*")
_WORD = re.compile(r"[^\s,;()'\"]+")
_OPEN = re.compile(r"\s*\(")


def paren_keywords(text):
    """Parse `KEY(value) FLAG KEY2 (v)` into [(KEY or None, value or None, offset)].

    Used for CSD, IDCAMS, MQSC, TSO commands and EXEC CICS/DLI options. Anonymous
    groups and quoted literals come back with KEY None.
    """
    out, i, n = [], 0, len(text)
    while i < n:
        i = _SEP.match(text, i).end()
        if i >= n:
            break
        ch = text[i]
        if ch == "(":
            j = matching_paren(text, i)
            j = n if j < 0 else j
            out.append((None, text[i + 1:j], i))
            i = j + 1
            continue
        if ch in "'\"":
            j = i + 1
            while j < n:
                if text[j] == ch:
                    if j + 1 < n and text[j + 1] == ch:
                        j += 2
                        continue
                    break
                j += 1
            out.append((None, text[i:j + 1], i))
            i = j + 1
            continue
        if ch == ")":
            i += 1
            continue
        m = _WORD.match(text, i)
        key, start = m.group(0), i
        i = m.end()
        k = _OPEN.match(text, i)
        if k:
            j = matching_paren(text, k.end() - 1)
            j = n if j < 0 else j
            out.append((key.upper(), text[k.end():j], start))
            i = j + 1
        else:
            out.append((key.upper(), None, start))
    return out


def take_operands(s, inq=None):
    """Take an operand field: stop at the first blank outside quotes.

    Returns (text, open_quote_char_or_None)."""
    out = []
    for ch in s:
        if inq:
            out.append(ch)
            if ch == inq:
                inq = None
            continue
        if ch == " ":
            break
        if ch in "'":
            inq = ch
        out.append(ch)
    return "".join(out), inq


class LineMap:
    """Maps character offsets in a joined text back to physical line numbers."""

    def __init__(self):
        self.parts, self.starts, self.lines, self.size = [], [], [], 0

    def add(self, lineno, text):
        self.starts.append(self.size)
        self.lines.append(lineno)
        self.parts.append(text)
        self.size += len(text) + 1

    def text(self):
        return "\n".join(self.parts)

    def line_at(self, pos):
        lo, hi = 0, len(self.starts) - 1
        while lo < hi:
            mid = (lo + hi + 1) // 2
            if self.starts[mid] <= pos:
                lo = mid
            else:
                hi = mid - 1
        return self.lines[lo] if self.lines else 1


def fact(rel, line, **kw):
    d = dict(kw)
    d["file"] = rel
    d["line"] = line
    return d


def to_int(v):
    try:
        return int(str(v).strip())
    except (TypeError, ValueError):
        return None


# ---------------------------------------------------------------------------
# Assembler-format statements (BMS, IMS DBD/PSB/gen, HLASM): label in column 1,
# operation, operands, remarks; a non-blank column 72 continues the statement
# on the next line from column 16; columns 73-80 are sequence numbers.

def asm_statements(lines):
    stmts, i, n = [], 0, len(lines)
    while i < n:
        raw = strip_eol(lines[i]).expandtabs(8)
        start = i + 1
        if not raw.strip() or raw.startswith("*") or raw.startswith(".*"):
            i += 1
            continue
        pieces = [raw[:71]]
        cont = len(raw) > 71 and raw[71] != " "
        while cont and i + 1 < n:
            i += 1
            nxt = strip_eol(lines[i]).expandtabs(8)
            pieces.append(nxt[15:71])
            cont = len(nxt) > 71 and nxt[71] != " "
        i += 1
        first = pieces[0]
        label = None
        if first[:1] not in (" ", ""):
            label, _, rest = first.partition(" ")
        else:
            rest = first
        rest = rest.lstrip()
        op, _, rest = rest.partition(" ")
        rest = rest.lstrip()
        ops, inq = "", None
        for idx, piece in enumerate([rest] + pieces[1:]):
            if idx and not inq:
                piece = piece.lstrip()
            took, inq = take_operands(piece, inq)
            ops += took
            if not inq and took and not took.endswith(","):
                break
        stmts.append({"label": label.upper() if label else None, "op": op.upper(), "operands": ops,
                      "line": start, "end_line": i})
    return stmts


def asm_kw(stmt):
    return keyword_params(split_top(stmt["operands"]))


# ---------------------------------------------------------------------------
# CICS CSD (DFHCSDUP commands).

CSD_VERBS = {"DEFINE", "DEF", "ADD", "ALTER", "DELETE", "APPEND", "COPY", "REMOVE", "USERDEFINE", "LIST",
             "CHECK", "SERVICE", "UPGRADE", "VERIFY", "SCAN", "MIGRATE", "EXTRACT", "INITIALIZE", "LOCK",
             "UNLOCK", "PROCESS", "RENAME"}
CSD_TYPES = {
    "TRANSACTION": "TRANSACTION", "TRANS": "TRANSACTION", "TRAN": "TRANSACTION",
    "PROGRAM": "PROGRAM", "PROG": "PROGRAM", "PGM": "PROGRAM", "MAPSET": "MAPSET", "FILE": "FILE",
    "TDQUEUE": "TDQUEUE", "TDQ": "TDQUEUE", "TSMODEL": "TSMODEL", "DB2ENTRY": "DB2ENTRY",
    "DB2TRAN": "DB2TRAN", "DB2CONN": "DB2CONN", "LIBRARY": "LIBRARY", "MQCONN": "MQCONN",
    "MQMONITOR": "MQMONITOR", "URIMAP": "URIMAP", "WEBSERVICE": "WEBSERVICE", "PIPELINE": "PIPELINE",
    "TCPIPSERVICE": "TCPIPSERVICE", "PARTITIONSET": "PARTITIONSET", "PROFILE": "PROFILE",
    "TERMINAL": "TERMINAL", "TYPETERM": "TYPETERM", "CONNECTION": "CONNECTION", "SESSIONS": "SESSIONS",
    "ENQMODEL": "ENQMODEL", "DOCTEMPLATE": "DOCTEMPLATE", "JVMSERVER": "JVMSERVER", "BUNDLE": "BUNDLE",
    "LSRPOOL": "LSRPOOL", "JOURNALMODEL": "JOURNALMODEL", "REQUESTMODEL": "REQUESTMODEL",
}
CSD_ATTRS = {
    "TRANSACTION": ["PROGRAM", "GROUP", "DESCRIPTION", "TWASIZE", "PROFILE", "STATUS", "TASKDATALOC",
                    "TASKDATAKEY", "REMOTESYSTEM", "REMOTENAME", "PRIORITY", "TRANCLASS"],
    "PROGRAM": ["GROUP", "DESCRIPTION", "LANGUAGE", "EXECKEY", "DATALOCATION", "CONCURRENCY", "REMOTESYSTEM",
                "REMOTENAME", "STATUS", "RESIDENT", "JVM", "JVMCLASS"],
    "MAPSET": ["GROUP", "DESCRIPTION", "RESIDENT", "STATUS"],
    "FILE": ["GROUP", "DESCRIPTION", "DSNAME", "RECORDFORMAT", "KEYLENGTH", "RECORDSIZE", "ADD", "BROWSE",
             "DELETE", "READ", "UPDATE", "LSRPOOLID", "LSRPOOLNUM", "STRINGS", "OPENTIME", "DISPOSITION",
             "REMOTESYSTEM", "REMOTENAME", "TABLE", "RLSACCESS", "STATUS", "RECOVERY"],
    "TDQUEUE": ["GROUP", "DESCRIPTION", "TYPE", "DDNAME", "DSNAME", "TRANSID", "TRIGGERLEVEL", "INDIRECTNAME",
                "FACILITY", "RECORDSIZE", "RECORDFORMAT", "TYPEFILE", "USERID", "RECOVSTATUS"],
    "TSMODEL": ["GROUP", "DESCRIPTION", "PREFIX", "LOCATION", "POOLNAME", "RECOVERY", "SECURITY", "EXPIRYINT"],
    "DB2ENTRY": ["GROUP", "DESCRIPTION", "PLAN", "PLANEXITNAME", "TRANSID", "AUTHTYPE", "THREADLIMIT"],
    "DB2TRAN": ["GROUP", "DESCRIPTION", "ENTRY", "TRANSID"],
    "DB2CONN": ["GROUP", "DESCRIPTION", "DB2ID", "DB2GROUPID"],
    "LIBRARY": ["GROUP", "DESCRIPTION", "RANKING", "CRITICAL"] + ["DSNAME%02d" % k for k in range(1, 17)],
    "MQCONN": ["GROUP", "DESCRIPTION", "MQNAME", "INITQNAME", "RESYNCMEMBER"],
    "URIMAP": ["GROUP", "DESCRIPTION", "USAGE", "SCHEME", "HOST", "PATH", "PROGRAM", "PIPELINE", "WEBSERVICE",
               "TRANSACTION", "CONVERTER"],
}
CSD_ALIASES = {"PGM": "PROGRAM", "PROG": "PROGRAM", "DSN": "DSNAME", "DSNA": "DSNAME", "TRANS": "TRANSID",
               "TRIGLEV": "TRIGGERLEVEL", "RECFORM": "RECORDFORMAT", "RECSIZE": "RECORDSIZE",
               "KEYLEN": "KEYLENGTH", "G": "GROUP", "DESC": "DESCRIPTION", "LANG": "LANGUAGE"}


def _csd_attr(rtype, key):
    key = CSD_ALIASES.get(key, key)
    canon = CSD_ATTRS.get(rtype, [])
    if key in canon:
        return key
    hits = [c for c in canon if c.startswith(key)] if len(key) >= 3 else []
    return hits[0] if len(hits) == 1 else key


def _csd_commands(lines):
    """Yield (text, line) per DFHCSDUP command; commands may span lines."""
    cur, start = [], None
    for n, raw in enumerate(lines, 1):
        line = strip_eol(raw)[:72]
        s = line.strip()
        if not s or s.startswith("*"):
            continue
        first = re.split(r"[\s(]", s, 1)[0].upper()
        if first in CSD_VERBS:
            if cur:
                yield " ".join(cur), start
            cur, start = [s], n
        elif cur:
            cur.append(s)
    if cur:
        yield " ".join(cur), start


def parse_csd(lines, rel):
    out = {"transactions": [], "programs": [], "mapsets": [], "files": [], "tdqueues": [], "tsmodels": [],
           "db2entries": [], "db2trans": [], "libraries": [], "urimaps": [], "mqconns": [], "lists": [],
           "other": [], "unrecognised": 0}
    for text, line in _csd_commands(lines):
        toks = paren_keywords(text)
        if not toks:
            continue
        verb = toks[0][0]
        if verb == "ADD":
            kv = {k: unquote(v or "") for k, v, _ in toks[1:] if k}
            if "GROUP" in kv and "LIST" in kv:
                out["lists"].append(fact(rel, line, list=kv["LIST"].upper(), group=kv["GROUP"].upper()))
            continue
        if verb not in ("DEFINE", "DEF", "ALTER", "USERDEFINE") or len(toks) < 2 or toks[1][1] is None:
            if verb not in CSD_VERBS:
                out["unrecognised"] += 1
            continue
        rtype = CSD_TYPES.get(toks[1][0])
        name = unquote(toks[1][1]).upper()
        if not rtype:
            out["other"].append(fact(rel, line, type=toks[1][0], name=name))
            continue
        attrs = {}
        for k, v, _ in toks[2:]:
            if k:
                attrs[_csd_attr(rtype, k)] = unquote(v).strip() if v is not None else "YES"
        group = attrs.get("GROUP", "").upper() or None
        base = dict(name=name, group=group)
        if verb == "ALTER":
            base["alter"] = True
        if rtype == "TRANSACTION":
            out["transactions"].append(fact(rel, line, transid=name, program=attrs.get("PROGRAM", "").upper() or None,
                                            group=group, twasize=to_int(attrs.get("TWASIZE")),
                                            remote=attrs.get("REMOTESYSTEM") or None,
                                            description=attrs.get("DESCRIPTION") or None))
        elif rtype == "PROGRAM":
            out["programs"].append(fact(rel, line, language=attrs.get("LANGUAGE") or None,
                                        remote=attrs.get("REMOTESYSTEM") or None, **base))
        elif rtype == "MAPSET":
            out["mapsets"].append(fact(rel, line, **base))
        elif rtype == "FILE":
            ops = [k for k in ("ADD", "BROWSE", "DELETE", "READ", "UPDATE") if attrs.get(k, "").upper() == "YES"]
            out["files"].append(fact(rel, line, dsname=attrs.get("DSNAME", "").upper() or None,
                                     recordformat=attrs.get("RECORDFORMAT") or None,
                                     keylength=to_int(attrs.get("KEYLENGTH")),
                                     recordsize=to_int(attrs.get("RECORDSIZE")), operations=ops,
                                     lsrpool=attrs.get("LSRPOOLID") or attrs.get("LSRPOOLNUM") or None,
                                     remote=attrs.get("REMOTESYSTEM") or None, **base))
        elif rtype == "TDQUEUE":
            out["tdqueues"].append(fact(rel, line, type=(attrs.get("TYPE") or "").upper() or None,
                                        ddname=attrs.get("DDNAME", "").upper() or None,
                                        dsname=attrs.get("DSNAME", "").upper() or None,
                                        transid=attrs.get("TRANSID", "").upper() or None,
                                        triggerlevel=to_int(attrs.get("TRIGGERLEVEL")),
                                        indirect=attrs.get("INDIRECTNAME", "").upper() or None, **base))
        elif rtype == "TSMODEL":
            out["tsmodels"].append(fact(rel, line, prefix=attrs.get("PREFIX") or None,
                                        location=attrs.get("LOCATION") or None, **base))
        elif rtype == "DB2ENTRY":
            out["db2entries"].append(fact(rel, line, plan=attrs.get("PLAN", "").upper() or None,
                                          transid=attrs.get("TRANSID", "").upper() or None, **base))
        elif rtype == "DB2TRAN":
            out["db2trans"].append(fact(rel, line, entry=attrs.get("ENTRY", "").upper() or None,
                                        transid=attrs.get("TRANSID", "").upper() or None, **base))
        elif rtype == "LIBRARY":
            dsns = [attrs[k].upper() for k in sorted(attrs) if k.startswith("DSNAME") and attrs[k]]
            out["libraries"].append(fact(rel, line, dsnames=dsns, **base))
        elif rtype == "URIMAP":
            out["urimaps"].append(fact(rel, line, path=attrs.get("PATH") or None,
                                       program=attrs.get("PROGRAM", "").upper() or None,
                                       transaction=attrs.get("TRANSACTION", "").upper() or None, **base))
        elif rtype == "MQCONN":
            out["mqconns"].append(fact(rel, line, mqname=attrs.get("MQNAME") or None,
                                       initq=attrs.get("INITQNAME") or None, **base))
        else:
            out["other"].append(fact(rel, line, type=rtype, **base))
    return out


# ---------------------------------------------------------------------------
# BMS maps.

def _bms_pos(v, cols):
    parts = unparen(v)
    if len(parts) == 2:
        return [to_int(parts[0]), to_int(parts[1])]
    off = to_int(v)
    if off is not None and cols:
        return [off // cols + 1, off % cols + 1]
    return v or None


def parse_bms(lines, rel):
    mapsets, cur_set, cur_map = [], None, None
    for st in asm_statements(lines):
        pos, kw = asm_kw(st)
        if st["op"] == "DFHMSD":
            if kw.get("TYPE", "").upper() == "FINAL":
                cur_set, cur_map = None, None
                continue
            cur_set = fact(rel, st["line"], name=st["label"], mode=kw.get("MODE"), lang=kw.get("LANG"),
                           storage=kw.get("STORAGE"), ctrl=unparen(kw.get("CTRL")) or None,
                           tioapfx=kw.get("TIOAPFX"), maps=[])
            mapsets.append(cur_set)
            cur_map = None
        elif st["op"] == "DFHMDI":
            if cur_set is None:
                cur_set = fact(rel, st["line"], name=None, maps=[])
                mapsets.append(cur_set)
            size = [to_int(x) for x in unparen(kw.get("SIZE"))] or None
            cur_map = fact(rel, st["line"], name=st["label"], size=size, line_pos=to_int(kw.get("LINE")),
                           column=to_int(kw.get("COLUMN")), fields=[])
            cur_set["maps"].append(cur_map)
        elif st["op"] == "DFHMDF":
            if cur_map is None:
                continue
            cols = cur_map["size"][1] if cur_map.get("size") and len(cur_map["size"]) > 1 else 80
            attrb = [a.upper() for a in unparen(kw.get("ATTRB"))]
            name = st["label"]
            role = "literal"
            if name:
                role = "input" if "UNPROT" in attrb else "output"
            initial = unquote(kw.get("INITIAL")) if "INITIAL" in kw else None
            f = fact(rel, st["line"], name=name, role=role, pos=_bms_pos(kw.get("POS"), cols),
                     length=to_int(kw.get("LENGTH")), attrb=attrb)
            for k in ("PICIN", "PICOUT", "JUSTIFY", "OCCURS", "GRPNAME", "COLOR", "HILIGHT", "VALIDN", "CASE"):
                if k in kw:
                    f[k.lower()] = unquote(kw[k])
            if initial is not None:
                f["initial"] = initial[:120]
            cur_map["fields"].append(f)
    return {"mapsets": mapsets}


# ---------------------------------------------------------------------------
# IDCAMS commands (standalone members and JCL SYSIN) and LISTCAT listings.

IDCAMS_VERBS = {"DEFINE": "DEFINE", "DEF": "DEFINE", "DELETE": "DELETE", "DEL": "DELETE", "REPRO": "REPRO",
                "BLDINDEX": "BLDINDEX", "BIX": "BLDINDEX", "LISTCAT": "LISTCAT", "LISTC": "LISTCAT",
                "PRINT": "PRINT", "ALTER": "ALTER", "VERIFY": "VERIFY", "EXPORT": "EXPORT", "IMPORT": "IMPORT",
                "SET": "SET", "IF": "IF", "ELSE": "ELSE", "DCOLLECT": "DCOLLECT", "EXAMINE": "EXAMINE",
                "PARM": "PARM", "DIAGNOSE": "DIAGNOSE"}
IDCAMS_OBJ = {"CLUSTER": "CLUSTER", "CL": "CLUSTER", "ALTERNATEINDEX": "AIX", "AIX": "AIX", "PATH": "PATH",
              "GENERATIONDATAGROUP": "GDG", "GDG": "GDG", "NONVSAM": "NONVSAM", "NVSAM": "NONVSAM",
              "ALIAS": "ALIAS", "USERCATALOG": "USERCATALOG", "UCAT": "USERCATALOG", "PAGESPACE": "PAGESPACE"}
IDCAMS_KEYS = {"RECSZ": "RECORDSIZE", "IXD": "INDEXED", "NIXD": "NONINDEXED", "NUMD": "NUMBERED", "LIN": "LINEAR",
               "REL": "RELATE", "UNQK": "UNIQUEKEY", "NUNQK": "NONUNIQUEKEY", "UPG": "UPGRADE", "NUPG": "NOUPGRADE",
               "SHR": "SHAREOPTIONS", "FSPC": "FREESPACE", "CISZ": "CONTROLINTERVALSIZE", "IDS": "INDATASET",
               "ODS": "OUTDATASET", "IFILE": "INFILE", "OFILE": "OUTFILE", "PENT": "PATHENTRY", "UPD": "UPDATE",
               "NUPD": "NOUPDATE", "LIM": "LIMIT", "SCR": "SCRATCH", "NSCR": "NOSCRATCH", "EMP": "EMPTY",
               "NEMP": "NOEMPTY", "ENT": "ENTRIES", "RUS": "REUSE", "NRUS": "NOREUSE", "VOL": "VOLUMES",
               "CYL": "CYLINDERS", "TRK": "TRACKS", "REC": "RECORDS", "PRG": "PURGE"}


def idcams_commands(cards):
    """Yield (command text, first line) from (line, text) cards.

    Handles /* */ comments, '-' and '+' continuation and ';' terminators."""
    cur, start, in_comment = "", None, False
    for n, raw in cards:
        s = strip_eol(raw)[:72]
        buf, i = "", 0
        while i < len(s):
            if in_comment:
                j = s.find("*/", i)
                if j < 0:
                    i = len(s)
                    break
                in_comment, i = False, j + 2
                continue
            if s.startswith("/*", i):
                in_comment, i = True, i + 2
                continue
            buf += s[i]
            i += 1
        b = buf.rstrip()
        if not b.strip():
            continue
        if start is None:
            start = n
        if b.endswith("-"):
            cur += b[:-1] + " "
            continue
        if b.endswith("+"):
            cur += b[:-1]
            continue
        cur += b
        for part in split_top(cur, ";"):
            if part.strip():
                yield part.strip(), start
        cur, start = "", None
    if cur.strip():
        yield cur.strip(), start


def _flatten_kw(tokens):
    d = {}
    for k, v, _ in tokens:
        if k:
            d[IDCAMS_KEYS.get(k, k)] = v
    return d


def _nums(v):
    return [to_int(x) for x in re.split(r"[\s,]+", (v or "").strip()) if x]


def parse_idcams(cards, rel):
    out = {"clusters": [], "alternate_indexes": [], "paths": [], "gdgs": [], "nonvsam": [], "operations": [],
           "rc_logic": [], "unrecognised": 0}
    for text, line in idcams_commands(cards):
        toks = paren_keywords(text)
        if not toks:
            continue
        verb = IDCAMS_VERBS.get(toks[0][0] or "")
        if verb is None:
            out["unrecognised"] += 1
            continue
        if verb in ("IF", "SET", "ELSE"):
            out["rc_logic"].append(fact(rel, line, text=re.sub(r"\s+", " ", text)[:200]))
            continue
        if verb == "DEFINE" and len(toks) > 1:
            obj = IDCAMS_OBJ.get(toks[1][0] or "")
            body = _flatten_kw(paren_keywords(toks[1][1] or ""))
            comps = {}
            for k, v, _ in toks[2:]:
                if k in ("DATA", "INDEX") and v is not None:
                    comps[k] = _flatten_kw(paren_keywords(v))
            merged = dict(comps.get("DATA", {}))
            merged.update(body)
            name = unquote(merged.get("NAME") or "").upper() or None
            keys = _nums(merged.get("KEYS"))
            rs = _nums(merged.get("RECORDSIZE"))
            keyd = {"length": keys[0], "offset": keys[1] if len(keys) > 1 else 0} if keys else None
            rsd = {"average": rs[0], "maximum": rs[1] if len(rs) > 1 else rs[0]} if rs else None
            if obj == "CLUSTER":
                org = "KSDS"
                for flag, o in (("NONINDEXED", "ESDS"), ("NUMBERED", "RRDS"), ("LINEAR", "LDS")):
                    if flag in merged:
                        org = o
                out["clusters"].append(fact(rel, line, name=name, organization=org, keys=keyd, recordsize=rsd,
                                            data=unquote(comps.get("DATA", {}).get("NAME") or "").upper() or None,
                                            index=unquote(comps.get("INDEX", {}).get("NAME") or "").upper() or None,
                                            shareoptions=_nums(merged.get("SHAREOPTIONS")) or None,
                                            reuse="REUSE" in merged))
            elif obj == "AIX":
                out["alternate_indexes"].append(fact(rel, line, name=name,
                                                     relate=unquote(merged.get("RELATE") or "").upper() or None,
                                                     keys=keyd, recordsize=rsd,
                                                     unique="UNIQUEKEY" in merged, upgrade="NOUPGRADE" not in merged))
            elif obj == "PATH":
                out["paths"].append(fact(rel, line, name=name,
                                         pathentry=unquote(merged.get("PATHENTRY") or "").upper() or None,
                                         update="NOUPDATE" not in merged))
            elif obj == "GDG":
                out["gdgs"].append(fact(rel, line, name=name, limit=to_int(merged.get("LIMIT")),
                                        scratch="SCRATCH" in merged, empty="EMPTY" in merged))
            elif obj == "NONVSAM":
                out["nonvsam"].append(fact(rel, line, name=name))
            else:
                out["operations"].append(fact(rel, line, verb="DEFINE " + (toks[1][0] or "?"), target=name))
            continue
        kv = _flatten_kw(toks[1:])
        target = None
        if len(toks) > 1 and toks[1][0] is None:
            target = unquote(toks[1][1]).split()[0].upper() if (toks[1][1] or "").strip() else None
        elif len(toks) > 1 and toks[1][1] is None and toks[1][0] not in IDCAMS_KEYS.values():
            target = toks[1][0]
        op = fact(rel, line, verb=verb, target=target)
        for k, label in (("INDATASET", "in_dsn"), ("INFILE", "in_dd"), ("OUTDATASET", "out_dsn"),
                         ("OUTFILE", "out_dd"), ("ENTRIES", "target")):
            if kv.get(k):
                op[label] = unquote(kv[k]).split()[0].upper()
        flags = [k for k in ("CLUSTER", "PURGE", "ERASE", "NONVSAM", "GDG", "FORCE", "REPLACE", "REUSE",
                             "ALL", "CHARACTER", "HEX", "DUMP") if k in kv]
        if flags:
            op["flags"] = flags
        out["operations"].append(op)
    return out


# LISTCAT listings (IDCAMS SYSPRINT). Each catalog entry starts with "<TYPE> ---- <name>". A cluster or AIX entry
# is followed by its own DATA and INDEX component entries, and the record attributes (KEYLEN, RKP, AXRKP, AVGLRECL,
# MAXLRECL, INDEXED...) are printed only in the DATA component's ATTRIBUTES group: the INDEX component's AVGLRECL and
# MAXLRECL describe index records. An AIX's RKP is the key offset in the AIX record; AXRKP is the offset in the base
# record. Each LISTCAT command ends with "THE NUMBER OF ENTRIES PROCESSED WAS:" and per-type counts laid out like
# entries. Captured SYSPRINT keeps page headers and may carry an ASA carriage-control character in column 1.
_LISTCAT_TYPES = ("CLUSTER", "DATA", "INDEX", "AIX", "PATH", "NONVSAM", "GDG BASE", "ALIAS", "USERCATALOG",
                  "PAGESPACE", "TAPELIBRARY", "TAPEVOLUME")
_LISTCAT_ENTRY = re.compile(r"^ {0,8}(%s)\s+-{2,}\s*([A-Z#@$][A-Z0-9#@$.{}-]*)\s*$" % "|".join(_LISTCAT_TYPES))
_LISTCAT_PAGE = re.compile(r"^\s*(IDCAMS\s+SYSTEM\s+SERVICES\b|LISTING\s+FROM\s+CATALOG\s+--|IDC\d{4}I\b)")
_LISTCAT_SUMMARY = re.compile(r"THE\s+NUMBER\s+OF\s+ENTRIES\s+PROCESSED\s+WAS")
_LISTCAT_COUNT = re.compile(r"^\s*([A-Z]+)\s+-+(\d+)\s*$")
_LISTCAT_GROUP = re.compile(r"^\s*(IN-CAT|HISTORY|SMSDATA|RLSDATA|ENCRYPTIONDATA|ASSOCIATIONS|ATTRIBUTES|STATISTICS|"
                            r"ALLOCATION|VOLUMES?|PROTECTION)\b")
_LISTCAT_NUM = re.compile(r"(?<![A-Z-])(KEYLEN|RKP|AXRKP|AVGLRECL|MAXLRECL|LIMIT)-+(\d+)\b")
_LISTCAT_ASSOC = re.compile(r"^\s*(CLUSTER|AIX|DATA|INDEX|PATH|NONVSAM)-{2,}\(?([A-Z0-9#@$.{}-]+)")
_LISTCAT_RECONCILED = ("CLUSTER", "DATA", "INDEX", "AIX", "PATH", "GDG", "NONVSAM")


def _listcat_text(lines):
    body = [strip_eol(raw).upper() for raw in lines]
    if all(s[:1] in ("", " ", "0", "1", "-", "+") for s in body):
        body = [s[1:] for s in body]
    return body


def _listcat_finish(e):
    data = e.pop("_data", None)
    own = e.pop("_own")
    attrs = data if data is not None else own
    nums, words = attrs["nums"], attrs["words"]
    t = e.pop("_type")
    if t in ("CLUSTER", "AIX"):
        if nums.get("KEYLEN"):
            e["keys"] = {"length": nums["KEYLEN"], "offset": nums.get("RKP" if t == "CLUSTER" else "AXRKP")}
        if "AVGLRECL" in nums or "MAXLRECL" in nums:
            e["recordsize"] = {"average": nums.get("AVGLRECL"), "maximum": nums.get("MAXLRECL")}
    if t == "CLUSTER":
        e["organization"] = next((o for flag, o in (("NONINDEXED", "ESDS"), ("NUMBERED", "RRDS"), ("LINEAR", "LDS"),
                                                     ("INDEXED", "KSDS")) if flag in words), None)
    elif t == "AIX":
        if words & {"UNIQKEY", "NONUNIQKEY"}:
            e["unique"] = "UNIQKEY" in words
        if own["words"] & {"UPGRADE", "NOUPGRADE"}:
            e["upgrade"] = "UPGRADE" in own["words"]
    elif t == "PATH":
        if own["words"] & {"UPDATE", "NOUPDATE"}:
            e["update"] = "UPDATE" in own["words"]
    elif t == "GDG BASE":
        if "LIMIT" in own["nums"]:
            e["limit"] = own["nums"]["LIMIT"]
        for flag in ("SCRATCH", "EMPTY"):
            if own["words"] & {flag, "NO" + flag}:
                e[flag.lower()] = flag in own["words"]


def parse_listcat(lines, rel):
    out = {"clusters": [], "alternate_indexes": [], "paths": [], "gdgs": [], "nonvsam": [], "operations": [],
           "rc_logic": [], "unrecognised": 0, "summaries": [], "mismatches": []}
    keyed = {"CLUSTER": "clusters", "AIX": "alternate_indexes", "PATH": "paths", "GDG BASE": "gdgs",
             "NONVSAM": "nonvsam"}
    entries = []
    top = comp = section = summary = None
    seen = defaultdict(int)

    def close_summary():
        for t in _LISTCAT_RECONCILED:
            if t in summary["counts"] and summary["counts"][t] != seen[t]:
                out["mismatches"].append(fact(rel, summary["line"], entry_type=t, listed=seen[t],
                                              reported=summary["counts"][t]))
        seen.clear()

    for n, s in enumerate(_listcat_text(lines), 1):
        if _LISTCAT_PAGE.match(s):
            continue
        if summary is not None:
            m = _LISTCAT_COUNT.match(s)
            if m:
                summary["counts"][m.group(1)] = int(m.group(2))
                continue
            close_summary()
            summary = None
        if _LISTCAT_SUMMARY.search(s):
            summary = fact(rel, n, counts={})
            out["summaries"].append(summary)
            top = comp = section = None
            continue
        m = _LISTCAT_ENTRY.match(s)
        if m:
            etype, name = m.groups()
            seen[etype.split()[0]] += 1
            section = None
            if etype in ("DATA", "INDEX"):
                if top is not None and top["_type"] in ("CLUSTER", "AIX"):
                    top[etype.lower()] = name
                    comp = etype
                    if etype == "DATA":
                        top["_data"] = {"nums": {}, "words": set()}
                else:
                    top = comp = None
                continue
            comp = None
            if etype not in keyed:
                top = None
                continue
            top = fact(rel, n, name=name, source="listcat", _type=etype, _own={"nums": {}, "words": set()})
            out[keyed[etype]].append(top)
            entries.append(top)
            continue
        if top is None:
            continue
        g = _LISTCAT_GROUP.match(s)
        if g:
            section = g.group(1)
            continue
        if section == "ASSOCIATIONS":
            a = _LISTCAT_ASSOC.match(s)
            if a and comp is None:
                k, v = a.groups()
                if top["_type"] == "AIX" and k == "CLUSTER":
                    top["relate"] = v
                elif top["_type"] == "PATH" and k in ("AIX", "CLUSTER"):
                    top.setdefault("pathentry", v)
            continue
        if section not in (None, "ATTRIBUTES") or comp == "INDEX":
            continue
        attrs = top["_data"] if comp == "DATA" else top["_own"]
        attrs["nums"].update((k, int(v)) for k, v in _LISTCAT_NUM.findall(s))
        attrs["words"].update(re.findall(r"[A-Z]+", s))
    if summary is not None:
        close_summary()
    for e in entries:
        _listcat_finish(e)
    return out


# ---------------------------------------------------------------------------
# DFSORT / SYNCSORT control statements.

SORT_OPS = {"SORT", "MERGE", "INCLUDE", "OMIT", "INREC", "OUTREC", "OUTFIL", "SUM", "OPTION", "RECORD",
            "ALTSEQ", "JOINKEYS", "REFORMAT", "JOIN", "END", "MODS", "DEBUG", "ALTSEQ"}


def _sort_statements(cards):
    cur = None
    for n, raw in cards:
        s = strip_eol(raw)[:71]
        if not s.strip() or s.lstrip().startswith("*"):
            continue
        if cur is not None and cur["_cont"]:
            took, _ = take_operands(s.lstrip())
            cur["operands"] += took
            cur["_cont"] = took.endswith(",")
            continue
        if cur is not None:
            yield cur
        body = s
        label = None
        if s[:1] != " ":
            word = s.split()[0].upper()
            if word not in SORT_OPS:
                label, body = word, s[len(word):]
        parts = body.strip().split(None, 1)
        op = parts[0].upper() if parts else ""
        took, _ = take_operands(parts[1]) if len(parts) > 1 else ("", None)
        cur = {"op": op, "label": label, "operands": took, "line": n, "_cont": took.endswith(",")}
    if cur is not None:
        yield cur


def parse_sort(cards, rel):
    stmts = []
    for st in _sort_statements(cards):
        pos, kw = keyword_params(split_top(st["operands"]))
        f = fact(rel, st["line"], op=st["op"], operands=st["operands"][:300])
        if st["op"] in ("SORT", "MERGE"):
            fields = kw.get("FIELDS", "")
            if fields.upper() == "COPY":
                f["copy"] = True
            else:
                vals = unparen(fields)
                width = 3 if "FORMAT" in kw else 4
                keys = []
                for k in range(0, len(vals) - width + 1, width):
                    chunk = vals[k:k + width]
                    keys.append({"start": to_int(chunk[0]), "length": to_int(chunk[1]),
                                 "format": kw.get("FORMAT") if width == 3 else chunk[2],
                                 "order": chunk[-1].upper()})
                f["keys"] = keys
        elif st["op"] in ("INCLUDE", "OMIT"):
            f["condition"] = kw.get("COND", st["operands"])[:300]
        elif st["op"] == "SUM":
            f["sum"] = kw.get("FIELDS", "")[:200]
        elif st["op"] == "OUTFIL":
            if "FNAMES" in kw:
                f["fnames"] = [x.upper() for x in unparen(kw["FNAMES"])]
        stmts.append(f)
    return {"statements": stmts}


# ---------------------------------------------------------------------------
# TSO batch (IKJEFT01 SYSTSIN): DSN RUN PROGRAM / BIND.

def parse_systsin(cards, rel):
    out = {"db2_subsystem": None, "runs": [], "binds": [], "calls": [], "commands": []}
    for text, line in idcams_commands(cards):
        toks = paren_keywords(text)
        if not toks:
            continue
        verb = toks[0][0] or ""
        kv = {k: unquote(v) for k, v, _ in toks[1:] if k and v is not None}
        if verb == "DSN":
            out["db2_subsystem"] = kv.get("SYSTEM") or kv.get("S") or out["db2_subsystem"]
        elif verb == "RUN":
            prog = (kv.get("PROGRAM") or kv.get("PROG") or "").upper()
            if prog:
                out["runs"].append(fact(rel, line, program=prog, plan=(kv.get("PLAN") or "").upper() or None,
                                        lib=(kv.get("LIBRARY") or kv.get("LIB") or "").upper() or None,
                                        parms=kv.get("PARMS") or kv.get("PARM") or None))
        elif verb in ("BIND", "REBIND"):
            out["binds"].append(fact(rel, line, plan=(kv.get("PLAN") or "").upper() or None,
                                     package=(kv.get("PACKAGE") or "").upper() or None,
                                     members=[m.upper() for m in re.split(r"[\s,]+", kv.get("MEMBER", "")) if m],
                                     pklist=kv.get("PKLIST") or None))
        elif verb in ("CALL", "EX", "EXEC"):
            target = toks[1][1] if len(toks) > 1 and toks[1][0] is None else (toks[1][0] if len(toks) > 1 else None)
            m = re.search(r"\(([A-Z0-9#@$]+)\)", unquote(target or "").upper())
            out["calls"].append(fact(rel, line, verb=verb, target=unquote(target or "").upper() or None,
                                     member=m.group(1) if m else None))
        else:
            out["commands"].append(fact(rel, line, verb=verb))
    return out


def mask_quotes(text):
    """Blank the inside of '...' and "..." literals, keeping offsets."""
    return re.sub(r"'[^'\n]*'|\"[^\"\n]*\"", lambda m: m.group(0)[0] + " " * (len(m.group(0)) - 2) + m.group(0)[-1],
                  text)


def cte_names(text_upper):
    """Common table expression names (WITH x AS (...), y AS (...)); they are not tables."""
    names = set()
    for m in re.finditer(r"\bWITH\s+([A-Z][A-Z0-9_#@$]*)\s*(?:\([^)]*\)\s*)?AS\s*\(", text_upper):
        names.add(m.group(1))
    for m in re.finditer(r"\)\s*,\s*([A-Z][A-Z0-9_#@$]*)\s*(?:\([^)]*\)\s*)?AS\s*\(", text_upper):
        names.add(m.group(1))
    return names


_UTIL_NOT_TABLES = {"TABLE", "SELECT", "WHERE", "SET", "VALUES", "ON", "FINAL", "NEW", "OLD", "LATERAL",
                    "UNNEST", "DUAL", "AS", "WITH", "ALL", "DISTINCT"}
_TBL = r"((?:[A-Z][A-Z0-9_#@$]*\.)?[A-Z][A-Z0-9_#@$]*)"


def parse_utility_sql(cards, rel):
    """SYSIN for DSNUTILB / DSNTIAUL / DSNTEP2: utility statements and the tables they touch.

    Only table positions are read (FROM/JOIN lists, INTO, UPDATE, DELETE FROM, LOAD INTO TABLE,
    UNLOAD FROM TABLE, CREATE/ALTER/DROP TABLE, CREATE INDEX ON, LOCK TABLE). Db2 catalog tables
    (qualifier SYS*) are left out.
    """
    lm = LineMap()
    for n, raw in cards:
        s = strip_eol(raw)[:72]
        lm.add(n, re.sub(r"--.*$", "", s))
    text = mask_quotes(lm.text())
    out = []
    for m in re.finditer(r"\b(LOAD|UNLOAD|REORG|RUNSTATS|COPY|RECOVER|CHECK|REBUILD|QUIESCE|SELECT|INSERT|UPDATE|"
                         r"DELETE|CREATE|DROP|ALTER|GRANT|LOCK)\b", text, re.I):
        out.append((m.start(), m.group(1).upper()))
    tables = []
    ctes = cte_names(text.upper())

    def add(name, pos):
        name = name.upper()
        qual, _, bare = name.rpartition(".")
        if bare in _UTIL_NOT_TABLES or qual.startswith("SYS") or (not qual and bare in ctes):
            return
        tables.append(fact(rel, lm.line_at(pos), name=bare, **({"qualifier": qual} if qual else {})))

    for m in re.finditer(r"\b(?:INTO\s+TABLE|FROM\s+TABLE|INSERT\s+INTO|DELETE\s+FROM|UPDATE|LOCK\s+TABLE|"
                         r"(?:CREATE|ALTER|DROP)\s+TABLE|INDEX\s+[A-Z0-9_#@$.]+\s+ON|JOIN)\s+" + _TBL, text, re.I):
        add(m.group(1), m.start(1))
    for m in re.finditer(r"\bFROM\s+(?!TABLE\b)(.*?)(?=\bWHERE\b|\bGROUP\b|\bORDER\b|\bHAVING\b|\bJOIN\b|"
                         r"\bINNER\b|\bLEFT\b|\bRIGHT\b|\bFULL\b|\bUNION\b|\bFETCH\b|\bWITH\b|\bFOR\b|;|\)|$)",
                         text, re.I | re.S):
        pos = m.start(1)
        for part in m.group(1).split(","):
            w = part.split()
            if w and re.fullmatch(_TBL, w[0], re.I):
                add(w[0], pos + part.find(w[0]))
            pos += len(part) + 1
    seen, uniq = set(), []
    for t in sorted(tables, key=lambda t: t["line"]):
        if (t["name"], t["line"]) not in seen:
            seen.add((t["name"], t["line"]))
            uniq.append(t)
    return {"statements": [fact(rel, lm.line_at(p), op=v) for p, v in out], "tables": uniq}


# ---------------------------------------------------------------------------
# JCL.

EXEC_KEYWORDS = {"PGM", "PROC", "PARM", "PARMDD", "COND", "REGION", "REGIONX", "TIME", "ACCT", "ADDRSPC",
                 "DPRTY", "DYNAMNBR", "PERFORM", "RD", "CCSID", "MEMLIMIT", "TVSMSG", "TVSAMCOM", "RLSTMOUT"}


def _symbols(text, symbols):
    if not text or "&" not in text or not symbols:
        return text

    def rep(m):
        v = symbols.get(m.group(1).upper())
        return unquote(v) if v is not None else m.group(0)
    prev = None
    while prev != text:
        prev = text
        text = re.sub(r"(?<!&)&([A-Z0-9#@$]{1,8})\.?", rep, text, flags=re.I)
    return text


def _parse_disp(v):
    parts = unparen(v) if v else []
    parts += [""] * (3 - len(parts))
    status = (parts[0] or "NEW").upper()
    return {"status": status, "normal": parts[1].upper() or None, "abnormal": parts[2].upper() or None}


def _parse_cond(v):
    """COND=(4,LT) / COND=((4,LT,STEP1),(8,EQ),EVEN) -> list of tests + flags."""
    if not v:
        return None
    items = unparen(v)
    tests, flags = [], []
    if items and not items[0].startswith("(") and len(items) >= 2 and to_int(items[0]) is not None:
        items = ["(" + ",".join(items[:3]) + ")"] + items[3:]
    for it in items:
        if it.upper() in ("EVEN", "ONLY"):
            flags.append(it.upper())
            continue
        p = unparen(it)
        if len(p) >= 2:
            tests.append({"code": to_int(p[0]), "op": p[1].upper(), "step": p[2].upper() if len(p) > 2 else None})
    return {"raw": v, "tests": tests, "flags": flags}


def jcl_statements(lines):
    """Split JCL into statements, with continuation, IF conditions and in-stream data."""
    stmts, i, n = [], 0, len(lines)
    while i < n:
        raw = strip_eol(lines[i]).expandtabs(8)
        ln = i + 1
        if raw.startswith("//*"):
            i += 1
            continue
        if not raw.startswith("//"):
            if raw.startswith("/*") and (len(raw) == 2 or raw[2] in " "):
                i += 1
                continue
            if raw.startswith("/*"):
                i += 1
                continue
            # data with no DD * in front: JES treats it as SYSIN for the current step
            data = []
            while i < n and not strip_eol(lines[i]).startswith(("//", "/*")):
                data.append((i + 1, strip_eol(lines[i])[:72]))
                i += 1
            stmts.append({"name": "SYSIN", "op": "DD", "operands": "*", "line": data[0][0], "end_line": data[-1][0],
                          "data": data, "implied": True})
            continue
        body = raw[:71]
        rest = body[2:]
        name = None
        if rest[:1] not in (" ", ""):
            name, _, rest = rest.partition(" ")
        rest = rest.lstrip()
        op, _, rest = rest.partition(" ")
        op = op.upper()
        rest = rest.lstrip()
        st = {"name": name.upper() if name else None, "op": op, "operands": "", "line": ln}
        if op == "IF":
            text = rest
            while "THEN" not in text.upper() and i + 1 < n and strip_eol(lines[i + 1]).startswith("//") \
                    and not strip_eol(lines[i + 1]).startswith("//*"):
                i += 1
                text += " " + strip_eol(lines[i])[2:71].strip()
            st["condition"] = re.split(r"\bTHEN\b", text, 1, flags=re.I)[0].strip()
        else:
            ops, inq = take_operands(rest)
            while (inq or (ops.endswith(",") and ops)) and i + 1 < n:
                nxt = strip_eol(lines[i + 1]).expandtabs(8)
                if nxt.startswith("//*"):
                    i += 1
                    continue
                if not nxt.startswith("//"):
                    break
                i += 1
                cont = nxt[15:71] if inq else nxt[2:71].lstrip()
                more, inq = take_operands(cont, inq)
                ops += more
            st["operands"] = ops
        st["end_line"] = i + 1
        i += 1
        if op == "DD":
            pos = split_top(st["operands"])
            first = pos[0].upper() if pos else ""
            kws = keyword_params(pos)[1]
            if first in ("*", "DATA"):
                dlm = unquote(kws.get("DLM", "")) or None
                data = []
                while i < n:
                    s = strip_eol(lines[i])
                    if dlm and s.startswith(dlm):
                        i += 1
                        break
                    if not dlm and s.startswith("/*") and (len(s) == 2 or s[2] == " "):
                        i += 1
                        break
                    if first == "*" and not dlm and s.startswith("//"):
                        break
                    data.append((i + 1, s[:72]))
                    i += 1
                st["data"] = data
        stmts.append(st)
    return stmts


def resolve_dd(dd, symbols):
    """(Re)compute the resolved dataset name, member and GDG generation of a DD."""
    for k in ("dsn_resolved", "member", "gdg", "temporary", "referback", "dataset"):
        dd.pop(k, None)
    dsn = dd.get("dsn")
    if not dsn:
        return dd
    res = _symbols(dsn, symbols).upper()
    if res != dsn:
        dd["dsn_resolved"] = res
    base = res
    m = re.match(r"^(.*?)\(([^)]*)\)$", base)
    if m:
        inner = m.group(2)
        if re.fullmatch(r"[+-]?\d+", inner):
            dd["gdg"] = inner
        else:
            dd["member"] = inner
        base = m.group(1)
    if base.startswith("&&"):
        dd["temporary"] = True
    if base.startswith("*."):
        dd["referback"] = base
    dd["dataset"] = base
    return dd


def _new_dd(st, symbols):
    pos, kw = keyword_params(split_top(st["operands"]))
    first = pos[0].upper() if pos else ""
    dd = {"dd": st["name"], "line": st["line"]}
    dsn = kw.get("DSN") or kw.get("DSNAME")
    if dsn:
        dd["dsn"] = unquote(dsn).upper()
        resolve_dd(dd, symbols)
    if "DISP" in kw:
        dd["disp"] = _parse_disp(kw["DISP"])
    elif dsn and not dd.get("temporary"):
        dd["disp"] = {"status": "NEW", "normal": None, "abnormal": None}
    dcb = {}
    for k in ("RECFM", "LRECL", "BLKSIZE", "DSORG", "KEYLEN", "KEYOFF", "RECORG"):
        if k in kw:
            dcb[k.lower()] = kw[k]
    if "DCB" in kw:
        for item in unparen(kw["DCB"]):
            p = keyword_params([item])[1]
            for k, v in p.items():
                dcb[k.lower()] = v
    if dcb:
        dd["dcb"] = dcb
    if "SYSOUT" in kw:
        dd["sysout"] = kw["SYSOUT"]
    if first == "DUMMY" or (dsn or "").upper() == "NULLFILE":
        dd["dummy"] = True
    if "data" in st:
        dd["instream"] = len(st["data"])
    if "PATH" in kw:
        dd["path"] = unquote(kw["PATH"])
    if st.get("implied"):
        dd["implied"] = True
    return dd


def _parse_parm(v, symbols):
    if v is None:
        return None
    if v.startswith("("):
        v = ",".join(unquote(x) for x in unparen(v))
    return _symbols(unquote(v), symbols)


def scan_jcl(lines, rel):
    """Parse one JCL member: a job (with optional in-stream PROCs) or a catalogued PROC."""
    stmts = jcl_statements(lines)
    base = os.path.splitext(os.path.basename(rel))[0].upper()
    res = {"job": None, "kind": "job", "line": None, "params": {}, "symbols": {}, "jcllib": [], "includes": [],
           "procs": [], "steps": [], "job_dds": [], "proc": None}
    container = res["steps"]
    cur_proc = None
    if_stack = []
    step = None
    symbols = {}
    for st in stmts:
        op = st["op"]
        if op == "JOB":
            pos, kw = keyword_params(split_top(st["operands"]))
            res["job"] = st["name"] or base
            res["line"] = st["line"]
            res["params"] = {k.lower(): kw[k] for k in ("CLASS", "MSGCLASS", "REGION", "TIME", "TYPRUN", "RESTART",
                                                        "NOTIFY", "PRTY") if k in kw}
            if "COND" in kw:
                res["params"]["cond"] = _parse_cond(kw["COND"])
        elif op == "PROC":
            pos, kw = keyword_params(split_top(st["operands"]))
            defaults = {k: unquote(v) for k, v in kw.items()}
            if res["job"] is None and not res["steps"] and res["proc"] is None:
                res["kind"] = "proc"
                res["proc"] = {"name": st["name"] or base, "line": st["line"], "defaults": defaults}
                symbols.update(defaults)
            else:
                cur_proc = {"name": st["name"], "line": st["line"], "defaults": defaults, "steps": [], "file": rel}
                res["procs"].append(cur_proc)
                container, step = cur_proc["steps"], None
        elif op == "PEND":
            cur_proc, container, step = None, res["steps"], None
        elif op == "SET":
            for k, v in keyword_params(split_top(st["operands"]))[1].items():
                res["symbols"][k] = unquote(v)
                symbols[k] = unquote(v)
        elif op == "JCLLIB":
            kw = keyword_params(split_top(st["operands"]))[1]
            res["jcllib"] = [unquote(x).upper() for x in unparen(kw.get("ORDER", ""))]
        elif op == "INCLUDE":
            kw = keyword_params(split_top(st["operands"]))[1]
            res["includes"].append({"member": kw.get("MEMBER", "").upper(), "file": rel, "line": st["line"]})
        elif op == "IF":
            if_stack.append(st["condition"])
        elif op == "ELSE":
            if if_stack:
                if_stack[-1] = "NOT " + if_stack[-1]
        elif op == "ENDIF":
            if if_stack:
                if_stack.pop()
        elif op == "EXEC":
            pos, kw = keyword_params(split_top(st["operands"]))
            step = {"step": st["name"] or "", "program": None, "proc": None, "file": rel, "line": st["line"]}
            if "PGM" in kw:
                step["program"] = unquote(kw["PGM"]).upper()
                if step["program"].startswith("*."):
                    step["referback"] = step["program"]
            elif "PROC" in kw:
                step["proc"] = unquote(kw["PROC"]).upper()
            elif pos:
                step["proc"] = pos[0].upper()
            if "PARM" in kw:
                step["parm"] = _parse_parm(kw["PARM"], symbols)
            if "COND" in kw:
                step["cond"] = _parse_cond(kw["COND"])
            for k in ("REGION", "TIME"):
                if k in kw:
                    step[k.lower()] = kw[k]
            overrides = {k: unquote(v) for k, v in kw.items() if k.split(".")[0] not in EXEC_KEYWORDS}
            qualified = {k: v for k, v in kw.items() if "." in k and k.split(".")[0] in EXEC_KEYWORDS}
            if overrides:
                step["overrides"] = overrides
            if qualified:
                step["step_overrides"] = qualified
            if if_stack:
                step["if"] = list(if_stack)
            step["dds"] = []
            step["_cards"] = {}
            container.append(step)
        elif op == "DD":
            dd = _new_dd(st, symbols)
            if dd["dd"] and "." in dd["dd"]:
                dd["override"] = dd["dd"]
            if step is None:
                res["job_dds"].append(dict(dd, file=rel))
                continue
            if dd["dd"] is None and step["dds"]:
                dd["concat_of"] = next((d["dd"] for d in reversed(step["dds"]) if d["dd"]), None)
            step["dds"].append(dd)
            if "data" in st:
                key = dd["dd"] or dd.get("concat_of") or ""
                src = step["_cards"].setdefault(key, {"file": rel, "cards": []})
                src["cards"].extend(st["data"])
    if res["job"] is None and res["proc"] is None:
        res["kind"] = "fragment"
    res["job"] = res["job"] or (res["proc"] or {}).get("name") or base
    res["line"] = res["line"] or (res["proc"] or {}).get("line") or 1
    sym = dict(res["symbols"])
    if res["proc"]:
        sym.update(res["proc"]["defaults"])
    for s in res["steps"]:
        analyze_step(s, sym, rel)
    for p in res["procs"]:
        for s in p["steps"]:
            analyze_step(s, dict(sym, **p["defaults"]), rel)
    return res


def _dd(step, name):
    for d in step.get("dds", []):
        if (d.get("dd") or "").split(".")[-1] == name:
            return d
    return None


def analyze_step(step, symbols, rel, member_cards=None):
    """Classify a step and parse its control cards. Adds `utility`, `invokes`, `control`."""
    prog = step.get("program")
    step.pop("invokes", None)
    step.pop("control", None)
    if not prog:
        return step
    util = UTILITIES.get(prog)
    if not util and prog.startswith(("DFS", "DSN", "IEB", "IEH", "ICE", "IGY", "IEW", "IKJ")):
        util = "system"
    if util:
        step["utility"] = util
    sources = dict(step.get("_cards") or {})
    for ddname, src in (member_cards or {}).items():
        sources.setdefault(ddname, src)

    def cards(ddname):
        src = sources.get(ddname)
        return (src["cards"], src["file"]) if src else (None, None)
    invokes, control = [], {}
    parm = step.get("parm")
    if parm is not None:
        parm = _symbols(parm, symbols)
        step["parm"] = parm
    if util == "ims" and parm:
        parts = [p.strip().upper() for p in parm.split(",")]
        if len(parts) >= 2 and parts[1]:
            invokes.append({"program": parts[1], "via": "DFSRRC00 " + parts[0], "region": parts[0],
                            "psb": (parts[2] if len(parts) > 2 and parts[2] else parts[1]),
                            "file": step["file"], "line": step["line"]})
    if util == "tso":
        crd, f = cards("SYSTSIN")
        if crd:
            ts = parse_systsin(crd, f)
            control["systsin"] = ts
            for r in ts["runs"]:
                invokes.append({"program": r["program"], "via": "DSN RUN PROGRAM", "plan": r.get("plan"),
                                "file": r["file"], "line": r["line"]})
            if any(UTILITIES.get(r["program"]) in ("db2-unload", "db2-sql") for r in ts["runs"]):
                crd, f = cards("SYSIN")
                if crd:
                    control["sql"] = parse_utility_sql(crd, f)
            for c in ts["calls"]:
                if c.get("member"):
                    invokes.append({"program": c["member"], "via": "TSO " + c["verb"], "file": c["file"],
                                    "line": c["line"]})
    if util == "vsam":
        crd, f = cards("SYSIN")
        if crd:
            control["idcams"] = parse_idcams(crd, f)
    if util == "sort":
        for ddname in sorted(sources):
            if ddname in ("SYSIN", "SORTCNTL", "DFSPARM", "$ORTPARM", "TOOLIN") or ddname.endswith("CNTL"):
                crd, f = cards(ddname)
                control.setdefault("sort", []).append(dict(parse_sort(crd, f), dd=ddname))
    if util in ("db2-utility", "db2-unload", "db2-sql"):
        crd, f = cards("SYSIN")
        if crd:
            control["sql"] = parse_utility_sql(crd, f)
    if util == "copy":
        i1, i2 = _dd(step, "SYSUT1"), _dd(step, "SYSUT2")
        if i1 or i2:
            control["copy"] = {"from": (i1 or {}).get("dataset"), "to": (i2 or {}).get("dataset")}
    if util in ("link", "compile-cobol", "compile-pli", "assemble", "db2-precompile", "cics-translate") and parm:
        control["options"] = parm
    crd, f = cards("SYSLIN")
    if util == "link" and crd:
        names = []
        for n, t in crd:
            m = re.match(r"^\s*(NAME|ENTRY|ALIAS|INCLUDE|MODE)\s+(\S+)", t, re.I)
            if m:
                names.append({"statement": m.group(1).upper(), "value": m.group(2).upper(), "file": f, "line": n})
        control["linkedit"] = names
    crd, f = cards("CEEOPTS")
    if crd:
        control["runtime_options"] = {"text": " ".join(t.strip() for _, t in crd)[:300], "file": f,
                                      "line": crd[0][0]}
    if invokes:
        step["invokes"] = invokes
    if control:
        step["control"] = control
    return step


def expand_proc_call(step, proc_def, set_symbols, lookup, cards_for, depth=0):
    """Expand a job step that calls a PROC into the PROC's steps.

    Symbol precedence follows JCL: EXEC overrides > PROC defaults > SET. DD
    overrides (`//PSTEP.DDNAME DD`) and PARM./COND. step overrides are applied.
    `lookup(name, file)` finds a PROC definition; `cards_for(dds)` returns control
    cards held in referenced members."""
    syms = dict(set_symbols)
    syms.update(proc_def.get("defaults", {}))
    syms.update(step.get("overrides", {}))
    qual = step.get("step_overrides", {})
    out = []
    for ps in proc_def.get("steps", []):
        e = {"proc": proc_def["name"], "step": ps["step"], "program": ps.get("program"),
             "file": ps["file"], "line": ps["line"]}
        for k in ("parm", "cond", "region", "time"):
            if k in ps:
                e[k] = copy.deepcopy(ps[k])
        if ("PARM." + ps["step"]) in qual:
            e["parm"] = _parse_parm(qual["PARM." + ps["step"]], syms)
        elif "parm" in e:
            e["parm"] = _symbols(e["parm"], syms)
        if ("COND." + ps["step"]) in qual:
            e["cond"] = _parse_cond(qual["COND." + ps["step"]])
        ifs = list(step.get("if", [])) + list(ps.get("if", []))
        if ifs:
            e["if"] = ifs
        dds = [copy.deepcopy(d) for d in ps.get("dds", [])]
        for d in dds:
            resolve_dd(d, syms)
        for od in step.get("dds", []):
            if not od.get("override"):
                continue
            pstep, _, ddn = od["dd"].partition(".")
            if pstep != ps["step"]:
                continue
            new = {k: copy.deepcopy(v) for k, v in od.items() if k not in ("override", "line")}
            new["dd"] = ddn
            new["overridden_at"] = {"file": step["file"], "line": od["line"]}
            tgt = next((d for d in dds if d.get("dd") == ddn), None)
            if tgt is not None:
                if "dsn" in new:
                    for k in ("dsn", "dsn_resolved", "member", "gdg", "temporary", "referback", "dataset"):
                        tgt.pop(k, None)
                tgt.update(new)
            else:
                new["line"] = od["line"]
                dds.append(new)
        e["dds"] = dds
        e["_cards"] = {k: v for k, v in (ps.get("_cards") or {}).items()}
        for k, v in (step.get("_cards") or {}).items():
            if k.startswith(ps["step"] + "."):
                e["_cards"][k.split(".", 1)[1]] = v
        if e["program"]:
            analyze_step(e, syms, e["file"], cards_for(dds))
        elif ps.get("proc") and depth < 5:
            nested = lookup(ps["proc"], ps["file"])
            if nested:
                inner = dict(ps, dds=ps.get("dds", []))
                e["expanded_steps"] = expand_proc_call(inner, nested, syms, lookup, cards_for, depth + 1)
            else:
                e["proc_found"] = False
            e["nested_proc"] = ps["proc"]
        out.append(e)
    return out


def clean_steps(steps):
    for s in steps:
        s.pop("_cards", None)
        clean_steps(s.get("expanded_steps", []))


# ---------------------------------------------------------------------------
# Db2 DDL and DCLGEN.

def _sql_text(lines, rel=None, code_only=None, dash_comments=True):
    lm = LineMap()
    in_block = False
    for n, raw in enumerate(lines, 1):
        s = strip_eol(raw)
        if code_only:
            s = code_only(s)
            if s is None:
                continue
        out, i, q = [], 0, None
        while i < len(s):
            ch = s[i]
            if in_block:
                if s.startswith("*/", i):
                    in_block = False
                    out.append("  ")
                    i += 2
                    continue
                out.append(" ")
                i += 1
                continue
            if q:
                out.append(ch)
                if ch == q:
                    q = None
                i += 1
                continue
            if ch in "'\"":
                q = ch
            elif dash_comments and s.startswith("--", i):
                break
            elif s.startswith("/*", i):
                in_block = True
                out.append("  ")
                i += 2
                continue
            out.append(ch)
            i += 1
        lm.add(n, "".join(out))
    return lm


def sql_statements(lm):
    text = lm.text()
    term = ";"
    start, q, i = 0, None, 0
    out = []
    m = re.search(r"--#SET\s+TERMINATOR\s+(\S)", text, re.I)
    if m:
        term = m.group(1)
    while i < len(text):
        ch = text[i]
        if q:
            if ch == q:
                q = None
        elif ch in "'\"":
            q = ch
        elif ch == term:
            out.append((start, text[start:i]))
            start = i + 1
        i += 1
    if text[start:].strip():
        out.append((start, text[start:]))
    res = []
    for off, s in out:
        lead = len(s) - len(s.lstrip())
        if s.strip():
            res.append((off + lead, s.strip()))
    return res


def _bare(name):
    name = name.strip().strip('"').upper()
    return name.split(".")[-1].strip('"')


_COLTYPE = re.compile(r'^("?[A-Z0-9_#@$]+"?)\s+((?:LONG\s+)?[A-Z]+(?:\s+(?:VARYING|PRECISION))?(?:\s*\([^)]*\))?'
                      r'(?:\s+FOR\s+\w+\s+DATA)?)(.*)$', re.I | re.S)


def parse_table_body(body, body_off, lm, rel):
    cols, pk, fks, uniques = [], [], [], []
    pos = 0
    for part in split_top(body):
        idx = body.find(part, pos)
        pos = idx + len(part) if idx >= 0 else pos
        line = lm.line_at(body_off + max(idx, 0)) if lm else None
        p = re.sub(r"\s+", " ", part.strip())
        up = p.upper()
        if not p:
            continue
        if up.startswith(("CONSTRAINT ", "PRIMARY KEY", "FOREIGN KEY", "UNIQUE", "CHECK")):
            m = re.search(r"PRIMARY\s+KEY\s*\(([^)]*)\)", up)
            if m:
                pk = [c.strip().strip('"') for c in m.group(1).split(",")]
            m = re.search(r"FOREIGN\s+KEY\s*\(([^)]*)\)\s*REFERENCES\s+(\S+?)\s*(?:\(([^)]*)\))?(?:\s|$)", up)
            if m:
                fks.append({"columns": [c.strip() for c in m.group(1).split(",")], "references": _bare(m.group(2)),
                            "ref_columns": [c.strip() for c in (m.group(3) or "").split(",") if c.strip()],
                            "line": line})
            m = re.match(r"(?:CONSTRAINT\s+\S+\s+)?UNIQUE\s*\(([^)]*)\)", up)
            if m:
                uniques.append([c.strip() for c in m.group(1).split(",")])
            continue
        m = _COLTYPE.match(p)
        if not m:
            continue
        rest = m.group(3).upper()
        col = {"name": m.group(1).strip('"').upper(), "type": re.sub(r"\s+", " ", m.group(2).upper()),
               "nullable": "NOT NULL" not in rest, "line": line}
        d = re.search(r"\bDEFAULT\s+('[^']*'|\S+)", rest)
        if "WITH DEFAULT" in rest or d:
            col["default"] = d.group(1) if d else "WITH DEFAULT"
        if "PRIMARY KEY" in rest:
            pk = [col["name"]]
        r = re.search(r"REFERENCES\s+(\S+?)\s*(?:\(([^)]*)\))?(?:\s|$)", rest)
        if r:
            fks.append({"columns": [col["name"]], "references": _bare(r.group(1)),
                        "ref_columns": [c.strip() for c in (r.group(2) or "").split(",") if c.strip()], "line": line})
        if "GENERATED" in rest:
            col["generated"] = True
        cols.append(col)
    return cols, pk, fks, uniques


def parse_ddl(lines, rel):
    lm = _sql_text(lines)
    out = {"tables": [], "indexes": [], "views": [], "aliases": [], "procedures": [], "triggers": [],
           "tablespaces": [], "sequences": [], "alters": [], "grants": 0, "unrecognised": 0}
    for off, st in sql_statements(lm):
        line = lm.line_at(off)
        up = re.sub(r"\s+", " ", st.upper())
        m = re.match(r"CREATE (?:GLOBAL TEMPORARY |AUXILIARY )?TABLE ([A-Z0-9_#@$.\"]+)\s*", up)
        if m:
            p = st.find("(")
            body, cols, pk, fks, uq = "", [], [], [], []
            if p >= 0 and "AUXILIARY" not in up[:30]:
                e = matching_paren(st, p)
                body = st[p + 1:e if e > 0 else len(st)]
                cols, pk, fks, uq = parse_table_body(body, off + p + 1, lm, rel)
            ts = re.search(r"\)\s*IN\s+([A-Z0-9_#@$.]+)", up)
            out["tables"].append(fact(rel, line, name=_bare(m.group(1)), qualified=m.group(1).strip('"'),
                                      columns=cols, primary_key=pk, foreign_keys=fks, unique=uq,
                                      tablespace=ts.group(1) if ts else None, source="ddl"))
            continue
        m = re.match(r"CREATE (UNIQUE )?INDEX (\S+) ON (\S+?)\s*\((.*?)\)", up)
        if m:
            cols = []
            for c in m.group(4).split(","):
                w = c.split()
                if w:
                    cols.append({"name": w[0].strip('"'), "order": w[1] if len(w) > 1 else "ASC"})
            out["indexes"].append(fact(rel, line, name=_bare(m.group(2)), table=_bare(m.group(3)),
                                       unique=bool(m.group(1)), columns=cols, clustered=" CLUSTER" in up))
            continue
        m = re.match(r"CREATE (?:OR REPLACE )?VIEW (\S+?)\s*(?:\([^)]*\))?\s*AS (.*)$", up)
        if m:
            tabs = set(_bare(t) for t in re.findall(r"\bJOIN\s+([A-Z0-9_#@$.\"]+)", m.group(2)))
            for fm in re.finditer(r"\bFROM\s+(.*?)(?=\bWHERE\b|\bGROUP\b|\bORDER\b|\bJOIN\b|\bUNION\b|\)|$)", m.group(2)):
                for part in fm.group(1).split(","):
                    w = part.split()
                    if w and re.fullmatch(r"[A-Z0-9_#@$.\"]+", w[0]):
                        tabs.add(_bare(w[0]))
            tabs = sorted(tabs)
            out["views"].append(fact(rel, line, name=_bare(m.group(1)), tables=tabs))
            continue
        m = re.match(r"CREATE (?:PUBLIC )?(?:ALIAS|SYNONYM) (\S+) FOR (?:TABLE )?(\S+)", up)
        if m:
            out["aliases"].append(fact(rel, line, name=_bare(m.group(1)), target=_bare(m.group(2))))
            continue
        m = re.match(r"CREATE (?:OR REPLACE )?(PROCEDURE|FUNCTION) (\S+?)\s*(?:\(|\s|$)", up)
        if m:
            ext = re.search(r"EXTERNAL NAME\s+'?([A-Z0-9#@$]+)'?", up)
            lang = re.search(r"LANGUAGE\s+(\w+)", up)
            out["procedures"].append(fact(rel, line, kind=m.group(1), name=_bare(m.group(2)),
                                          external_name=ext.group(1) if ext else None,
                                          language=lang.group(1) if lang else None))
            continue
        m = re.match(r"CREATE TRIGGER (\S+) .*? ON (\S+)", up)
        if m:
            out["triggers"].append(fact(rel, line, name=_bare(m.group(1)), table=_bare(m.group(2))))
            continue
        m = re.match(r"CREATE (?:LARGE |LOB )?TABLESPACE (\S+)(?: IN (\S+))?", up)
        if m:
            out["tablespaces"].append(fact(rel, line, name=m.group(1), database=m.group(2)))
            continue
        m = re.match(r"CREATE SEQUENCE (\S+)", up)
        if m:
            out["sequences"].append(fact(rel, line, name=_bare(m.group(1))))
            continue
        m = re.match(r"ALTER TABLE (\S+) (.*)$", up)
        if m:
            a = fact(rel, line, table=_bare(m.group(1)), action=m.group(2)[:200])
            pk = re.search(r"PRIMARY KEY\s*\(([^)]*)\)", up)
            if pk:
                a["primary_key"] = [c.strip() for c in pk.group(1).split(",")]
            fk = re.search(r"FOREIGN KEY\s*\(([^)]*)\)\s*REFERENCES\s+(\S+?)\s*(?:\(|\s|$)", up)
            if fk:
                a["foreign_key"] = {"columns": [c.strip() for c in fk.group(1).split(",")],
                                    "references": _bare(fk.group(2))}
            out["alters"].append(a)
            continue
        if up.startswith(("GRANT", "REVOKE")):
            out["grants"] += 1
            continue
        if up.startswith(("COMMIT", "SET ", "DROP", "COMMENT", "LABEL", "CREATE DATABASE", "CREATE STOGROUP",
                          "CONNECT", "--")):
            continue
        out["unrecognised"] += 1
    for a in out["alters"]:
        for t in out["tables"]:
            if t["name"] == a["table"]:
                if a.get("primary_key") and not t["primary_key"]:
                    t["primary_key"] = a["primary_key"]
                if a.get("foreign_key"):
                    t["foreign_keys"].append(dict(a["foreign_key"], ref_columns=[], line=a["line"]))
    return out


def _cobol_area(s):
    if len(s) >= 7 and s[6] in "*/":
        return None
    return s[7:72] if len(s) > 7 else ""


def parse_dclgen(lines, rel, cobol=True):
    """EXEC SQL DECLARE <table> TABLE (...) and, for COBOL, the host structure after it."""
    lm = _sql_text(lines, code_only=_cobol_area if cobol else None)
    text = lm.text()
    tables = []
    for m in re.finditer(r"EXEC\s+SQL\s+DECLARE\s+([A-Z0-9_#@$.\"]+)\s+TABLE\s*\(", text, re.I):
        p = m.end() - 1
        e = matching_paren(text, p)
        if e < 0:
            continue
        cols, pk, fks, _ = parse_table_body(text[p + 1:e], p + 1, lm, rel)
        t = fact(rel, lm.line_at(m.start()), name=_bare(m.group(1)), qualified=m.group(1).strip('"').upper(),
                 columns=cols, primary_key=pk, foreign_keys=fks, source="dclgen")
        if cobol:
            after = text[e:]
            hm = re.search(r"(?<![\w-])01\s+([A-Z0-9-]+)\s*\.", after, re.I)
            if hm:
                t["host_structure"] = hm.group(1).upper()
                seg = after[hm.end():]
                nxt = re.search(r"(?<![\w-])01\s+[A-Z0-9-]+", seg, re.I)
                seg = seg[:nxt.start()] if nxt else seg
                hv = []
                for v in re.finditer(r"(?<![\w-])(\d{1,2})\s+([A-Z0-9-]+)(?:\s+PIC(?:TURE)?\s+(?:IS\s+)?"
                                     r"([^\s.]+(?:\.\d+)?)([^.]*)\.|\s*\.)", seg, re.I):
                    hv.append({"level": int(v.group(1)), "name": v.group(2).upper(),
                               "pic": (v.group(3) or "").upper() or None,
                               "usage": (v.group(4) or "").strip().upper() or None,
                               "line": lm.line_at(e + hm.end() + v.start())})
                t["host_variables"] = hv
        tables.append(t)
    hdr = None
    for n, raw in enumerate(lines, 1):
        mm = re.search(r"DCLGEN\s+TABLE\s*\(\s*([A-Z0-9_#@$.\"]+)\s*\)", raw, re.I)
        if mm:
            hdr = fact(rel, n, table=_bare(mm.group(1)))
            break
    return {"tables": tables, "header": hdr}


# ---------------------------------------------------------------------------
# IMS DBD, PSB and stage-1 gen (APPLCTN / TRANSACT).

def _first(v):
    p = unparen(v)
    return p[0].upper() if p else None


def parse_ims(lines, rel):
    dbds, psbs, appls, trans = [], [], [], []
    dbd = psb = seg = pcb = None
    appl = None
    for st in asm_statements(lines):
        op = st["op"]
        pos, kw = asm_kw(st)
        if op == "DBD":
            acc = [a.upper() for a in unparen(kw.get("ACCESS"))]
            dbd = fact(rel, st["line"], name=_first(kw.get("NAME")), access=acc[0] if acc else None,
                       method=acc[1] if len(acc) > 1 else None, datasets=[], segments=[], lchild=[])
            dbds.append(dbd)
            seg = None
        elif op in ("DATASET", "AREA") and dbd is not None:
            dbd["datasets"].append(fact(rel, st["line"], dd=(kw.get("DD1") or kw.get("DD") or "").upper() or None,
                                        device=kw.get("DEVICE")))
        elif op == "SEGM" and dbd is not None:
            parent = kw.get("PARENT", "0")
            pp = unparen(parent)
            pname = None
            if pp and pp[0] != "0":
                pname = _first(pp[0]) if pp[0].startswith("(") else pp[0].upper()
            byt = [to_int(b) for b in unparen(kw.get("BYTES"))]
            seg = fact(rel, st["line"], name=_first(kw.get("NAME")), parent=pname,
                       bytes=byt[0] if byt else None, fields=[], xdfld=[])
            if len(byt) > 1:
                seg["min_bytes"] = byt[1]
            dbd["segments"].append(seg)
        elif op == "FIELD" and seg is not None:
            nm = [x.upper() for x in unparen(kw.get("NAME"))]
            seg["fields"].append(fact(rel, st["line"], name=nm[0] if nm else None, seq="SEQ" in nm,
                                      unique=("M" not in nm) if "SEQ" in nm else None, bytes=to_int(kw.get("BYTES")),
                                      start=to_int(kw.get("START")), type=kw.get("TYPE")))
        elif op == "LCHILD" and dbd is not None:
            nm = [x.upper() for x in unparen(kw.get("NAME"))]
            dbd["lchild"].append(fact(rel, st["line"], segment=nm[0] if nm else None,
                                      dbd=nm[1] if len(nm) > 1 else None, ptr=kw.get("PTR"),
                                      index_field=kw.get("INDEX")))
        elif op == "XDFLD" and seg is not None:
            seg["xdfld"].append(fact(rel, st["line"], name=(kw.get("NAME") or "").upper(),
                                     srch=kw.get("SRCH"), segment=kw.get("SEGMENT")))
        elif op == "PCB":
            if psb is None:
                psb = fact(rel, st["line"], name=None, lang=None, pcbs=[])
                psbs.append(psb)
            typ = (kw.get("TYPE") or "DB").upper()
            pcb = fact(rel, st["line"], type=typ, label=st["label"],
                       dbd=(kw.get("DBDNAME") or (kw.get("NAME") if typ in ("DB", "GSAM") else None) or
                            (pos[0] if pos else "") or "").upper() or None,
                       lterm=(kw.get("LTERM") or (kw.get("NAME") if typ == "TP" else None) or "").upper() or None,
                       procopt=kw.get("PROCOPT"), keylen=to_int(kw.get("KEYLEN")),
                       procseq=(kw.get("PROCSEQ") or "").upper() or None,
                       pcbname=(kw.get("PCBNAME") or "").upper() or None, sensegs=[])
            psb["pcbs"].append(pcb)
        elif op == "SENSEG" and pcb is not None:
            pcb["sensegs"].append(fact(rel, st["line"], name=(kw.get("NAME") or "").upper(),
                                       parent=(kw.get("PARENT") or "0").upper(), procopt=kw.get("PROCOPT")))
        elif op == "PSBGEN":
            if psb is None:
                psb = fact(rel, st["line"], name=None, lang=None, pcbs=[])
                psbs.append(psb)
            psb["name"] = (kw.get("PSBNAME") or "").upper() or psb["name"]
            psb["lang"] = kw.get("LANG")
            psb["psbgen_line"] = st["line"]
            psb = pcb = None
        elif op == "APPLCTN":
            appl = fact(rel, st["line"], psb=(kw.get("PSB") or kw.get("GPSB") or "").upper() or None,
                        pgmtype=kw.get("PGMTYPE"))
            appls.append(appl)
        elif op == "TRANSACT":
            codes = [c.upper() for c in unparen(kw.get("CODE"))]
            for c in codes:
                trans.append(fact(rel, st["line"], code=c, psb=appl["psb"] if appl else None))
    base = os.path.splitext(os.path.basename(rel))[0].upper()
    for p in psbs:
        p["name"] = p["name"] or base
    for d in dbds:
        d["name"] = d["name"] or base
    return {"dbds": dbds, "psbs": psbs, "applications": appls, "transactions": trans}


# ---------------------------------------------------------------------------
# MQSC object definitions.

MQ_TYPES = {"QLOCAL": "QLOCAL", "QL": "QLOCAL", "QREMOTE": "QREMOTE", "QR": "QREMOTE", "QALIAS": "QALIAS",
            "QA": "QALIAS", "QMODEL": "QMODEL", "QM": "QMODEL", "PROCESS": "PROCESS", "PRO": "PROCESS",
            "CHANNEL": "CHANNEL", "CHL": "CHANNEL", "NAMELIST": "NAMELIST", "NL": "NAMELIST", "TOPIC": "TOPIC",
            "SUB": "SUB", "QUEUE": "QUEUE"}


def parse_mqsc(lines, rel):
    objs, cur, start = [], "", None

    def flush(text, line):
        toks = paren_keywords(text)
        if len(toks) < 2 or toks[0][0] not in ("DEFINE", "DEF", "ALTER"):
            return
        typ = MQ_TYPES.get(toks[1][0] or "")
        if not typ or toks[1][1] is None:
            return
        attrs = {k: unquote(v) if v is not None else "YES" for k, v, _ in toks[2:] if k}
        o = fact(rel, line, type=typ, name=unquote(toks[1][1]).upper())
        for k in ("DESCR", "INITQ", "PROCESS", "TRIGTYPE", "BOQNAME", "USAGE", "TARGET", "TARGQ", "RNAME",
                  "RQMNAME", "XMITQ", "APPLICID", "APPLTYPE", "USERDATA", "CHLTYPE", "CONNAME"):
            if k in attrs:
                o[k.lower()] = attrs[k]
        if "TRIGGER" in attrs:
            o["trigger"] = True
        objs.append(o)
    # z/OS initialization input and CSQUTIL records use columns 1-72; 73-80 may hold sequence numbers.
    texts = [strip_eol(raw) for raw in lines]
    seqnum = any(len(t) == 80 and t[72:].isdigit() for t in texts)
    keep_blanks = False
    for n, t in enumerate(texts, 1):
        s = (t[:72] if seqnum else t).rstrip()
        if not s.strip() or s.lstrip().startswith(("*", "#")):
            continue
        if start is None:
            start = n
        piece = s if cur and keep_blanks else s.lstrip()
        # '+' continues at the first non-blank of the next line, '-' at its column 1; what precedes
        # the continuation character is kept as is, so a name split across lines stays one name.
        if s.endswith(("+", "-")):
            keep_blanks = s.endswith("-")
            cur += piece[:-1]
            continue
        cur += piece
        flush(cur, start)
        cur, start = "", None
    if cur:
        flush(cur, start)
    return {"objects": objs}


# ---------------------------------------------------------------------------
# Scheduler exports.

def _line_index(lines, pattern):
    rx = re.compile(pattern, re.I)
    return [n for n, raw in enumerate(lines, 1) if rx.search(raw)]


def parse_controlm(lines, rel):
    text = "".join(lines)
    jobs = []
    if text.lstrip().startswith(("{", "[")):
        try:
            data = json.loads(text)
        except ValueError:
            return {"jobs": [], "error": "invalid JSON"}

        def walk(node, folder):
            if not isinstance(node, dict):
                return
            for k, v in node.items():
                if not isinstance(v, dict):
                    continue
                typ = str(v.get("Type", ""))
                if typ.startswith("Job"):
                    ins, outs = [], []
                    for sub in v.values():
                        if isinstance(sub, dict) and sub.get("Type") in ("WaitForEvents", "AddEvents", "DeleteEvents"):
                            evs = [e.get("Event") for e in sub.get("Events", []) if isinstance(e, dict)]
                            (ins if sub["Type"] == "WaitForEvents" else outs).extend(
                                {"name": e, "sign": "-" if sub["Type"] == "DeleteEvents" else "+"} for e in evs if e)
                    when = v.get("When") if isinstance(v.get("When"), dict) else {}
                    lines_hit = _line_index(lines, r'"%s"\s*:' % re.escape(k))
                    jobs.append(fact(rel, lines_hit[0] if lines_hit else 1, name=k.upper(),
                                     member=str(v.get("MemName") or v.get("FileName") or k).upper(),
                                     application=v.get("Application"), folder=folder, task_type=typ,
                                     schedule={kk: when[kk] for kk in ("WeekDays", "MonthDays", "Months", "FromTime",
                                                                       "ToTime", "DaysRelation") if kk in when} or None,
                                     in_conditions=[{"name": x["name"]} for x in ins],
                                     out_conditions=outs, scheduler="control-m"))
                elif typ.startswith("Folder") or typ.startswith("SimpleFolder") or typ.startswith("SubFolder"):
                    walk(v, k)
        walk(data, None)
        return {"jobs": jobs}
    try:
        root = ET.fromstring(text)
    except ET.ParseError as e:
        return {"jobs": [], "error": "XML parse error: %s" % e}
    job_lines = _line_index(lines, r"<JOB\b")
    k = 0
    parents = {c: p for p in root.iter() for c in p}
    for el in root.iter():
        if el.tag.upper() != "JOB":
            continue
        line = job_lines[k] if k < len(job_lines) else 1
        k += 1
        a = {kk.upper(): vv for kk, vv in el.attrib.items()}
        folder = None
        p = parents.get(el)
        while p is not None and folder is None:
            pa = {kk.upper(): vv for kk, vv in p.attrib.items()}
            folder = pa.get("FOLDER_NAME") or pa.get("TABLE_NAME") or pa.get("JOBNAME")
            p = parents.get(p)
        ins, outs, shouts, ons = [], [], [], []
        for c in el:
            t = c.tag.upper()
            ca = {kk.upper(): vv for kk, vv in c.attrib.items()}
            if t == "INCOND":
                ins.append({"name": ca.get("NAME"), "odate": ca.get("ODATE"), "and_or": ca.get("AND_OR")})
            elif t == "OUTCOND":
                sign = ca.get("SIGN", "ADD").upper()
                outs.append({"name": ca.get("NAME"), "sign": "-" if sign in ("DEL", "-", "DELETE") else "+"})
            elif t == "SHOUT":
                shouts.append({"when": ca.get("WHEN"), "dest": ca.get("DEST")})
            elif t == "ON":
                ons.append({"code": ca.get("CODE"), "stmt": ca.get("STMT")})
        sched = {kk.lower(): a[kk] for kk in ("DAYS", "WEEKDAYS", "DAYSCAL", "WEEKSCAL", "CONFCAL", "TIMEFROM",
                                               "TIMETO", "CYCLIC", "INTERVAL", "DATE", "RETRO", "MAXWAIT") if a.get(kk)}
        months = [m for m in ("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
                  if a.get(m) == "1"]
        if months and len(months) < 12:
            sched["months"] = months
        jobs.append(fact(rel, line, name=(a.get("JOBNAME") or a.get("MEMNAME") or "").upper(),
                         member=(a.get("MEMNAME") or a.get("JOBNAME") or "").upper(),
                         application=a.get("APPLICATION"), sub_application=a.get("SUB_APPLICATION"),
                         folder=folder, task_type=a.get("TASKTYPE"), memlib=a.get("MEMLIB"),
                         schedule=sched or None, in_conditions=ins, out_conditions=outs,
                         on_codes=ons or None, shouts=shouts or None, scheduler="control-m"))
    return {"jobs": jobs}


_CA7_JOB = re.compile(r"\b(?:JOB|JOBNAME|JOBN|JOB-NAME)\s*[=:(]\s*([A-Z0-9#@$]{1,8})", re.I)
_CA7_PRED = re.compile(r"\b(?:PRED(?:JOB)?|PRED-JOB|PJOB|REQJOB|DEPJOB|AFTER)\s*[=:(]\s*([A-Z0-9#@$]{1,8})", re.I)
_CA7_TRIG = re.compile(r"\b(?:TRGID|TRGD-JOB|TRIGGERS?|TJOB|TRGJOB|NXTJOB|NEXTJOB)\s*[=:(]\s*([A-Z0-9#@$]{1,8})", re.I)
_CA7_DSN = re.compile(r"\b(?:DSN|DSNAME)\s*[=:(]\s*([A-Z0-9#@$.]+)", re.I)
_CA7_CMD = re.compile(r"^/?(DBM|DB\.\d(\.\d)?|JOB|JOBCONN|SCHD|TRGR|JTRG|DTRG|NTRG|DSN|NWK|LJOB|LSCHD|LREQ|LTRG|"
                      r"LJCL|PRINT|SAVE|EXIT|END|LOGOFF)(,[A-Z]+)*\s*$", re.I)
_CA7_SCHED = re.compile(r"\b(SCHID|SCAL|CALENDAR|DOTM|LDTM|SBTM|DUETM|LEADTM|DAILY|WEEKLY|MONTHLY|ANNUAL|"
                        r"WDAY|MDAY|DAYS|TIME)\b(?:\s*[=:(]\s*([A-Z0-9#@$.,/ -]{1,40}?)(?:\)|,|\s|$))?", re.I)


def parse_ca7(lines, rel):
    """Keyword-level extraction from CA-7 text (batch terminal input or listings).

    CA-7 exports have no single layout, so this reads documented keywords line by
    line and reports how many statements it could not interpret."""
    jobs, current, unparsed = {}, None, 0
    for n, raw in enumerate(lines, 1):
        s = strip_eol(raw)
        t = s.strip()
        if not t or t.startswith(("*", "/*", "#", "--")):
            continue
        if _CA7_CMD.match(t):
            continue
        hit = False
        m = _CA7_JOB.search(t)
        if not m:
            m2 = re.match(r"^(?:ADD|UPD|REPL|DD),([A-Z0-9#@$]{1,8})\b", t, re.I)
            m = m2
        if m:
            name = m.group(1).upper()
            current = jobs.setdefault(name, fact(rel, n, name=name, member=name, predecessors=[], triggers=[],
                                                 dataset_triggers=[], schedule={}, scheduler="ca-7"))
            hit = True
        if current is not None:
            for p in _CA7_PRED.findall(t):
                if p.upper() != current["name"]:
                    current["predecessors"].append({"job": p.upper(), "line": n})
                    hit = True
            for p in _CA7_TRIG.findall(t):
                current["triggers"].append({"job": p.upper(), "line": n})
                hit = True
            if re.search(r"\b(TRGR|TRIGGER|JOBCONN|DSN\s*TRIG)", t, re.I):
                for d in _CA7_DSN.findall(t):
                    current["dataset_triggers"].append({"dsn": d.upper(), "line": n})
                    hit = True
            for k, v in _CA7_SCHED.findall(t):
                current["schedule"].setdefault(k.upper(), (v or "").strip() or True)
                hit = True
        if not hit:
            unparsed += 1
    out = list(jobs.values())
    for j in out:
        if not j["schedule"]:
            j["schedule"] = None
    return {"jobs": out, "unparsed_lines": unparsed}


# ---------------------------------------------------------------------------
# Assembler programs.

MVS_CALL_MACROS = ("CALL", "LINK", "XCTL", "LOAD", "ATTACH", "DELETE")


def scan_asm(lines, rel, macro_names=()):
    facts = {"copybooks": [], "calls": [], "dynamic_calls": [], "macros": [], "cics_commands": [], "entries": []}
    loc, pid, pid_line, options = 0, None, 1, []
    for n, raw in enumerate(lines, 1):
        if raw.upper().startswith("*PROCESS"):
            options.append(fact(rel, n, source="*PROCESS", options=raw[8:].strip()[:200]))
        if raw.strip() and not raw.startswith(("*", ".*")):
            loc += 1
    macro_set = set(macro_names)
    for st in asm_statements(lines):
        op, ops = st["op"], st["operands"]
        if op in ("CSECT", "RSECT", "START") and pid is None and st["label"]:
            pid, pid_line = st["label"], st["line"]
        elif op == "ENTRY":
            for e in split_top(ops):
                if re.fullmatch(r"[A-Z0-9#@$]+", e.upper()):
                    facts["entries"].append(fact(rel, st["line"], name=e.upper()))
        elif op == "COPY":
            facts["copybooks"].append(fact(rel, st["line"], name=ops.split(",")[0].upper()))
        elif op in MVS_CALL_MACROS:
            pos, kw = keyword_params(split_top(ops))
            target = None
            if op == "CALL" and pos:
                target = pos[0]
            elif "EP" in kw:
                target = kw["EP"]
            elif "EPLOC" in kw:
                facts["dynamic_calls"].append(fact(rel, st["line"], name=kw["EPLOC"].upper(), verb=op))
                continue
            if target and re.fullmatch(r"\(?[A-Z0-9#@$]+\)?", target.upper()) and not target.startswith("("):
                if op != "DELETE":
                    facts["calls"].append(fact(rel, st["line"], name=target.upper(), verb=op))
        elif op == "EXEC" and ops.upper() == "CICS":
            facts["cics_commands"].append(fact(rel, st["line"], name="EXEC CICS"))
        if op in macro_set:
            facts["macros"].append(fact(rel, st["line"], name=op))
    return {"program_id": pid or os.path.splitext(os.path.basename(rel))[0].upper(), "line": pid_line, "loc": loc,
            "facts": facts, "compile_options": options}


# ---------------------------------------------------------------------------
# Content sniffing for members whose extension or folder does not say what they are.

SNIFFERS = [
    ("jcl", re.compile(r"^//[A-Z0-9#@$]+\s+JOB\b", re.M)),
    ("jcl_proc", re.compile(r"^//[A-Z0-9#@$]*\s+(PROC|EXEC)\b", re.M)),
    ("bms", re.compile(r"\bDFHMSD\b")),
    ("ims_dbd", re.compile(r"^\S*\s+DBD\s+NAME=", re.M)),
    ("ims_psb", re.compile(r"^\S*\s+(PCB\s+TYPE=|PSBGEN\b)", re.M)),
    ("ims_gen", re.compile(r"^\S*\s+(APPLCTN|TRANSACT)\s", re.M)),
    ("idcams", re.compile(r"^\s*(DEFINE|DEF)\s+(CLUSTER|CL|ALTERNATEINDEX|AIX|PATH|GENERATIONDATAGROUP|GDG|"
                          r"NONVSAM)\b", re.M)),
    ("cics_csd", re.compile(r"^\s*(DEFINE|DEF)\s+(TRANSACTION|TRANS|PROGRAM|PROG|MAPSET|FILE|TDQUEUE|TDQ|"
                            r"TSMODEL)\s*\(", re.M)),
    ("mqsc", re.compile(r"^\s*(DEFINE|DEF)\s+(QLOCAL|QL|QREMOTE|QR|QALIAS|QA|QMODEL|QM|CHANNEL|CHL)\s*\(", re.M)),
    ("catalog_listing", re.compile(r"^[01 +-]?\s*(CLUSTER|NONVSAM|GDG BASE|AIX)\s+-{3,}|"
                                   r"IDCAMS\s+SYSTEM\s+SERVICES[\s\S]*\bLISTC(AT)?\b", re.M)),
    ("db2_ddl", re.compile(r"\bCREATE\s+(TABLE|UNIQUE\s+INDEX|INDEX|VIEW|TABLESPACE|DATABASE|PROCEDURE)\b")),
    ("db2_dclgen", re.compile(r"EXEC\s+SQL\s+DECLARE\s+\S+\s+TABLE\b")),
    ("scheduler_controlm", re.compile(r"<(DEFTABLE|SCHED_TABLE|SMART_FOLDER|FOLDER|TABLE)\b|<JOB\s[^>]*JOBNAME=|"
                                      r"\"Type\"\s*:\s*\"(Job|Folder|SimpleFolder)")),
    ("scheduler_ca7", re.compile(r"\bCA-?7\b|\bLJOB\b|\bSCHID\s*=|\bJOBCONN\b|\bTRGID\s*=|\bDEMAND,JOB=")),
    ("sort_control", re.compile(r"^\s+(SORT|MERGE)\s+FIELDS=|^\s+(INCLUDE|OMIT)\s+COND=|^\s+OUTFIL\b", re.M)),
    ("tso_control", re.compile(r"^\s*DSN\s+SYSTEM\s*\(|^\s*RUN\s+PROGRAM\s*\(", re.M)),
]


def sniff(text_head_upper):
    for kind, rx in SNIFFERS:
        if rx.search(text_head_upper):
            return kind
    return None
