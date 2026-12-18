#!/usr/bin/env python3
"""External knowledge sources: intake, claims, and the phase 1 knowledge gate.

The legacy code is the specification. External sources (design docs, wikis, runbooks, SME
notes, tickets) explain it, and they are often out of date. This tool keeps two files:

  knowledge-sources.json        (paths.knowledgeSources in modernize.config.json; default: the
                                 project root, next to modernize.config.json)
      What the user said to consult while inventorying and building the wiki, and what each
      source should inform. Written at setup / phase 1 from the user's answers, committed, so
      every run reads the same sources. It holds references only: a path, a URL or an MCP
      server plus a reference. Credentials are never stored; a source may name the
      environment variable that holds its credential (credentials_env).

  <artifacts>/knowledge/claims.json
      Claims the agent extracted from those sources (in the IDE it reads URL and MCP sources
      through MCP; local paths are read directly), each with its locator in the source, the
      subject it is about (program:X, job:Y, ...), and a verdict against the code: agrees,
      contradicts or unverified, with file:line citations into the legacy tree. When a source
      and the code disagree, the code is authoritative.

Commands:
  status  print the sources and whether the intake question has been answered (always exit 0)
  init    record that the user was asked: --none "<reason>" when they named no sources
  add     add one source (--title --kind --path|--url|--mcp-server --ref --informs --purpose)
  check   the gate: sources answered, well formed, no secrets; every source reviewed; every
          claim cites its source and the code; structured claims agree with the inventory

Python 3 standard library only; deterministic; offline.
"""
import argparse
import json
import os
import re
import sys

SOURCES_SCHEMA = "knowledge-sources/v1"
CLAIMS_SCHEMA = "knowledge-claims/v1"
KINDS = ("docs", "wiki", "runbook", "sme-notes", "ticket", "other")
TOPICS = {
    "technology": "technology profile and products in use",
    "programs": "what programs do, their entry points and calls",
    "transactions": "online transactions and screens",
    "batch": "batch jobs, schedules and operations",
    "data": "data stores, record layouts and copybooks",
    "interfaces": "queues, file transfers and external systems",
    "rules": "business rules (phase 3)",
    "waves": "migration order and scope",
    "other": "anything else (say what in purpose)",
}
VERDICTS = ("agrees", "contradicts", "unverified")
SUBJECT_KINDS = ("program", "transaction", "job", "dataset", "copybook", "table", "queue", "mapset",
                 "technology", "system")
SOURCE_ID = re.compile(r"^KS-\d{2,}$")
CLAIM_ID = re.compile(r"^KC-\d{3,}$")
ENV_NAME = re.compile(r"^[A-Z_][A-Z0-9_]*$")
CITE = re.compile(r"^(?P<file>[^\s:][^:]*?):(?P<start>\d+)(?:-(?P<end>\d+))?$")
SECRET_PATTERNS = [
    (re.compile(r"://[^/\s:@]+:[^/\s@]+@"), "credentials inside a URL"),
    (re.compile(r"[?&](?:access_token|token|api[_-]?key|apikey|key|secret|password|passwd|pwd|sig|signature)=", re.I),
     "credential in a URL query string"),
    (re.compile(r"\b(?:ghp|gho|ghu|ghs|github_pat)_[A-Za-z0-9_]{20,}"), "GitHub token"),
    (re.compile(r"\bxox[abprs]-[A-Za-z0-9-]{10,}"), "Slack token"),
    (re.compile(r"\bAKIA[0-9A-Z]{16}\b"), "AWS access key"),
    (re.compile(r"\blin_(?:api|oauth)_[A-Za-z0-9]{20,}"), "Linear key"),
    (re.compile(r"\bey[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}"), "JWT"),
    (re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----"), "private key"),
    (re.compile(r"\b(?:Bearer|Basic)\s+[A-Za-z0-9+/=._-]{16,}"), "authorization header value"),
]
SECRET_KEYS = re.compile(r"(?:password|passwd|secret|token|api[_-]?key|apikey|credential)s?$", re.I)


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def save(path, data):
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


DEFAULT_SOURCES = "knowledge-sources.json"


def sources_path(cfg, root):
    """Where the knowledge-sources file lives: paths.knowledgeSources, relative to the project root."""
    return os.path.join(root, (cfg.get("paths") or {}).get("knowledgeSources") or DEFAULT_SOURCES)


def blank_sources():
    return {"schema": SOURCES_SCHEMA,
            "notes": "References only. Credentials come from the environment (credentials_env names the variable). "
                     "When a source and the legacy code disagree, the code is authoritative.",
            "asked": False, "none_reason": None, "sources": []}


# --- inventory index (shared with wiki.py) ------------------------------------------------------

def cite(f):
    return "%s:%s" % (f["file"], f["line"]) if f and f.get("file") and f.get("line") else None


class Index:
    """Lookups over inventory.json used to check claims and to build the wiki."""

    def __init__(self, inv):
        self.inv = inv
        x = inv.get("xref", {})
        self.programs = {p["program_id"]: p for p in inv.get("programs", [])}
        self.transactions = {t["transid"]: t for t in x.get("transactions", [])}
        self.jobs = {j["job"]: j for j in inv.get("jobs", [])}
        self.sched = {}
        for j in inv.get("scheduler", {}).get("jobs", []):
            self.sched.setdefault(j["name"], []).append(j)
        self.datasets = x.get("datasets", {})
        self.vsam = {}
        for c in inv.get("vsam", {}).get("clusters", []):
            self.vsam.setdefault(c["name"], []).append(c)
        self.copybooks = x.get("copybooks", {})
        self.copybook_files = {}
        for m in inv.get("members", []):
            if m.get("kind") in ("copybook", "db2_dclgen"):
                self.copybook_files.setdefault(os.path.splitext(os.path.basename(m["file"]))[0].upper(), m["file"])
        db2 = inv.get("db2", {})
        self.tables_defined = {}
        for t in db2.get("tables", []):
            self.tables_defined.setdefault(t["name"], []).append(t)
        self.tables_used = x.get("db2", {}).get("tables_used", {})
        q = x.get("queues", {})
        self.queues = {}
        for e in q.get("mq", []):
            self.queues[e["name"]] = dict(e, type="MQ")
        for e in q.get("cics", []):
            self.queues.setdefault(e["name"], e)
        for o in inv.get("mq", {}).get("objects", []):
            if o.get("type", "").startswith("Q"):
                self.queues.setdefault(o["name"], {"name": o["name"], "type": "MQ", "users": [], "definition": o})
        self.mapsets = {m["name"]: m for m in inv.get("bms", {}).get("mapsets", [])}
        self.products = {p["id"]: p for p in inv.get("technology_profile", {}).get("products", [])}
        self.products_by_name = {p["name"].upper(): p for p in self.products.values()}
        # reverse edges
        self.calls, self.called_by = {}, {}
        for pid, p in self.programs.items():
            out = []
            for key in ("calls", "cics_programs"):
                for c in p.get("facts", {}).get(key, []):
                    if c.get("name"):
                        out.append(c)
                        self.called_by.setdefault(c["name"], []).append(dict(c, caller=pid))
            self.calls[pid] = out
        self.run_by = {}
        for j in inv.get("jobs", []):
            for r in j.get("programs_run", []):
                self.run_by.setdefault(r["program"], []).append(dict(r, job=j["job"], job_kind=j.get("kind")))
        self.started_by_tx = {}
        for t in self.transactions.values():
            self.started_by_tx.setdefault(t["program"], []).append(t)
        self.sched_deps = x.get("scheduler", {}).get("dependencies", [])

    def exists(self, kind, name):
        """(found, evidence) for a subject."""
        if kind == "program":
            p = self.programs.get(name)
            return (p is not None, [cite(p)] if p else [])
        if kind == "transaction":
            t = self.transactions.get(name)
            return (t is not None, [cite(t)] if t else [])
        if kind == "job":
            j = self.jobs.get(name)
            if j:
                return True, [cite(j)]
            s = self.sched.get(name)
            return (bool(s), [cite(e) for e in s or []])
        if kind == "dataset":
            if name in self.vsam:
                return True, [cite(c) for c in self.vsam[name]][:3]
            d = self.datasets.get(name)
            if d:
                ev = [cite(e) for e in d.get("jobs", [])[:2]] + [cite(e) for e in d.get("programs", [])[:1]]
                return True, [e for e in ev if e]
            return False, []
        if kind == "copybook":
            if name in self.copybooks or name in self.copybook_files:
                f = self.copybook_files.get(name)
                return True, ["%s:1" % f] if f else []
            return False, []
        if kind == "table":
            if name in self.tables_defined:
                return True, [cite(t) for t in self.tables_defined[name]]
            u = self.tables_used.get(name)
            return (u is not None, [cite(e) for e in (u or {}).get("users", [])[:2]])
        if kind == "queue":
            q = self.queues.get(name)
            if not q:
                return False, []
            ev = [cite(u) for u in q.get("users", [])[:2]] + ([cite(q["definition"])] if q.get("definition") else [])
            return True, [e for e in ev if e]
        if kind == "mapset":
            m = self.mapsets.get(name)
            return (m is not None, [cite(m)] if m else [])
        if kind == "technology":
            p = self.products.get(name.lower()) or self.products_by_name.get(name.upper())
            return (p is not None, [cite(e) for e in (p or {}).get("evidence", [])[:3]])
        return None, []

    def evaluate(self, subject, check):
        """Checks a structured claim against the inventory.

        Returns {"result": True|False|None, "actual": text, "evidence": [file:line]}; None when the
        inventory cannot decide (unknown property, or a subject kind the inventory does not hold).
        """
        kind, _, name = subject.partition(":")
        prop, value = check.get("property"), check.get("value")
        found, ev = self.exists(kind, name)
        if prop == "exists":
            if found is None:
                return {"result": None, "actual": "not decidable from the inventory", "evidence": []}
            return {"result": found == bool(value), "actual": "%s %s %s in the export" % (kind, name, "is" if found else "is not"),
                    "evidence": ev}
        if not found:
            return {"result": False if found is False else None,
                    "actual": "%s %s is not in the export" % (kind, name), "evidence": []}
        v = str(value).upper() if value is not None else ""

        def members(items, label):
            items = list(items)
            names = sorted({i[0] for i in items})
            hit = [i[1] for i in items if i[0] == v]
            return {"result": bool(hit), "actual": "%s: %s" % (label, ", ".join(names) or "none"),
                    "evidence": [e for e in (hit or [i[1] for i in items])[:3] if e]}

        if kind == "program":
            p = self.programs[name]
            if prop == "runtime":
                return {"result": p["runtime"] == str(value).lower(), "actual": "runtime %s" % p["runtime"], "evidence": ev}
            if prop == "language":
                return {"result": p["language"] == str(value).lower(), "actual": "language %s" % p["language"], "evidence": ev}
            if prop == "calls":
                return members(((c["name"], cite(c)) for c in self.calls.get(name, [])), "calls")
            if prop == "copies":
                return members(((c["name"], cite(c)) for c in p.get("facts", {}).get("copybooks", [])), "copies")
            if prop == "uses_table":
                return members(((c["name"], cite(c)) for c in p.get("facts", {}).get("sql_tables", [])), "Db2 tables")
            if prop == "started_by_transaction":
                return members(((t["transid"], cite(t)) for t in self.started_by_tx.get(name, [])), "started by")
            if prop == "run_by_job":
                return members(((r["job"], cite(r)) for r in self.run_by.get(name, [])), "run by")
        if kind == "transaction" and prop == "program":
            t = self.transactions[name]
            return {"result": t["program"] == v, "actual": "starts program %s" % t["program"], "evidence": ev}
        if kind == "job":
            j = self.jobs.get(name)
            if prop == "runs":
                return members(((r["program"], cite(r)) for r in (j or {}).get("programs_run", [])), "runs")
            if prop == "scheduled_after":
                return members(((d["from"], cite(d)) for d in self.sched_deps if d["to"] == name), "runs after")
        if kind == "dataset" and prop == "record_length" and name in self.vsam:
            c = self.vsam[name][0]
            mx = (c.get("recordsize") or {}).get("maximum")
            try:
                want = int(value)
            except (TypeError, ValueError):
                want = None
            return {"result": mx is not None and mx == want, "actual": "maximum record length %s" % mx,
                    "evidence": [cite(c)]}
        if kind in ("copybook", "table", "queue") and prop == "used_by":
            if kind == "copybook":
                progs = self.copybooks.get(name, {}).get("programs", [])
                return {"result": v in progs, "actual": "used by %s" % (", ".join(progs) or "no program"), "evidence": ev}
            users = (self.tables_used.get(name, {}) if kind == "table" else self.queues.get(name, {})).get("users", [])
            return members(((u.get("program") or u.get("job") or "", cite(u)) for u in users), "used by")
        return {"result": None, "actual": "property %r is not checked by the tool" % prop, "evidence": []}


# --- citations --------------------------------------------------------------------------------

class Files:
    """Resolves citations against the legacy tree's parent, the legacy tree, and the project root."""

    def __init__(self, legacy, root):
        self.roots = []
        if legacy:
            legacy = os.path.abspath(legacy.rstrip("/"))
            self.roots += [os.path.dirname(legacy), legacy]
        self.roots.append(os.path.abspath(root))
        self.cache = {}

    def resolve(self, rel):
        for r in self.roots:
            p = os.path.join(r, rel)
            if os.path.isfile(p):
                return p
        return None

    def length(self, rel):
        if rel not in self.cache:
            p = self.resolve(rel)
            n = None
            if p:
                with open(p, encoding="latin-1") as f:
                    n = sum(1 for _ in f)
            self.cache[rel] = n
        return self.cache[rel]

    def valid(self, text):
        m = CITE.match(str(text).strip())
        if not m:
            return "is not file:line"
        n = self.length(m.group("file"))
        if n is None:
            return "cites %s, which does not exist" % m.group("file")
        end = int(m.group("end") or m.group("start"))
        if int(m.group("start")) < 1 or end > n:
            return "cites line %s but %s has %d lines" % (end, m.group("file"), n)
        return None


# --- gate -------------------------------------------------------------------------------------

def scan_secrets(obj, where, problems, key=None):
    if isinstance(obj, dict):
        for k, v in obj.items():
            if k != "credentials_env" and SECRET_KEYS.search(k) and v not in (None, "", [], {}):
                problems.append("%s: field %r holds a value; store credentials in the environment and name the "
                                "variable in credentials_env" % (where, k))
            scan_secrets(v, where, problems, k)
    elif isinstance(obj, list):
        for v in obj:
            scan_secrets(v, where, problems, key)
    elif isinstance(obj, str):
        for rx, what in SECRET_PATTERNS:
            if rx.search(obj):
                problems.append("%s: %s found; remove it and use credentials_env" % (where, what))


def check_sources(data, root, problems):
    if data.get("schema") != SOURCES_SCHEMA:
        problems.append("knowledge-sources.json: schema must be %s" % SOURCES_SCHEMA)
    if data.get("asked") is not True:
        problems.append("knowledge-sources.json: the intake question has not been answered (asked is not true). "
                        "Ask the user which external sources to consult and what each should inform, then record them "
                        "with `knowledge.py add` or `knowledge.py init --none \"<reason>\"`")
    sources = data.get("sources")
    if not isinstance(sources, list):
        problems.append("knowledge-sources.json: sources must be a list")
        return {}
    if not sources and not str(data.get("none_reason") or "").strip():
        problems.append("knowledge-sources.json: no sources and no none_reason; record why none apply")
    scan_secrets(data, "knowledge-sources.json", problems)
    ids = {}
    for i, s in enumerate(sources):
        where = "knowledge-sources.json sources[%d]" % i
        sid = s.get("id")
        if not isinstance(sid, str) or not SOURCE_ID.match(sid):
            problems.append("%s: id must look like KS-01" % where)
            continue
        if sid in ids:
            problems.append("%s: duplicate id %s" % (where, sid))
        ids[sid] = s
        where = "knowledge source %s" % sid
        if not str(s.get("title") or "").strip():
            problems.append("%s: title is empty" % where)
        if s.get("kind") not in KINDS:
            problems.append("%s: kind must be one of %s" % (where, ", ".join(KINDS)))
        informs = s.get("informs")
        if not informs or not isinstance(informs, list) or any(t not in TOPICS for t in informs):
            bad = [str(t) for t in informs if t not in TOPICS] if isinstance(informs, list) else []
            problems.append("%s: informs must list one or more of %s%s" % (
                where, ", ".join(TOPICS), "; not a topic: " + ", ".join(bad) if bad else ""))
        if not str(s.get("purpose") or "").strip():
            problems.append("%s: purpose is empty; say what this source should inform" % where)
        loc = s.get("location") or {}
        t = loc.get("type")
        if t == "path":
            p = loc.get("path")
            if not p or os.path.isabs(p):
                problems.append("%s: location.path must be relative to the project root" % where)
            elif not os.path.exists(os.path.join(root, p)):
                problems.append("%s: location.path %s does not exist" % (where, p))
        elif t == "url":
            if not re.match(r"^https?://", str(loc.get("url") or "")):
                problems.append("%s: location.url must be an http(s) URL" % where)
        elif t == "mcp":
            if not str(loc.get("server") or "").strip() or not str(loc.get("ref") or "").strip():
                problems.append("%s: an mcp location needs server and ref (a page, space, query or ticket id)" % where)
        else:
            problems.append("%s: location.type must be path, url or mcp" % where)
        ce = s.get("credentials_env")
        if ce is not None and not (isinstance(ce, str) and ENV_NAME.match(ce)):
            problems.append("%s: credentials_env must be an environment variable name such as DOCS_TOKEN" % where)
    return ids


def source_root_path(src, root):
    loc = src.get("location") or {}
    return os.path.normpath(os.path.join(root, loc["path"])) if loc.get("type") == "path" and loc.get("path") else None


def check_claims(claims, sources, index, files, root, problems):
    if claims.get("schema") != CLAIMS_SCHEMA:
        problems.append("claims.json: schema must be %s" % CLAIMS_SCHEMA)
    scan_secrets(claims, "claims.json", problems)
    reviewed = {}
    for r in claims.get("sources_reviewed") or []:
        if isinstance(r, dict) and r.get("source"):
            reviewed[r["source"]] = r
            if r["source"] not in sources:
                problems.append("claims.json sources_reviewed: %s is not in knowledge-sources.json" % r["source"])
            if not str(r.get("note") or "").strip():
                problems.append("claims.json sources_reviewed %s: note is empty; say what was read" % r["source"])
    seen = set()
    for i, c in enumerate(claims.get("claims") or []):
        cid = c.get("id")
        where = "claim %s" % cid if isinstance(cid, str) else "claims[%d]" % i
        if not isinstance(cid, str) or not CLAIM_ID.match(cid):
            problems.append("%s: id must look like KC-001" % where)
        elif cid in seen:
            problems.append("%s: duplicate id" % where)
        seen.add(cid)
        src = sources.get(c.get("source"))
        if not src:
            problems.append("%s: source %r is not in knowledge-sources.json" % (where, c.get("source")))
        loc = str(c.get("locator") or "").strip()
        if not loc:
            problems.append("%s: locator is empty (path:line, URL with anchor, or page and section)" % where)
        elif src and (src.get("location") or {}).get("type") == "path":
            m = CITE.match(loc)
            base = source_root_path(src, root)
            if not m:
                problems.append("%s: locator for a file source must be path:line" % where)
            else:
                p = os.path.normpath(os.path.join(root, m.group("file")))
                if not (p == base or p.startswith(base.rstrip(os.sep) + os.sep)):
                    problems.append("%s: locator %s is outside source %s" % (where, loc, src["id"]))
                elif not os.path.isfile(p):
                    problems.append("%s: locator %s does not exist" % (where, loc))
                else:
                    with open(p, encoding="utf-8", errors="replace") as f:
                        n = sum(1 for _ in f)
                    if int(m.group("end") or m.group("start")) > n:
                        problems.append("%s: locator %s is past the end of the file (%d lines)" % (where, loc, n))
        subject = str(c.get("subject") or "")
        kind, _, name = subject.partition(":")
        if kind not in SUBJECT_KINDS or (kind != "system" and not name):
            problems.append("%s: subject must be <kind>:<NAME> with kind one of %s" % (where, ", ".join(SUBJECT_KINDS)))
        if not str(c.get("statement") or "").strip():
            problems.append("%s: statement is empty" % where)
        verdict = c.get("verdict")
        if verdict not in VERDICTS:
            problems.append("%s: verdict must be one of %s" % (where, ", ".join(VERDICTS)))
            continue
        code = c.get("code") or []
        if verdict != "unverified":
            if not code:
                problems.append("%s: verdict %s needs code citations (file:line in the legacy tree)" % (where, verdict))
            for ref in code:
                err = files.valid(ref)
                if err:
                    problems.append("%s: code citation %s %s" % (where, ref, err))
        if verdict == "contradicts" and not str(c.get("code_behaviour") or "").strip():
            problems.append("%s: a contradiction must state what the code does (code_behaviour)" % where)
        if verdict == "unverified" and not str(c.get("note") or "").strip():
            problems.append("%s: an unverified claim needs a note saying why it could not be checked" % where)
        if kind in SUBJECT_KINDS[:8] and name and index is not None:
            found, _ = index.exists(kind, name)
            if found is False and verdict == "agrees" and not (c.get("check") or {}).get("property") == "exists":
                problems.append("%s: %s is not in the export, so the claim cannot agree with the code" % (where, subject))
        chk = c.get("check")
        if chk and index is not None:
            if not isinstance(chk, dict) or "property" not in chk:
                problems.append("%s: check must be {\"property\": ..., \"value\": ...}" % where)
                continue
            r = index.evaluate(subject, chk)
            if r["result"] is None:
                continue
            want = "agrees" if r["result"] else "contradicts"
            if verdict != want:
                problems.append("%s: the inventory says %s (%s), so the verdict must be %s, not %s" % (
                    where, r["actual"], ", ".join(r["evidence"]) or "no evidence", want, verdict))
    for sid in sources:
        if sid not in reviewed:
            problems.append("claims.json: source %s is not in sources_reviewed; read it and record what was read "
                            "(and the claims it yielded)" % sid)


def run_check(args):
    problems = []
    root = os.path.abspath(args.root)
    if not os.path.isfile(args.sources):
        print("FAIL: %s not found. Phase 1 knowledge intake: ask the user which external sources (docs, wikis, runbooks, "
              "SME notes, tickets) to consult and what each should inform, then record the answers:\n"
              "  python3 tools/knowledge.py add --sources %s --title ... --kind docs --path|--url|--mcp-server ... "
              "--informs programs,batch --purpose \"...\"\n"
              "  python3 tools/knowledge.py init --sources %s --none \"<why no external source applies>\"" % (
                  args.sources, args.sources, args.sources))
        return 1
    data = load(args.sources)
    sources = check_sources(data, root, problems)
    index = Index(load(args.inventory)) if args.inventory and os.path.isfile(args.inventory) else None
    files = Files(args.legacy, root)
    claims_n = contradictions = 0
    if sources:
        if not os.path.isfile(args.claims):
            problems.append("%s not found: read each source and record its claims (templates/knowledge-claims.json)"
                            % args.claims)
        else:
            claims = load(args.claims)
            check_claims(claims, sources, index, files, root, problems)
            claims_n = len(claims.get("claims") or [])
            contradictions = sum(1 for c in claims.get("claims") or [] if c.get("verdict") == "contradicts")
    elif os.path.isfile(args.claims):
        claims = load(args.claims)
        if claims.get("claims"):
            problems.append("claims.json has claims but knowledge-sources.json lists no sources")
    if problems:
        print("FAIL: knowledge gate, %d problem(s):" % len(problems))
        for p in problems:
            print("  - " + p)
        return 1
    print("OK: knowledge gate (%d source(s), %d claim(s), %d contradiction(s) with the code, code is authoritative)"
          % (len(sources), claims_n, contradictions))
    return 0


def run_status(args):
    if not os.path.isfile(args.sources):
        print("knowledge sources: NOT YET ASKED (%s missing).\n"
              "  Ask the user which external sources to reference while inventorying and building the wiki "
              "(design docs, wikis, runbooks, SME notes, tickets) and what each should inform:\n  %s\n"
              "  Record them with tools/knowledge.py add (or init --none). Credentials stay in the environment."
              % (args.sources, "; ".join("%s = %s" % kv for kv in TOPICS.items())))
        return 0
    data = load(args.sources)
    srcs = data.get("sources") or []
    if not data.get("asked"):
        print("knowledge sources: NOT YET ASKED (asked is false in %s)" % args.sources)
    elif not srcs:
        print("knowledge sources: none (%s)" % (data.get("none_reason") or "no reason recorded"))
    else:
        print("knowledge sources (%d), read them before writing FINDINGS.md and record claims in %s:" % (len(srcs), args.claims))
        for s in srcs:
            loc = s.get("location") or {}
            where = loc.get("path") or loc.get("url") or "%s: %s" % (loc.get("server"), loc.get("ref"))
            print("  %s [%s] %s -> %s (informs: %s)%s" % (s.get("id"), s.get("kind"), s.get("title"), where,
                                                        ", ".join(s.get("informs") or []),
                                                        " credentials from $%s" % s["credentials_env"] if s.get("credentials_env") else ""))
            print("      purpose: %s" % s.get("purpose"))
    return 0


def run_init(args):
    data = load(args.sources) if os.path.isfile(args.sources) else blank_sources()
    data["asked"] = True
    if args.none:
        if data.get("sources"):
            print("ERROR: %s already lists sources; remove them first" % args.sources)
            return 2
        data["none_reason"] = args.none
    save(args.sources, data)
    print("recorded %s" % args.sources)
    return 0


def run_add(args):
    data = load(args.sources) if os.path.isfile(args.sources) else blank_sources()
    data["asked"] = True
    data["none_reason"] = None
    used = {s.get("id") for s in data["sources"]}
    sid = args.id or "KS-%02d" % (max([int(i[3:]) for i in used if i and SOURCE_ID.match(i)] + [0]) + 1)
    if sid in used:
        print("ERROR: %s already exists" % sid)
        return 2
    if sum(bool(x) for x in (args.path, args.url, args.mcp_server)) != 1:
        print("ERROR: give exactly one of --path, --url, --mcp-server")
        return 2
    loc = {"type": "path", "path": args.path} if args.path else {"type": "url", "url": args.url} if args.url else \
        {"type": "mcp", "server": args.mcp_server, "ref": args.ref}
    src = {"id": sid, "title": args.title, "kind": args.kind, "location": loc,
           "informs": [t.strip() for t in args.informs.split(",") if t.strip()], "purpose": args.purpose,
           "credentials_env": args.credentials_env, "owner_role": args.owner_role}
    problems = []
    check_sources(dict(data, sources=data["sources"] + [src]), os.path.abspath(args.root), problems)
    problems = [p for p in problems if sid in p or "secret" in p or "credential" in p.lower()]
    if problems:
        print("ERROR: not recorded:\n  - " + "\n  - ".join(problems))
        return 2
    data["sources"].append({k: v for k, v in src.items() if v is not None})
    save(args.sources, data)
    print("recorded %s in %s" % (sid, args.sources))
    return 0


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)

    def common(p):
        p.add_argument("--config", default="modernize.config.json",
                       help="when it exists, --sources and --claims default from paths.knowledgeSources and paths.artifacts")
        p.add_argument("--sources", help="default: paths.knowledgeSources, else knowledge-sources.json")
        p.add_argument("--claims", help="default: <paths.artifacts>/knowledge/claims.json")
        p.add_argument("--root", default=".", help="project root that path sources are relative to")
        return p

    common(sub.add_parser("status"))
    p = common(sub.add_parser("init"))
    p.add_argument("--none", help="the user named no external source; why")
    p = common(sub.add_parser("add"))
    p.add_argument("--id")
    p.add_argument("--title", required=True)
    p.add_argument("--kind", required=True, choices=KINDS)
    p.add_argument("--path")
    p.add_argument("--url")
    p.add_argument("--mcp-server")
    p.add_argument("--ref")
    p.add_argument("--informs", required=True, help="comma list of: " + ", ".join(TOPICS))
    p.add_argument("--purpose", required=True)
    p.add_argument("--credentials-env")
    p.add_argument("--owner-role")
    p = common(sub.add_parser("check"))
    p.add_argument("--inventory")
    p.add_argument("--legacy")
    args = ap.parse_args(argv)
    cfg = load(args.config) if os.path.isfile(args.config) else {}
    if not args.sources:
        args.sources = os.path.relpath(sources_path(cfg, args.root))
    if not args.claims:
        args.claims = os.path.join(args.root, (cfg.get("paths") or {}).get("artifacts", "modernization"), "knowledge", "claims.json")
    return {"status": run_status, "init": run_init, "add": run_add, "check": run_check}[args.cmd](args)


if __name__ == "__main__":
    sys.exit(main())
