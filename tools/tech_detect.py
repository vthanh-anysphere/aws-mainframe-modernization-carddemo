#!/usr/bin/env python3
"""Technology profile: which product the legacy system uses for each component.

Phase 1 must not assume a stack. For each category (batch job control,
schedulers, online monitors, data stores, messaging and file transfer, languages,
utilities, security, compiler and runtime) this module reports the products found
in the export, with file:line evidence, and the kit's support level for each:

  deep         parsed into structured facts that later phases use
  partial      some constructs parsed; the rest must be read by hand
  detected     members found and cited; their content is not parsed
  unsupported  no parser and no migration path in the kit; needs a specialist tool
               or a scoping decision

Evidence comes from facts inventory.py already extracted (programs, job steps,
CSD, DDL, DBD/PSB, MQSC, scheduler exports) and from line patterns for products
the kit has no parser for. Scheduler products come from the plug-in modules in
tools/schedulers/. Products with less than deep support are listed as gaps,
which tools/inventory_gate.py requires FINDINGS.md to name.

Stdlib only and deterministic. inventory.py calls profile() and render(); the
module is not meant to be run on its own.
"""
import re
from collections import defaultdict

import legacy_parsers as lp
import schedulers

LEVELS = ("deep", "partial", "detected", "unsupported")
LEVEL_TEXT = {
    "deep": "parsed deeply: structured facts the later phases use",
    "partial": "parsed partially: some constructs become facts, the rest must be read by hand",
    "detected": "detected only: members are found and cited, their content is not parsed",
    "unsupported": "not supported: no parser and no migration path in the kit; needs a specialist tool or a "
                   "scoping decision",
}
CATEGORIES = (
    ("batch", "Batch job control"),
    ("scheduler", "Job schedulers"),
    ("online", "Online transaction monitors"),
    ("data", "Data stores"),
    ("transfer", "Messaging and file transfer"),
    ("language", "Languages and 4GLs"),
    ("utility", "Utilities"),
    ("security", "Security"),
    ("build", "Compiler and runtime"),
)

# id: (name, categories, support, note). The name is what FINDINGS.md must use for a gap.
PRODUCTS = {
    "zos-jcl": ("z/OS JCL", ("batch",), "deep",
                "jobs, steps, PROCs with symbolic and DD overrides, DD/DSN/DISP, COND and IF/THEN/ELSE"),
    "jes2": ("JES2", ("batch",), "detected",
             "/*JOBPARM, /*ROUTE, /*OUTPUT and other JES2 statements are skipped by the JCL parser; they set "
             "system affinity, routing and output, not data flow"),
    "jes3": ("JES3", ("batch",), "detected",
             "//*MAIN, //*NET and other JES3 statements look like JCL comments and are skipped; //*NET job "
             "networks are dependencies the kit does not read"),
    "vse-jcl": ("VSE JCL", ("batch",), "unsupported",
                "z/VSE JCL (// JOB, // DLBL, // ASSGN, /&) and POWER statements; the JCL parser reads z/OS "
                "syntax only"),
    "tso-batch": ("TSO batch", ("batch",), "partial",
                  "IKJEFT01 steps: DSN RUN and BIND in SYSTSIN are parsed; other TSO commands are not"),
    "clist": ("CLIST", ("batch", "language"), "detected", "CLIST procedures are found; their logic is not parsed"),
    "rexx": ("REXX", ("batch", "language"), "detected", "REXX execs are found; their logic is not parsed"),
    "unix-shell": ("BPXBATCH", ("batch",), "detected", "z/OS UNIX shell steps; the scripts are not parsed"),
    "cics": ("CICS", ("online",), "deep",
             "EXEC CICS commands with LINK/XCTL/START targets, maps, files and queues; CSD; BMS maps"),
    "ims-tm": ("IMS TM", ("online",), "partial",
               "TRANSACT/APPLCTN, TP PCBs and message regions are parsed; message flow through the I/O PCB and "
               "region behaviour are not"),
    "mfs": ("IMS MFS", ("online",), "detected", "MFS screen formats (FMT, MSG, DFLD, MFLD) are found, not parsed"),
    "idms-dc": ("IDMS-DC", ("online",), "unsupported", "IDMS-DC maps and DC statements in COBOL"),
    "natural-online": ("Natural online", ("online",), "unsupported",
                       "Natural INPUT/REINPUT dialogs; whether they run under Com-plete, CICS or IMS is not "
                       "determinable from Natural source alone"),
    "ispf": ("ISPF", ("online",), "detected", "ISPF dialogs (ISPEXEC, ISPLINK) and panel source are found, not "
                                              "parsed"),
    "db2": ("Db2", ("data",), "deep", "DDL, DCLGEN, embedded SQL tables and operations, stored procedures"),
    "ims-db": ("IMS DB", ("data",), "partial",
               "DBD segments and fields, PSB PCBs and SENSEGs are parsed; DL/I call arguments (SSAs) are not "
               "decoded"),
    "vsam": ("VSAM", ("data",), "deep", "IDCAMS DEFINE and LISTCAT (keys, record sizes, AIX, PATH), SELECT clauses, "
                                        "CSD files"),
    "sequential": ("Sequential and GDG", ("data",), "deep", "sequential files, GDG bases and relative generations"),
    "idms": ("IDMS", ("data",), "unsupported", "IDMS network database DML (BIND RUN-UNIT, OBTAIN, FIND CALC)"),
    "adabas": ("ADABAS", ("data",), "unsupported", "ADABAS direct calls and ADARUN parameters"),
    "datacom": ("Datacom", ("data",), "unsupported", "Datacom/DB calls (DBNTRY) and utilities"),
    "mq": ("IBM MQ", ("transfer",), "partial",
           "MQI calls, CMQ copybooks and MQSC objects are parsed; queue names partly resolved by heuristics; "
           "message layouts are not mapped"),
    "connect-direct": ("Connect:Direct", ("transfer",), "detected",
                       "DMBATCH steps and process statements are found; the transfers are not parsed"),
    "ftp": ("FTP", ("transfer",), "detected", "FTP steps are found; the transfer commands are not parsed"),
    "xcom": ("XCOM", ("transfer",), "detected", "XCOM steps are found; the transfers are not parsed"),
    "cobol": ("COBOL", ("language",), "deep", "IBM fixed-format COBOL: data flow, calls, files, EXEC blocks"),
    "cobol-legacy": ("OS/VS COBOL", ("language",), "partial",
                     "pre-COBOL-85 statements (EXAMINE, TRANSFORM, EXHIBIT, READY TRACE, CURRENT-DATE register) "
                     "are scanned like other code, but their semantics must be rewritten by hand"),
    "cobol-mf": ("Micro Focus COBOL", ("language",), "partial",
                 "$SET directives or free-format source; the scanner assumes IBM fixed format"),
    "cobol-oo": ("OO COBOL", ("language",), "partial", "CLASS-ID and INVOKE are not modelled"),
    "pli": ("PL/I", ("language",), "partial",
            "calls, %INCLUDE, SQL and CICS are parsed; declarations are not mapped to records"),
    "assembler": ("Assembler", ("language",), "partial",
                  "CSECTs, entries, COPY, CALL/LINK/XCTL/LOAD macros and macro use are parsed; logic is not"),
    "natural": ("Natural", ("language",), "unsupported", "Software AG Natural source"),
    "easytrieve": ("Easytrieve", ("language",), "detected",
                   "Easytrieve programs and steps are found; their logic is not parsed"),
    "dfsort": ("DFSORT", ("utility",), "deep", "SORT, MERGE, INCLUDE/OMIT, INREC/OUTREC, OUTFIL and SUM are parsed"),
    "syncsort": ("SyncSort", ("utility",), "partial",
                 "control cards are parsed with DFSORT syntax; product-specific extensions and defaults are not "
                 "interpreted"),
    "sort-alias": ("PGM=SORT", ("utility",), "partial",
                   "control cards are parsed, but whether SORT invokes DFSORT or SyncSort is set by the "
                   "installation, and the products differ in extensions and defaults"),
    "icetool": ("ICETOOL", ("utility",), "partial", "TOOLIN operators (COPY, SELECT, SPLICE ...) are not parsed"),
    "idcams": ("IDCAMS", ("utility",), "deep", "DEFINE, REPRO, DELETE, BLDINDEX, LISTCAT and RC logic"),
    "iebgener": ("IEBGENER", ("utility",), "deep", "SYSUT1 to SYSUT2 copies"),
    "iebgener-edit": ("IEBGENER GENERATE", ("utility",), "partial",
                      "GENERATE/RECORD FIELD reformatting statements are not parsed"),
    "iebcopy": ("IEBCOPY", ("utility",), "detected", "COPY/SELECT statements are not parsed"),
    "iefbr14": ("IEFBR14", ("utility",), "deep", "allocation and deletion through DD statements"),
    "file-aid": ("File-AID", ("utility",), "detected", "File-AID steps are found; their control cards are not parsed"),
    "dfdss": ("ADRDSSU", ("utility",), "detected", "DFSMSdss dump/restore/copy statements are not parsed"),
    "db2-utilities": ("Db2 utilities", ("utility",), "partial",
                      "table names are taken from SYSIN SQL; utility semantics (LOAD, REORG, RUNSTATS) are not "
                      "modelled"),
    "racf": ("RACF", ("security",), "detected", "RACF commands and utilities are found; profiles are not parsed"),
    "acf2": ("ACF2", ("security",), "detected", "ACF2 commands and rules are found; rules are not parsed"),
    "top-secret": ("Top Secret", ("security",), "detected", "TSS commands are found; they are not parsed"),
    "saf": ("RACROUTE", ("security",), "detected",
            "SAF calls are product-neutral: they show the code checks access, not which product answers"),
    "cobol-options": ("COBOL compiler options", ("build",), "partial",
                      "CBL/PROCESS and compile-step options are captured verbatim; their effect on arithmetic and "
                      "calls (TRUNC, ARITH, NUMPROC, DYNAM) must be stated by hand"),
    "osvs-compiler": ("IKFCBL00", ("build",), "detected", "OS/VS COBOL compiler steps; options are not interpreted"),
    "pli-options": ("PL/I compiler options", ("build",), "partial", "*PROCESS and compile options captured verbatim"),
    "le-runtime": ("LE runtime options", ("build",), "partial",
                   "CEEOPTS and CEEXOPT options are captured as text; their effect is not interpreted"),
    "le-services": ("LE callable services", ("build",), "partial",
                    "CEE* calls are recorded as system references; their semantics (dates, conditions, storage) "
                    "must be reproduced by hand"),
    "db2-bind": ("Db2 BIND", ("build",), "partial",
                 "plans, packages and members are captured; isolation, qualifier and other bind options are not "
                 "interpreted"),
    "cics-translator": ("CICS translator", ("build",), "partial", "translator options are captured verbatim"),
    "binder": ("Binder", ("build",), "deep", "link-edit NAME, ENTRY, ALIAS, INCLUDE and MODE statements"),
}

STEP_PRODUCTS = {
    "IKJEFT01": "tso-batch", "IKJEFT1A": "tso-batch", "IKJEFT1B": "tso-batch", "IRXJCL": "rexx",
    "BPXBATCH": "unix-shell", "DFHCSDUP": "cics",
    "SORT": "sort-alias", "ICEMAN": "dfsort", "DFSORT": "dfsort", "ICETOOL": "icetool", "SYNCSORT": "syncsort",
    "SYNCTOOL": "syncsort", "SYNCGENR": "syncsort", "IEBGENER": "iebgener", "ICEGENER": "iebgener",
    "IDCAMS": "idcams", "IEBCOPY": "iebcopy", "IEFBR14": "iefbr14", "ADRDSSU": "dfdss", "FILEAID": "file-aid",
    "DSNUTILB": "db2-utilities", "DSNTIAUL": "db2-utilities", "DSNTEP2": "db2-utilities", "DSNTEP4": "db2-utilities",
    "DSNTIAD": "db2-utilities", "CSQUTIL": "mq", "FTP": "ftp", "EZAFTPAO": "ftp", "DMBATCH": "connect-direct",
    "XCOMJOB": "xcom", "EZTPA00": "easytrieve", "ADARUN": "adabas", "DBUTLTY": "datacom",
    "IRRDBU00": "racf", "IRRUT100": "racf", "IRRUT200": "racf", "IRRUT400": "racf", "ICHDSM00": "racf",
    "ACFBATCH": "acf2", "IGYCRCTL": "cobol-options", "IKFCBL00": "osvs-compiler", "IBMZPLI": "pli-options",
    "IEL1AA": "pli-options", "DSNHPC": "db2-bind", "DSNHPSM": "db2-bind", "DFHECP1$": "cics-translator",
    "DFHEAP1$": "cics-translator", "DFHEPP1$": "cics-translator", "IEWL": "binder", "HEWL": "binder",
    "IEWBLINK": "binder", "HEWLH096": "binder", "IEWLDRGO": "binder",
}
BUILD_KINDS = {"compile": None, "compile-cobol": "cobol-options", "compile-pli": "pli-options",
               "db2-bind": "db2-bind", "db2-precompile": "db2-bind", "cics-translate": "cics-translator",
               "link": "binder"}

# (product, line classes, pattern). Line classes: cobol (code area of COBOL source and copybooks), cobolraw
# (whole COBOL line), jcl (// statements), jclcomment (//*), jes (/* lines), instream (other lines of a JCL
# member), asm (Assembler-format members), pli, text (members that are not programs or JCL), head (first
# non-blank line of a text member).
VSE_PATTERN = r"^// (JOB|ASSGN|DLBL|EXTENT|TLBL|LIBDEF|OPTION|UPSI)\s|^/&\s*$|^\* \$\$ (JOB|EOJ|LST|PUN)\b"
RULES = [
    ("jes2", ("jes",), r"^/\*(JOBPARM|ROUTE|OUTPUT|PRIORITY|MESSAGE|NOTIFY|SETUP|SIGNOFF|SIGNON|XEQ|XMIT|NETACCT)\b"),
    ("jes3", ("jclcomment",), r"^//\*(MAIN|NET|ROUTE|FORMAT|PROCESS|DATASET|ENDDATASET|ENDPROCESS|OPERATOR|PAUSE|"
                              r"NETACCT|SIGNON|SIGNOFF)\b"),
    ("vse-jcl", ("jcl", "instream", "text"), VSE_PATTERN),
    ("clist", ("head",), r"^\s*PROC\s+\d+\b"),
    ("clist", ("text",), r"^\s*CONTROL\s+(NO)?(LIST|MSG|CONLIST|SYMLIST|FLUSH|PROMPT)\b|^\s*SET\s+&[A-Z]"),
    ("rexx", ("head",), r"/\*.*\bREXX\b"),
    ("rexx", ("text",), r"^\s*ADDRESS\s+(TSO|MVS|LINKMVS|ATTCHMVS|DSNREXX|SYSCALL|ISPEXEC)\b"),
    ("ispf", ("text", "instream", "cobol", "pli"), r"\bISPEXEC\b|['\"]ISPLINK['\"]|^\s*ISPSTART\b"),
    ("ispf", ("text",), r"^\)(ATTR|BODY|PROC|INIT|REINIT|MODEL)\b"),
    ("mfs", ("text", "asm"), r"^\S*\s+(DFLD|MFLD)\s|^\S*\s+MSG\s+TYPE=(INPUT|OUTPUT)|^\S*\s+DEV\s+TYPE=|"
                             r"^\S+\s+FMT\s*$"),
    ("idms", ("cobol",), r"(?<![\w-])(BIND\s+RUN-UNIT|FIND\s+CALC|OBTAIN\s+(CALC|NEXT|PRIOR|FIRST|LAST|OWNER|"
                         r"CURRENT)|READY\s+[A-Z0-9-]+\s+USAGE-MODE|COPY\s+IDMS|IDMS-CONTROL\s+SECTION)\b"),
    ("idms-dc", ("cobol",), r"(?<![\w-])(MAP\s+(IN|OUT)\s+USING|DC\s+RETURN|TRANSFER\s+CONTROL|"
                            r"MODE\s+IS\s+IDMS-DC)\b"),
    ("adabas", ("cobol", "pli"), r"['\"](ADABAS|ADALNK|ADAUSER)['\"]"),
    ("adabas", ("instream", "text"), r"^\s*ADARUN\s+\S"),
    ("datacom", ("cobol", "pli"), r"['\"]DBNTRY['\"]"),
    ("natural", ("text",), r"^\s*(DEFINE\s+DATA\s+(LOCAL|PARAMETER|GLOBAL|INDEPENDENT)|END-DEFINE\b|"
                           r"END-(READ|FIND|HISTOGRAM)\b)|\bCALLNAT\s+'"),
    ("natural-online", ("text",), r"^\s*(INPUT\s+USING\s+MAP|REINPUT)\b"),
    ("easytrieve", ("text", "instream"), r"^\s*JOB\s+INPUT\b|^\s*FILE\s+[A-Z0-9#@$-]+\s+(FB|VB|F|V|U)\s*\("),
    ("connect-direct", ("instream", "text"), r"\bSNODE\s*=|^\s*SUBMIT\s+PROC\s*=|^\s*SIGNON\s+USERID\s*="),
    ("racf", ("instream", "text"), r"^\s*(ADDUSER|ALTUSER|DELUSER|ADDGROUP|ALTGROUP|DELGROUP|PERMIT|RDEFINE|RALTER|"
                                   r"RDELETE|ADDSD|ALTDSD|DELDSD|SETROPTS|LISTUSER|LISTDSD|LISTGRP|RLIST)\s+\S"),
    ("acf2", ("instream", "text"), r"^\s*SET\s+(LID\b|RULE\b|RESOURCE\s*\(|PROFILE\s*\(|CONTROL\s*\()|"
                                   r"^\s*\$KEY\s*\("),
    ("top-secret", ("instream", "text"), r"^\s*TSS\s+(CREATE|ADDTO|REMOVE|PERMIT|REVOKE|LIST|REPLACE|DELETE|"
                                         r"WHOOWNS|WHOHAS|MODIFY)\s*\("),
    ("saf", ("asm",), r"^\S*\s+RACROUTE\s"),
    ("cobol-legacy", ("cobol",), r"(?<![\w-])(EXAMINE|TRANSFORM|EXHIBIT)\s+[A-Z]|(?<![\w-])READY\s+TRACE\b|"
                                 r"(?<![\w-])REMARKS\s*\."),
    ("cobol-legacy", ("cobol",), r"(?<![\w-])(?<!FUNCTION )(?P<register>CURRENT-DATE|TIME-OF-DAY)(?![\w-])"),
    ("cobol-mf", ("cobolraw",), r"^(.{6})?\s*\$SET\b|^\s*>>\s*SOURCE\b"),
    ("cobol-oo", ("cobol",), r"(?<![\w-])CLASS-ID\s*\.|(?<![\w-])INVOKE\s+[A-Z]"),
    ("le-services", ("cobol", "pli"), r"(?<![\w-])CALL\s+['\"]?CEE[A-Z0-9]{2,5}\b"),
    ("le-runtime", ("asm",), r"^\S*\s+CEEXOPT\s"),
    ("le-runtime", ("jcl",), r"^//CEEOPTS\s+DD\b"),
    ("iebgener-edit", ("instream", "text"), r"^\s*(GENERATE\s+MAX|RECORD\s+FIELD\s*=)"),
    ("dfsort", ("text",), r"^\s*ICE\d{3}[IAE]\b"),
    ("syncsort", ("text",), r"^\s*WER\d{3}[IAE]\b"),
]
VSE_JCL = re.compile(VSE_PATTERN, re.M)
JCL_KINDS = {"jcl", "jcl_proc"}
COBOL_KINDS = {"cobol", "copybook"}
ASM_KINDS = {"assembler", "assembler_macro", "bms", "ims_dbd", "ims_psb", "ims_gen"}
SKIP_KINDS = {"data", "documentation", "empty"}
MAX_EVIDENCE = 5
DATA_NAME = re.compile(r"^.{0,6}\s*\d{1,2}\s+([A-Z][\w-]*)", re.I | re.M)


def _rules():
    rules = [(p, set(cls), re.compile(rx, re.I)) for p, cls, rx in RULES]
    for m in schedulers.modules():
        for rx, _desc in getattr(m, "JCL_MARKERS", []):
            rules.append((m.ID, {"jcl", "jclcomment", "instream"}, re.compile(rx.pattern, re.I)))
    by_cls = defaultdict(list)
    for r in rules:
        for c in r[1]:
            by_cls[c].append(r)
    prefilter = {c: re.compile("|".join("(?:%s)" % r[2].pattern for r in rs), re.I) for c, rs in by_cls.items()}
    return by_cls, prefilter


def _lines(kind, lines):
    """(line number, line class, text) for one member."""
    if kind in COBOL_KINDS:
        for n, raw in enumerate(lines, 1):
            line = raw.rstrip("\r\n").expandtabs(8)
            yield n, "cobolraw", line
            if (len(line) > 6 and line[6] in "*/") or line.lstrip().startswith("*>"):
                continue
            yield n, "cobol", line[6:72]
    elif kind in JCL_KINDS:
        for n, raw in enumerate(lines, 1):
            line = raw.rstrip("\r\n").expandtabs(8)[:72]
            cls = ("jclcomment" if line.startswith("//*") else "jcl" if line.startswith("//")
                   else "jes" if line.startswith("/*") else "instream")
            yield n, cls, line
    elif kind in ASM_KINDS:
        for n, raw in enumerate(lines, 1):
            line = raw.rstrip("\r\n").expandtabs(8)
            if not line.startswith(("*", ".*")):
                yield n, "asm", line[:72]
    elif kind == "pli":
        for n, raw in enumerate(lines, 1):
            yield n, "pli", raw.rstrip("\r\n")
    else:
        head = True
        for n, raw in enumerate(lines, 1):
            line = raw.rstrip("\r\n").expandtabs(8)
            if head and line.strip():
                head = False
                yield n, "head", line
            yield n, "text", line


def _all_steps(inv):
    for j in inv["jobs"]:
        stack = list(j["steps"]) + [s for p in j.get("procs", []) for s in p["steps"]]
        while stack:
            s = stack.pop(0)
            yield s
            stack[0:0] = s.get("expanded_steps", [])


def _step_product(step):
    prog = (step.get("program") or "").upper()
    if not prog:
        return None
    if prog == "DFSRRC00":
        region = (step.get("parm") or "").split(",")[0].strip().upper()
        return "ims-tm" if region in ("MSG", "IFP", "MPP") else "ims-db"
    if prog in STEP_PRODUCTS:
        return STEP_PRODUCTS[prog]
    if prog in lp.UTILITIES:
        return "util:" + prog
    return None


def _fact_evidence(inv):
    """(product, file, line, text) from facts inventory.py already extracted."""
    for j in inv["jobs"]:
        if j["kind"] in ("job", "proc"):
            yield "zos-jcl", j["file"], j["line"], "%s %s" % ("JOB" if j["kind"] == "job" else "PROC", j["job"])
    langs = {"cobol": "cobol", "pli": "pli", "assembler": "assembler"}
    for p in inv["programs"]:
        if p["language"] in langs:
            yield langs[p["language"]], p["file"], p["line"], "program " + p["program_id"]
        f = p["facts"]
        for key, prod, fmt in (("cics_commands", "cics", "EXEC CICS %s"), ("sql_tables", "db2", "EXEC SQL %s"),
                               ("ims_dli", "ims-db", "DL/I %s"), ("mq_calls", "mq", "CALL %s")):
            if f.get(key):
                yield prod, f[key][0]["file"], f[key][0]["line"], fmt % f[key][0]["name"]
        for s in f.get("file_selects", []):
            org = s.get("organization") or ""
            prod = "vsam" if org in ("INDEXED", "RELATIVE") else "sequential"
            yield prod, s["file"], s["line"], "SELECT %s %s" % (s["name"], org)
        for o in p.get("compile_options", []):
            prod = "pli-options" if p["language"] == "pli" else "cobol-options" if p["language"] == "cobol" else None
            if prod:
                yield prod, o["file"], o["line"], "%s %s" % (o["source"], o["options"])
    csd = inv["cics"]["csd"]
    for t in csd.get("transactions", []):
        yield "cics", t["file"], t["line"], "TRANSACTION %s" % t["transid"]
    for cf in csd.get("files", []):
        yield "vsam", cf["file"], cf["line"], "CICS FILE %s" % cf["name"]
    for m in inv["bms"]["mapsets"]:
        yield "cics", m["file"], m["line"], "BMS MAPSET %s" % m["name"]
    for t in inv["db2"].get("tables", []):
        yield "db2", t["file"], t["line"], "TABLE %s (%s)" % (t["name"], t.get("source"))
    for pr in inv["db2"].get("procedures", []):
        yield "db2", pr["file"], pr["line"], "PROCEDURE %s" % pr["name"]
    for d in inv["ims"].get("dbds", []):
        yield "ims-db", d["file"], d["line"], "DBD %s" % d["name"]
    for ps in inv["ims"].get("psbs", []):
        yield "ims-db", ps["file"], ps["line"], "PSB %s" % ps["name"]
        for pcb in ps.get("pcbs", []):
            if pcb.get("type") == "TP":
                yield "ims-tm", pcb["file"], pcb["line"], "TP PCB %s" % (pcb.get("lterm") or "")
    for t in inv["ims"].get("transactions", []):
        yield "ims-tm", t["file"], t["line"], "TRANSACT %s" % t["code"]
    for key in ("clusters", "alternate_indexes", "paths"):
        for c in inv["vsam"].get(key, []):
            yield "vsam", c["file"], c["line"], "%s %s" % (c.get("organization") or key.upper(), c["name"])
    for g in inv["vsam"].get("gdgs", []):
        yield "sequential", g["file"], g["line"], "GDG %s" % g["name"]
    for o in inv["mq"]["objects"]:
        yield "mq", o["file"], o["line"], "%s %s" % (o["type"], o["name"])
    for s in _all_steps(inv):
        prod = _step_product(s)
        if prod:
            yield prod, s["file"], s["line"], "EXEC PGM=%s" % s["program"]
        for d in s.get("dds", []):
            if d.get("gdg"):
                where = d.get("overridden_at") or {"file": s["file"], "line": d["line"]}
                yield "sequential", where["file"], where["line"], "DSN %s(%s)" % (d.get("dataset"), d["gdg"])
    for o in inv["build_options"]:
        if o.get("runtime_options"):
            yield "le-runtime", o["file"], o["line"], "CEEOPTS %s" % o["runtime_options"][:60]
        prod = BUILD_KINDS.get(o["kind"])
        if prod:
            yield prod, o["file"], o["line"], "%s %s" % (o["kind"], o.get("options") or o.get("plan") or "")
    for x in inv["scheduler"]["jobs"]:
        yield x["scheduler"], x["file"], x["line"], "scheduled job %s" % x["name"]


def _catalogue():
    cat = dict(PRODUCTS)
    for m in schedulers.modules():
        cat[m.ID] = (m.NAME, ("scheduler",), m.SUPPORT, m.NOTE)
    return cat


def profile(inv, texts):
    """Technology profile of the export: products per category, evidence, support and gaps."""
    cat = _catalogue()
    hits = defaultdict(dict)

    def hit(prod, f, line, text):
        hits[prod].setdefault((f, line), re.sub(r"\s+", " ", str(text)).strip()[:80])

    for prod, f, line, text in _fact_evidence(inv):
        hit(prod, f, line, text)
    by_cls, prefilter = _rules()
    export_kinds = {m.KIND: m.ID for m in schedulers.modules()}
    exported = set()
    for m in inv["members"]:
        kind, rel = m["kind"], m["file"]
        if kind in SKIP_KINDS or rel not in texts:
            continue
        if kind in export_kinds:
            exported.add(export_kinds[kind])
            first = next((n for n, t in enumerate(texts[rel], 1) if t.strip()), 1)
            hit(export_kinds[kind], rel, first, "%s export" % cat[export_kinds[kind]][0])
        declared = None
        for n, cls, text in _lines(kind, texts[rel]):
            pf = prefilter.get(cls)
            if pf is None or not pf.search(text):
                continue
            for prod, _c, rx in by_cls[cls]:
                mt = rx.search(text)
                if not mt:
                    continue
                if mt.groupdict().get("register"):
                    # a program may declare its own data item named like an OS/VS special register
                    if declared is None:
                        declared = {d.upper() for d in DATA_NAME.findall("\n".join(texts[rel]))}
                    if mt.group("register").upper() in declared:
                        continue
                hit(prod, rel, n, text.strip())

    products = {}
    for prod, ev in hits.items():
        if prod.startswith("util:"):
            name, cats, support, note = prod[5:], ("utility",), "detected", \
                "utility step recognised; its control statements are not parsed"
        else:
            name, cats, support, note = cat[prod]
        if prod in export_kinds.values() and prod not in exported:
            support = "detected"
            note = "found only through JCL markers; no %s export is in the source tree, so the schedule is " \
                   "unknown" % name
        keys = sorted(ev)
        products[prod] = {"id": prod, "name": name, "categories": list(cats), "support": support, "note": note,
                          "evidence": [{"file": f, "line": n, "match": ev[(f, n)]} for f, n in keys[:MAX_EVIDENCE]],
                          "evidence_count": len(keys), "files": sorted({f for f, _ in keys})}
    rank = {cid: i for i, (cid, _t) in enumerate(CATEGORIES)}
    pos = {p: i for i, p in enumerate(cat)}
    order = sorted(products, key=lambda p: (rank[products[p]["categories"][0]], pos.get(p, len(pos)), p))
    categories = []
    for cid, title in CATEGORIES:
        plist = [products[p] for p in order if p in products and cid in products[p]["categories"]]
        categories.append({"id": cid, "title": title, "products": [p["id"] for p in plist]})
    gaps = [{"product": p, "name": products[p]["name"], "support": products[p]["support"],
             "reason": products[p]["note"], "files": len(products[p]["files"])}
            for p in order if p in products and products[p]["support"] != "deep"]
    return {"levels": LEVEL_TEXT, "categories": categories,
            "products": [products[p] for p in order if p in products],
            "gaps": gaps, "open_points": _open_points(inv, products)}


def _open_points(inv, products):
    pts = []
    if "zos-jcl" in products and not ({"jes2", "jes3"} & set(products)):
        pts.append("JES2 or JES3: the JCL has no JES control statements, so the JES flavour is not determinable "
                   "from the export. Ask operations; it matters for JES3 //*NET dependencies and output routing.")
    njobs = sum(1 for j in inv["jobs"] if j["kind"] == "job")
    if njobs and not any("scheduler" in p["categories"] for p in products.values()):
        pts.append("Scheduler: no scheduler export or scheduler JCL marker was found, so the %d JCL jobs have no "
                   "recorded schedule or dependencies. Ask which scheduler runs them and for its export." % njobs)
    elif njobs and not any("scheduler" in p["categories"] and p["support"] != "detected" for p in products.values()):
        pts.append("Scheduler: the scheduler is detected only through JCL markers or an unparsed export, so job "
                   "dependencies are not recorded. Ask for an export the kit can parse or describe the schedule "
                   "by hand.")
    if "sort-alias" in products and not ({"dfsort", "syncsort"} & set(products)):
        pts.append("Sort product: steps run PGM=SORT and nothing in the export says whether the installation's "
                   "SORT alias is DFSORT or SyncSort. Ask the systems programmers.")
    if not any("security" in p["categories"] for p in products.values()):
        pts.append("Security product: no RACF, ACF2 or Top Secret commands are in the export. Access rules live "
                   "outside the source; ask security administration which product protects the datasets, "
                   "transactions and Db2 plans.")
    if not any("online" in p["categories"] for p in products.values()) and inv["programs"]:
        pts.append("Online monitor: no CICS, IMS TM, IDMS-DC, Natural or ISPF evidence was found; confirm the "
                   "system has no online component.")
    return pts


def _cite(e):
    return "`%s:%s`" % (e["file"], e["line"])


def render(prof):
    """INVENTORY.md section for the technology profile."""
    prods = {p["id"]: p for p in prof["products"]}
    r = ["## Technology profile", "",
         "Which product the system uses for each component, detected from the export by `tools/tech_detect.py`. "
         "Kit support: **deep** = %s; **partial** = %s; **detected** = %s; **unsupported** = %s." % tuple(
             LEVEL_TEXT[k] for k in LEVELS), "",
         "| Category | Product | Kit support | Members | Evidence |", "|---|---|---|---|---|"]
    for c in prof["categories"]:
        if not c["products"]:
            r.append("| %s | none detected | | | |" % c["title"])
        for pid in c["products"]:
            p = prods[pid]
            more = " (+%d more)" % (p["evidence_count"] - len(p["evidence"])) \
                if p["evidence_count"] > len(p["evidence"]) else ""
            r.append("| %s | %s | %s | %d | %s%s |" % (c["title"], p["name"], p["support"], len(p["files"]),
                                                       ", ".join(_cite(e) for e in p["evidence"][:3]), more))
    if prof["gaps"]:
        r += ["", "### Technology gaps (name each in the FINDINGS.md section \"Technology profile\")", ""]
        for g in prof["gaps"]:
            p = prods[g["product"]]
            r.append("- **%s** (%s, %d member%s): %s. First evidence %s" % (
                g["name"], g["support"], g["files"], "" if g["files"] == 1 else "s", g["reason"],
                _cite(p["evidence"][0])))
    if prof["open_points"]:
        r += ["", "### Not determinable from the export", ""]
        r += ["- " + x for x in prof["open_points"]]
    return r


def products_by_file(prof):
    out = defaultdict(list)
    for p in prof["products"]:
        for f in p["files"]:
            out[f].append(p["name"])
    return out
