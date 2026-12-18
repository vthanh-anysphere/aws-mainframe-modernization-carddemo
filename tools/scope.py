#!/usr/bin/env python3
"""Migration scopes - the chunk of the system a team carries through phases 3 to 8.

A scope is a named set of seeds (CICS or IMS transactions, batch jobs, modules, programs,
waves) in <artifacts>/scopes/<id>.json. Phases 0 to 2 stay system-wide; this tool works
out what a scope really contains and where it touches the rest of the system, from the
phase 1 inventory, the phase 2 waves and the phase 2 dynamic-target resolutions:

  seeds        a module is a source folder prefix (a folder holding only copybooks, maps or
               data adds nothing and is reported as a warning) or a CICS CSD group name
               (its transactions and DEFINE PROGRAMs).
  programs     seeds, plus everything they CALL, CICS LINK or START, transitively (a call
               cycle always comes whole). A dynamic target counts through the literals the
               inventory resolved or listed as candidates for its data item, unless phase 2
               dynamic_targets.json resolves that item. CICS XCTL is navigation: its target is a boundary
               (the facade routes it) unless the scope sets "follow_navigation". Programs
               owned by a scope named in "depends_on" are used, not owned.
  entry points transactions whose program the scope owns, and jobs that run an owned program
               or are seeds (a module seed brings the jobs whose JCL sits under it).
  copybooks    owned when only owned programs use them; otherwise shared contracts, owned
               by the foundation scope "shared".
  data stores  by DSN (batch DD and CICS FILE unified through inventory xref.datasets), Db2
               table, IMS, or unresolved DD; readers and writers inside and outside the scope
               (CICS verbs, SQL operations, DL/I functions, COBOL OPEN modes). A store anyone
               outside uses is shared and owned by "shared".
  boundary     every place the scope meets code it doesn't own. Each item needs a decision in
               <artifacts>/scopes/<id>/SCOPE.md before the scope gate passes. SCOPE.md is
               drafted once; later runs add rows for new items, refresh the Track line, and
               keep every decision and note people wrote. A decision is an allowed word,
               optionally followed by a note ("facade: note", "facade - note", "facade (note)"):
                 navigation:A->B   XCTL to a program outside the scope   facade | disable
                 call:A->B         CALL/LINK/START to an excluded program bridge
                 data:STORE        shared store written on either side   legacy-system-of-record |
                                                                         migrate-with-sync-back
                 lineage-out:S->T  utility jobs carry scope data to a store used outside
                                                                         feed-legacy | legacy-job-unchanged
                 lineage-in:S->T   utility jobs carry outside data into a scope store
                                                                         legacy-job-unchanged | sync-into-scope
                 job:J             an entry job also runs programs the scope doesn't own
                                                                         split-job | keep-job-on-legacy
               Expanding the scope instead is a change of seeds, not a decision.

A scope with "poc": true is a proof of concept: it stops after phase 7 (parity) and has no
phase 8 cutover runbook. `promote` turns it into a full scope, which re-opens phase 8; the
POC flag is not part of the closure, so promoting keeps the approvals of phases 3 to 7.

closure_hash fingerprints the closure, so the runner can tell when a phase 1 or 2 change
moved a scope. Output is deterministic for the same inputs.

Usage:
  python3 tools/scope.py define <id> --dir modernization/scopes [--transactions A,B] [--jobs J]
      [--modules app/mod-x] [--programs P] [--waves 0,1] [--exclude P] [--depends-on S]
      [--follow-navigation] [--poc] [--threshold 95] [--cases 'poc-*'] [--title "..."] [--force]
  python3 tools/scope.py promote <id> --dir modernization/scopes   (a POC becomes a full scope)
  python3 tools/scope.py close --scope modernization/scopes/<id>.json --inventory <inventory.json>
      --waves <waves.json> [--dynamic <graph/dynamic_targets.json>]
  python3 tools/scope.py check  (same arguments as close; the scope definition gate)
"""
import argparse
import glob
import hashlib
import json
import os
import re
import sys
from collections import defaultdict, deque

SCHEMA = "migration-scope/v1"
FOUNDATION = "shared"
RESERVED = {"all"}
ID_RX = re.compile(r"^[a-z0-9][a-z0-9-]{0,62}$")
SYSTEM_COPY = ("DFH", "CMQ", "SQLCA", "SQLDA")
SEED_KINDS = ("transactions", "jobs", "modules", "programs", "waves")
DECISIONS = {
    "navigation": ("facade", "disable"),
    "call": ("bridge",),
    "data": ("legacy-system-of-record", "migrate-with-sync-back"),
    "lineage-out": ("feed-legacy", "legacy-job-unchanged"),
    "lineage-in": ("legacy-job-unchanged", "sync-into-scope"),
    "job": ("split-job", "keep-job-on-legacy"),
}
CICS_WRITE = {"WRITE", "REWRITE", "DELETE"}
SQL_WRITE = {"INSERT", "UPDATE", "DELETE", "MERGE", "TRUNCATE"}
DLI_WRITE = {"ISRT", "REPL", "DLET"}
OPEN_WRITE = {"OUTPUT", "I-O", "EXTEND"}
SYSTEM_DD = {"STEPLIB", "JOBLIB", "SYSIN", "SYSPRINT", "SYSOUT", "SYSUDUMP", "SYSABEND", "SYSTSPRT",
             "SYSTSIN", "SYSPUNCH", "SYSDBOUT", "CEEDUMP", "DFSRESLB", "PROCLIB", "IMS", "DFSSEL", "SYSMDUMP"}
NO_LINEAGE = {"allocate", "sdsf", "ims", "cics-csd", "transfer"}


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def csv(s):
    return [x.strip() for x in (s or "").split(",") if x.strip()]


def where(ev):
    return "%s:%s" % (ev["file"], ev["line"]) if ev and ev.get("file") else ""


class System:
    """Facts about the whole export that every scope is closed over."""

    def __init__(self, inv, waves, dynamic):
        self.inv = inv
        self.programs = {p["program_id"]: p for p in inv["programs"]}
        self.wave_of = {p: w["wave"] for w in (waves or {}).get("waves", []) for u in w["units"] for p in u["programs"]}
        self.wave_programs = {w["wave"]: sorted(p for u in w["units"] for p in u["programs"]) for w in (waves or {}).get("waves", [])}
        self.shared_contracts = {c["copybook"] for c in (waves or {}).get("shared_contracts", [])}
        self.transactions = {}
        csd = inv.get("cics", {}).get("csd", {})
        for t in csd.get("transactions", []):
            self.transactions.setdefault(t["transid"], dict(t, runtime="CICS"))
        self.csd_programs = defaultdict(list)
        for d in csd.get("programs", []):
            if d.get("group"):
                self.csd_programs[d["group"]].append(d)
        self.csd_groups = {x["group"] for k in ("transactions", "programs") for x in csd.get(k, []) if x.get("group")}
        for t in inv.get("ims", {}).get("transactions", []):
            if t.get("code") and t.get("program"):
                self.transactions.setdefault(t["code"], {"transid": t["code"], "program": t["program"], "file": t.get("file"),
                                                         "line": t.get("line"), "runtime": "IMS"})
        self.jobs = {j["job"]: j for j in inv.get("jobs", []) if j.get("kind", "job") == "job"}
        self.job_programs = {}
        for name, j in self.jobs.items():
            runs = j.get("programs_run")
            if runs is None:
                runs = [{"program": s.get("program"), "file": s["file"], "line": s["line"]} for s in j.get("steps", [])]
            self.job_programs[name] = [r for r in runs if r.get("program") in self.programs]
        self.unresolved = {(u["program"], u["data_name"]) for u in inv.get("xref", {}).get("unresolved_dynamic_targets", [])}
        self.dynamic = defaultdict(list)
        for r in (dynamic or {}).get("resolutions", []):
            self.dynamic[r["program"]].append(r)
        self.products = defaultdict(list)
        for p in (inv.get("technology_profile") or {}).get("products", []):
            for f in p["files"]:
                self.products[f].append({"name": p["name"], "support": p["support"]})
        self._edges()
        self._stores()
        self._lineage()

    def _edges(self):
        """Program edges: (target, kind, how, evidence) with kind call or navigation.

        A dynamic CALL/LINK/XCTL through a data item points at the literal the inventory resolved it
        to, or at every candidate literal the inventory found MOVEd or VALUEd into it. A phase 2
        resolution of the same program and data item replaces the inventory's candidates."""
        self.edges = defaultdict(list)
        resolved = {(r["program"], r["data_name"]) for rs in self.dynamic.values() for r in rs}
        for pid, p in sorted(self.programs.items()):
            f = p["facts"]
            for c in f.get("calls", []):
                if c["name"] in self.programs and c["name"] != pid:
                    self.edges[pid].append((c["name"], "call", "CALL", c))
            for verb, c in [("CALL", c) for c in f.get("dynamic_calls", [])] + \
                           [(c.get("verb") or "LINK", c) for c in f.get("cics_programs", [])]:
                kind = "navigation" if verb == "XCTL" else "call"
                dn = c.get("data_name")
                if dn and (pid, dn) in resolved:
                    continue
                if c.get("candidates"):
                    targets, how = c["candidates"], "%s %s candidate" % (verb, dn)
                elif dn and not c.get("resolved_from"):
                    continue
                else:
                    targets, how = [c["name"]], (verb if not dn else "%s %s" % (verb, dn))
                for t in targets:
                    if t in self.programs and t != pid:
                        self.edges[pid].append((t, kind, how, c))
            for c in f.get("cics_transids", []):
                t = self.transactions.get(c.get("name"))
                if c.get("verb") == "START" and t and t.get("program") in self.programs and t["program"] != pid:
                    self.edges[pid].append((t["program"], "call", "START", c))
            for r in self.dynamic.get(pid, []):
                ev = (r.get("evidence") or [{}])[0]
                for t in r.get("targets", []):
                    if t in self.programs and t != pid:
                        kind = "navigation" if r.get("kind") == "navigation" else "call"
                        self.edges[pid].append((t, kind, "dynamic %s" % r.get("data_name"), ev))

    def _stores(self):
        """Every data access: store id -> list of {program, access, evidence}."""
        acc = defaultdict(list)
        covered = set()
        selects = {pid: {s["name"]: s for s in p["facts"].get("file_selects", [])} for pid, p in self.programs.items()}

        def add(store, pid, access, ev, how):
            acc[store].append({"program": pid, "access": access, "via": how, "file": ev.get("file"), "line": ev.get("line")})

        for dsn, d in sorted(self.inv.get("xref", {}).get("datasets", {}).items()):
            for e in d.get("programs", []):
                pid = e["program"]
                if pid not in self.programs:
                    continue
                if e.get("verb"):
                    add("DSN:" + dsn, pid, "write" if e["verb"] in CICS_WRITE else "read", e, e.get("via") or "CICS FILE")
                else:
                    covered.add((pid, e.get("select")))
                    sel = selects[pid].get(e.get("select"), {})
                    modes = set(sel.get("open_modes", []))
                    access = "write" if modes & OPEN_WRITE else "read" if modes else "unknown"
                    add("DSN:" + dsn, pid, access, e, "OPEN %s" % "/".join(sorted(modes)) if modes else e.get("via") or "SELECT")
            for c in d.get("cics_files", []):
                covered.add(("CICS", c["name"]))
        for pid, p in sorted(self.programs.items()):
            f = p["facts"]
            for name, sel in sorted(selects[pid].items()):
                if (pid, name) in covered:
                    continue
                modes = set(sel.get("open_modes", []))
                access = "write" if modes & OPEN_WRITE else "read" if modes else "unknown"
                add("DD:" + sel.get("dd", name), pid, access, sel, "SELECT %s (no JCL resolves its DD)" % name)
            for c in f.get("cics_files", []):
                if ("CICS", c["name"]) not in covered:
                    add("CICSFILE:" + c["name"], pid, "write" if c.get("verb") in CICS_WRITE else "read", c, "CICS FILE (no DSNAME)")
            for c in f.get("sql_tables", []):
                add("DB2:" + c["name"], pid, "write" if (c.get("op") or "").upper() in SQL_WRITE else "read", c, "SQL %s" % c.get("op"))
            for c in f.get("ims_dli", []):
                if c.get("function") in ("SCHD", "TERM", "PCB", "CHKP", "XRST", "SYNC", "ROLB"):
                    continue
                add("IMS:DLI", pid, "write" if c.get("function") in DLI_WRITE else "read", c, "DL/I %s" % c.get("function"))
        self.access = acc
        self.by_program = defaultdict(set)
        for store, rows in acc.items():
            for r in rows:
                self.by_program[r["program"]].add(store)
        self.queues = {pid: sorted({q["name"] for q in p["facts"].get("mq_queues", []) if not q.get("dynamic")})
                       for pid, p in self.programs.items()}

    def _lineage(self):
        """Store-to-store edges carried by utility steps (copy, REPRO, SORT, Db2 unload, generic in->out)."""
        self.flow = defaultdict(list)
        self.job_stores = defaultdict(set)
        for name, j in sorted(self.jobs.items()):
            for s in j.get("steps", []):
                if s.get("program") in self.programs or s.get("utility") in NO_LINEAGE:
                    continue
                dds, last = [], None
                for d in s.get("dds", []):
                    last = d.get("dd") or last
                    if d.get("dataset") and (last or "").split(".")[-1] not in SYSTEM_DD:
                        dds.append(((last or "").split(".")[-1], d))
                by_dd = {dd: "DSN:" + d["dataset"] for dd, d in dds}
                ctl = s.get("control") or {}
                pairs = []
                if ctl.get("copy"):
                    if ctl["copy"].get("from") and ctl["copy"].get("to"):
                        pairs.append(("DSN:" + ctl["copy"]["from"], "DSN:" + ctl["copy"]["to"]))
                elif ctl.get("idcams"):
                    for op in ctl["idcams"].get("operations", []):
                        if op.get("verb") == "REPRO" and by_dd.get(op.get("in_dd")) and by_dd.get(op.get("out_dd")):
                            pairs.append((by_dd[op["in_dd"]], by_dd[op["out_dd"]]))
                elif ctl.get("sql") and ctl.get("systsin", {}).get("runs"):
                    outs = [st for dd, st in by_dd.items() if dd.startswith("SYSREC")]
                    pairs += [("DB2:" + t["name"], o) for t in ctl["sql"].get("tables", []) for o in outs]
                elif s.get("utility") == "sort":
                    ins = [("DSN:" + d["dataset"]) for dd, d in dds if dd.startswith("SORTIN")]
                    outs = [("DSN:" + d["dataset"]) for dd, d in dds if dd.startswith(("SORTOUT", "SORTOF"))]
                    pairs += [(i, o) for i in ins for o in outs]
                elif not ctl:
                    st = lambda d: ((d.get("disp") or {}).get("status") or "").upper()
                    ins = ["DSN:" + d["dataset"] for _, d in dds if st(d) in ("SHR", "OLD")]
                    outs = ["DSN:" + d["dataset"] for _, d in dds if st(d) in ("NEW", "MOD")]
                    pairs += [(i, o) for i in ins for o in outs]
                for a, b in pairs:
                    if a != b:
                        self.flow[a].append((b, name, s.get("step"), s.get("file"), s.get("line")))
                        self.job_stores[name].update((a, b))


class Scope:
    def __init__(self, path):
        self.path = path
        self.doc = load(path)
        self.id = self.doc.get("id", "")
        self.dir = os.path.dirname(os.path.abspath(path))
        self.foundation = self.doc.get("kind") == "foundation"


def scope_files(directory):
    return sorted(glob.glob(os.path.join(directory, "*.json")))


def compute(system, scope, others):
    """Close one business scope. `others` maps scope id -> computed closures of the scopes it depends on."""
    doc, errors, notes = scope.doc, [], []
    seeds = doc.get("seeds", {})
    exclude = set(doc.get("exclude", []))
    follow_nav = bool(doc.get("follow_navigation"))
    seed_programs, seed_jobs, reasons = set(), set(), {}

    def seed(pid, why):
        if pid in exclude:
            return
        seed_programs.add(pid)
        reasons.setdefault(pid, why)

    for t in seeds.get("transactions", []):
        tr = system.transactions.get(t)
        if not tr:
            errors.append("seed transaction %s is not defined in the CSD or IMS definitions" % t)
        elif tr.get("program") not in system.programs:
            errors.append("seed transaction %s runs %s, which is not in the export" % (t, tr.get("program")))
        else:
            seed(tr["program"], "transaction %s (%s)" % (t, where(tr)))
    for j in seeds.get("jobs", []):
        if j not in system.jobs:
            errors.append("seed job %s has no JCL in the export" % j)
            continue
        seed_jobs.add(j)
        for r in system.job_programs[j]:
            seed(r["program"], "job %s (%s)" % (j, where(r)))
    for m in seeds.get("modules", []):
        group = m.upper()
        if "/" not in m and group in system.csd_groups:
            before = len(seed_programs)
            for t, tr in sorted(system.transactions.items()):
                if tr.get("group") == group and tr.get("program") in system.programs:
                    seed(tr["program"], "transaction %s in CSD group %s (%s)" % (t, group, where(tr)))
            for d in system.csd_programs.get(group, []):
                if d["name"] in system.programs:
                    seed(d["name"], "CSD group %s (%s)" % (group, where(d)))
            if len(seed_programs) == before:
                notes.append("seed module %s is a CSD group with no program in the export; it adds nothing" % m)
            continue
        prefix = m.rstrip("/") + "/"
        hits = 0
        for pid, p in sorted(system.programs.items()):
            if p["file"].startswith(prefix):
                hits += 1
                seed(pid, "module %s" % m)
        for t, tr in sorted(system.transactions.items()):
            if (tr.get("file") or "").startswith(prefix) and tr.get("program") in system.programs:
                hits += 1
                seed(tr["program"], "transaction %s in module %s (%s)" % (t, m, where(tr)))
        for j, job in sorted(system.jobs.items()):
            if job["file"].startswith(prefix):
                hits += 1
                seed_jobs.add(j)
                for r in system.job_programs[j]:
                    seed(r["program"], "job %s in module %s" % (j, m))
        if hits:
            continue
        members = sorted({x.get("kind", "other") for x in system.inv.get("members", []) if x["file"].startswith(prefix)})
        if members:
            notes.append("seed module %s holds no program, transaction or job (only %s members); it adds nothing: "
                         "copybooks, maps and data come with the programs that use them" % (m, ", ".join(members)))
        else:
            errors.append("seed module %s matches no member of the export and no CSD group" % m)
    for p in seeds.get("programs", []):
        if p not in system.programs:
            errors.append("seed program %s is not in the export" % p)
        else:
            seed(p, "program seed")
    for w in seeds.get("waves", []):
        n = int(str(w).replace("wave-", ""))
        if n not in system.wave_programs:
            errors.append("seed wave %s is not in waves.json" % w)
        for p in system.wave_programs.get(n, []):
            seed(p, "wave %d" % n)
    for x in sorted(exclude):
        if x not in system.programs:
            errors.append("excluded program %s is not in the export" % x)

    dep_owner = {}
    for d in doc.get("depends_on", []):
        if d not in others:
            errors.append("depends_on scope %s is not defined" % d)
            continue
        for p in others[d]["programs"]["owned"]:
            dep_owner[p["program"]] = d

    owned, depends, boundary = {}, {}, {}
    todo = deque(sorted(seed_programs))
    for pid in todo:
        reasons.setdefault(pid, "seed")
    while todo:
        pid = todo.popleft()
        if pid in owned or pid in depends:
            continue
        if pid in dep_owner:
            depends[pid] = dep_owner[pid]
            continue
        owned[pid] = reasons[pid]
        for tgt, kind, how, ev in system.edges.get(pid, []):
            if tgt in owned or tgt in depends:
                continue
            if tgt in dep_owner:
                depends[tgt] = dep_owner[tgt]
            elif kind == "navigation" and not follow_nav:
                boundary.setdefault("navigation:%s->%s" % (pid, tgt), {"kind": "navigation", "from": pid, "to": tgt,
                                                                      "detail": how, "evidence": where(ev)})
            elif tgt in exclude:
                boundary.setdefault("call:%s->%s" % (pid, tgt), {"kind": "call", "from": pid, "to": tgt,
                                                                "detail": how, "evidence": where(ev)})
            else:
                reasons.setdefault(tgt, "%s from %s (%s)" % (how, pid, where(ev)))
                todo.append(tgt)
    # a navigation target that turned out to be owned is not a boundary
    boundary = {k: v for k, v in boundary.items() if v["kind"] != "navigation" or v["to"] not in owned}

    resolved = {(r["program"], r["data_name"]) for rs in system.dynamic.values() for r in rs}
    for pid, dn in sorted(system.unresolved):
        if pid in owned and (pid, dn) not in resolved:
            errors.append("%s has a dynamic target in %s that phase 2 has not resolved; record it in graph/dynamic_targets.json"
                          % (pid, dn))

    # entry points
    txs = [{"transid": t, "program": tr["program"], "runtime": tr["runtime"], "evidence": where(tr)}
           for t, tr in sorted(system.transactions.items()) if tr.get("program") in owned]
    jobs = sorted(seed_jobs | {j for j, rs in system.job_programs.items() if any(r["program"] in owned for r in rs)})
    for j in jobs:
        others_run = sorted({r["program"] for r in system.job_programs[j] if r["program"] not in owned})
        if others_run:
            boundary["job:%s" % j] = {"kind": "job", "job": j, "detail": "also runs %s" % ", ".join(others_run),
                                      "evidence": where(system.jobs[j])}

    # copybooks
    users = defaultdict(set)
    for pid, p in system.programs.items():
        for c in p["facts"].get("copybooks", []):
            users[c["name"]].add(pid)
    copy_owned, copy_shared = [], []
    for name in sorted({c["name"] for pid in owned for c in system.programs[pid]["facts"].get("copybooks", [])}):
        if name.startswith(SYSTEM_COPY):
            continue
        outside = sorted(users[name] - set(owned))
        if outside or name in system.shared_contracts:
            copy_shared.append({"copybook": name, "owner": FOUNDATION, "used_outside_by": outside})
        else:
            copy_owned.append({"copybook": name})

    # data stores: programs plus the utility steps of the scope's jobs
    stores = set()
    for pid in owned:
        stores |= system.by_program[pid]
    for j in jobs:
        stores |= system.job_stores.get(j, set())
    data = []
    for st in sorted(stores):
        rows = system.access.get(st, [])
        side = lambda r: "in" if r["program"] in owned else "out"
        rw = {k: sorted({r["program"] for r in rows if side(r) == k[0] and (r["access"] == k[1] or
                                                                           (k[1] == "write" and r["access"] == "unknown"))})
              for k in (("in", "read"), ("in", "write"), ("out", "read"), ("out", "write"))}
        unknown = sorted({r["program"] for r in rows if r["access"] == "unknown"})
        job_writers = sorted(j for j in jobs if any(b == st for a in system.flow for b, jn, *_ in system.flow[a] if jn == j))
        job_readers = sorted(j for j in jobs if any(jn == j for b, jn, *_ in system.flow.get(st, [])))
        shared = bool(rw[("out", "read")] or rw[("out", "write")])
        entry = {"store": st, "owner": FOUNDATION if shared else scope.id,
                 "readers_in": rw[("in", "read")], "writers_in": rw[("in", "write")],
                 "readers_out": rw[("out", "read")], "writers_out": rw[("out", "write")],
                 "scope_jobs_reading": job_readers, "scope_jobs_writing": job_writers}
        if unknown:
            entry["access_unknown"] = unknown
        data.append(entry)
        if shared and (rw[("in", "write")] or rw[("out", "write")] or job_writers):
            ev = next((r for r in rows if r["program"] in owned), rows[0] if rows else {})
            who = "outside writers: %s" % ", ".join(rw[("out", "write")]) if rw[("out", "write")] else \
                  "outside readers: %s" % ", ".join(rw[("out", "read")])
            boundary["data:%s" % st] = {"kind": "data", "store": st, "detail": who, "evidence": where(ev)}

    # lineage through utility jobs outside the scope
    scope_jobs = set(jobs)
    out_users = {st: {r["program"] for r in system.access.get(st, []) if r["program"] not in owned} for st in system.access}

    def walk(start, forward):
        seen, q, hits = {start}, deque([(start, [])]), []
        while q:
            node, path = q.popleft()
            nxt = []
            if forward:
                nxt = [(b, (jn, stp, f, ln)) for b, jn, stp, f, ln in system.flow.get(node, [])]
            else:
                nxt = [(a, (jn, stp, f, ln)) for a, outs in system.flow.items() for b, jn, stp, f, ln in outs if b == node]
            for other, hop in sorted(nxt, key=lambda x: (x[0], x[1][0], str(x[1][1]))):
                if hop[0] in scope_jobs or other in seen or other in stores:
                    continue
                seen.add(other)
                hits.append((other, path + [hop]))
                q.append((other, path + [hop]))
        return hits

    for st in sorted(stores):
        for far, path in walk(st, True):
            if out_users.get(far):
                boundary["lineage-out:%s->%s" % (st, far)] = {
                    "kind": "lineage-out", "store": st, "to": far,
                    "detail": "via %s; used outside by %s" % (" -> ".join("%s %s" % (h[0], h[1]) for h in path),
                                                             ", ".join(sorted(out_users[far]))),
                    "evidence": "%s:%s" % (path[0][2], path[0][3])}
        for far, path in walk(st, False):
            writers = {r["program"] for r in system.access.get(far, []) if r["program"] not in owned and r["access"] != "read"}
            if writers:
                boundary["lineage-in:%s->%s" % (far, st)] = {
                    "kind": "lineage-in", "store": st, "from": far,
                    "detail": "via %s%s" % (" <- ".join("%s %s" % (h[0], h[1]) for h in path),
                                            "; written outside by %s" % ", ".join(sorted(writers)) if writers else ""),
                    "evidence": "%s:%s" % (path[0][2], path[0][3])}

    progs = []
    for pid in sorted(owned):
        p = system.programs[pid]
        below = [x for x in system.products.get(p["file"], []) if x["support"] != "deep"]
        progs.append({"program": pid, "file": p["file"], "loc": p.get("loc", 0), "runtime": p.get("runtime"),
                      "language": p.get("language"), "wave": system.wave_of.get(pid), "reached_via": owned[pid],
                      **({"below_deep": below} if below else {})})
    for b in boundary.values():
        b["allowed"] = list(DECISIONS[b["kind"]])
        b["default"] = default_decision(b)
    closure = {
        "schema": SCHEMA, "id": scope.id, "title": doc.get("title", ""), "kind": "business",
        "seeds": {k: seeds.get(k, []) for k in SEED_KINDS}, "exclude": sorted(exclude),
        "follow_navigation": follow_nav, "depends_on": sorted(doc.get("depends_on", [])),
        "poc": doc.get("poc") is True, "parity": doc.get("parity", {}),
        "programs": {"owned": progs, "depends_on": [{"program": p, "scope": s} for p, s in sorted(depends.items())]},
        "loc": sum(p["loc"] for p in progs),
        "waves": sorted({p["wave"] for p in progs if p["wave"] is not None}),
        "entry_points": {"transactions": txs, "jobs": jobs},
        "mq_queues": sorted({q for pid in owned for q in system.queues.get(pid, [])}),
        "copybooks": {"owned": copy_owned, "shared": copy_shared},
        "data_stores": data,
        "boundary": [dict(id=k, **v) for k, v in sorted(boundary.items())],
    }
    if notes:
        closure["seed_notes"] = notes
    closure["closure_hash"] = fingerprint(closure)
    return closure, errors


def default_decision(b):
    return {"navigation": "facade", "call": "bridge", "data": "legacy-system-of-record", "lineage-out": "feed-legacy",
            "lineage-in": "legacy-job-unchanged", "job": "split-job"}[b["kind"]]


def fingerprint(closure):
    core = {"programs": [p["program"] for p in closure["programs"]["owned"]],
            "depends_on": closure["programs"]["depends_on"],
            "entry_points": closure["entry_points"],
            "copybooks": closure["copybooks"],
            "data_stores": [{k: v for k, v in d.items()} for d in closure["data_stores"]],
            "boundary": [b["id"] for b in closure["boundary"]]}
    return hashlib.sha256(json.dumps(core, sort_keys=True).encode()).hexdigest()[:16]


def close_all(system, directory):
    """Compute every business scope in the directory, dependencies first. Returns ({id: (closure, errors)}, errors)."""
    docs, errors = {}, []
    for path in scope_files(directory):
        try:
            s = Scope(path)
        except (OSError, ValueError) as e:
            errors.append("%s: %s" % (os.path.relpath(path), e))
            continue
        if not s.foundation:
            docs[s.id] = s
    out = {}

    def visit(sid, stack):
        if sid in out:
            return
        if sid in stack:
            errors.append("depends_on cycle: %s" % " -> ".join(stack + [sid]))
            out[sid] = (None, [])
            return
        s = docs[sid]
        for d in s.doc.get("depends_on", []):
            if d in docs:
                visit(d, stack + [sid])
        deps = {d: out[d][0] for d in s.doc.get("depends_on", []) if d in out and out[d][0]}
        out[sid] = compute(system, s, deps)

    for sid in sorted(docs):
        visit(sid, [])
    return out, errors


def foundation_closure(system, scope, closures):
    copybooks, stores = {}, {}
    for sid, (c, _) in sorted(closures.items()):
        if not c:
            continue
        for cb in c["copybooks"]["shared"]:
            copybooks.setdefault(cb["copybook"], set()).add(sid)
        for d in c["data_stores"]:
            if d["owner"] == FOUNDATION:
                stores.setdefault(d["store"], set()).add(sid)
    for name in system.shared_contracts:
        copybooks.setdefault(name, set())
    closure = {
        "schema": SCHEMA, "id": scope.id, "title": scope.doc.get("title", "Shared contracts"), "kind": "foundation",
        "copybooks": {"owned": [{"copybook": k, "used_by_scopes": sorted(v)} for k, v in sorted(copybooks.items())], "shared": []},
        "data_stores": [{"store": k, "owner": FOUNDATION, "used_by_scopes": sorted(v)} for k, v in sorted(stores.items())],
        "programs": {"owned": [], "depends_on": []}, "entry_points": {"transactions": [], "jobs": []},
        "boundary": [], "loc": 0, "waves": [],
    }
    closure["closure_hash"] = fingerprint(closure)
    return closure


def ownership_errors(sid, closures):
    errors = []
    mine = {p["program"] for p in closures[sid][0]["programs"]["owned"]} if closures.get(sid, (None,))[0] else set()
    for other, (c, _) in sorted(closures.items()):
        if other == sid or not c:
            continue
        both = sorted(mine & {p["program"] for p in c["programs"]["owned"]})
        if both:
            errors.append("programs %s are owned by both %s and %s; a program has exactly one owning scope: add "
                          "\"depends_on\": [\"%s\"] to one of them, or exclude the programs" % (", ".join(both), sid, other, other))
    return errors


DECISION_ROW = re.compile(r"^\|\s*`?([a-z-]+:[^|`]+?)`?\s*\|(.*)$")
DECISION_WORD = re.compile(r"[*_\s]*([A-Za-z]+(?:-[A-Za-z]+)*)")


def decision_word(cell):
    """The decision in a Decision cell: its first word, before any note ("facade: note", "facade - note",
    "facade (note)", "**facade** note")."""
    m = DECISION_WORD.match(cell or "")
    return m.group(1).lower() if m else ""


def read_decisions(path):
    """SCOPE.md decision table rows: item id -> decision (the column headed Decision)."""
    out = {}
    if not os.path.exists(path):
        return None
    col = None
    with open(path, encoding="utf-8") as f:
        for line in f:
            cells = [c.strip() for c in line.strip().strip("|").split("|")]
            if line.startswith("|") and "Decision" in cells:
                col = cells.index("Decision")
                continue
            m = DECISION_ROW.match(line.strip())
            if m and col is not None and len(cells) > col:
                out[m.group(1).strip()] = cells[col].strip("` ")
    return out


def render_boundary(c):
    lines = ["# Scope closure: %s" % c["id"], "",
             "_Generated by `tools/scope.py`; do not edit. Decisions go in `SCOPE.md`._", "",
             "closure_hash `%s`" % c["closure_hash"], ""]
    if c["kind"] == "foundation":
        lines += ["Foundation scope: owns the shared contracts every business scope uses.", "",
                  "| Shared copybook | Used by scopes |", "|---|---|"]
        lines += ["| %s | %s |" % (x["copybook"], ", ".join(x["used_by_scopes"]) or "(system shared contract)") for x in c["copybooks"]["owned"]]
        lines += ["", "| Shared data store | Used by scopes |", "|---|---|"]
        lines += ["| %s | %s |" % (x["store"], ", ".join(x["used_by_scopes"])) for x in c["data_stores"]]
        return "\n".join(lines) + "\n"
    p = c["programs"]["owned"]
    if c.get("poc"):
        lines += ["**Proof of concept:** stops after phase 7 (parity); no phase 8 cutover runbook until it is promoted.", ""]
    lines += ["Note: %s." % n for n in c.get("seed_notes", [])] + ([""] if c.get("seed_notes") else [])
    lines += ["%d programs owned, %d LOC, waves %s." % (len(p), c["loc"], ", ".join(map(str, c["waves"])) or "-"), "",
              "## Programs", "| Program | Wave | Runtime | LOC | Reached via | Below-deep products |", "|---|---|---|---|---|---|"]
    lines += ["| %s | %s | %s | %s | %s | %s |" % (x["program"], x["wave"], x["runtime"], x["loc"], x["reached_via"],
                                                   ", ".join("%s (%s)" % (b["name"], b["support"]) for b in x.get("below_deep", [])))
              for x in p]
    if c["programs"]["depends_on"]:
        lines += ["", "Used from other scopes: " + ", ".join("%s (%s)" % (d["program"], d["scope"]) for d in c["programs"]["depends_on"])]
    lines += ["", "## Entry points", "| Kind | Name | Program | Evidence |", "|---|---|---|---|"]
    lines += ["| %s transaction | %s | %s | %s |" % (t["runtime"], t["transid"], t["program"], t["evidence"]) for t in c["entry_points"]["transactions"]]
    lines += ["| job | %s | | |" % j for j in c["entry_points"]["jobs"]]
    if c["mq_queues"]:
        lines += ["", "MQ queues: " + ", ".join(c["mq_queues"])]
    lines += ["", "## Copybooks", "Owned: " + (", ".join(x["copybook"] for x in c["copybooks"]["owned"]) or "none"), "",
              "Shared contracts (owned by scope `shared`): " + (", ".join(x["copybook"] for x in c["copybooks"]["shared"]) or "none"),
              "", "## Data stores", "| Store | Owner | Read in | Written in | Read outside | Written outside |", "|---|---|---|---|---|---|"]
    lines += ["| %s | %s | %s | %s | %s | %s |" % (d["store"], d["owner"], ", ".join(d["readers_in"] + ["job " + j for j in d.get("scope_jobs_reading", [])]),
                                                   ", ".join(d["writers_in"] + ["job " + j for j in d["scope_jobs_writing"]]),
                                                   ", ".join(d["readers_out"]), ", ".join(d["writers_out"])) for d in c["data_stores"]]
    unknown = sorted({p for d in c["data_stores"] for p in d.get("access_unknown", [])})
    if unknown:
        lines += ["", "No OPEN statement shows how %s use their files; they count as writers." % ", ".join(unknown)]
    lines += ["", "## Boundary (each needs a decision in SCOPE.md)", "| Item | Kind | Detail | Allowed | Evidence |", "|---|---|---|---|---|"]
    lines += ["| `%s` | %s | %s | %s | %s |" % (b["id"], b["kind"], b["detail"], " / ".join(b["allowed"]), b["evidence"]) for b in c["boundary"]]
    return "\n".join(lines) + "\n"


NO_ITEMS_ROW = "| _(no boundary items)_ | | | | |"
TRACK_LINE = re.compile(r"^\*\*Track:\*\* [^.]*\.")


def boundary_row(b):
    return "| `%s` | %s | %s | | %s |" % (b["id"], b["kind"], b["default"], b["evidence"])


def track(c):
    if c["kind"] == "foundation":
        return "foundation scope (phases 4 and 6 only: it maps and generates the shared copybooks and data stores the business scopes use)"
    if c.get("poc"):
        return "proof of concept (phases 3 to 7, stops after parity; no cutover runbook)"
    return "full scope (phases 3 to 8, ending with the cutover runbook)"


def draft_scope_md(c, template):
    rows = "\n".join(boundary_row(b) for b in c["boundary"])
    text = template.replace("<scope id>", c["id"]).replace("<title>", c.get("title") or c["id"])
    text = text.replace("<track>", track(c))
    return text.replace("<!-- boundary rows -->", rows or NO_ITEMS_ROW)


def sync_scope_md(text, c):
    """Add a row, with an empty decision, for each boundary item SCOPE.md doesn't list yet; keep every
    line people wrote. Returns (text, added ids, ids listed but no longer in the closure)."""
    lines = text.split("\n")
    listed, last, header = [], None, None
    for i, line in enumerate(lines):
        cells = [x.strip() for x in line.strip().strip("|").split("|")]
        if line.startswith("|") and "Decision" in cells and "Item" in cells:
            header = last = i
            continue
        if header is None or not line.startswith("|"):
            continue
        last = i
        m = DECISION_ROW.match(line.strip())
        if m:
            listed.append(m.group(1).strip())
    current = [b["id"] for b in c["boundary"]]
    missing = [b for b in c["boundary"] if b["id"] not in listed]
    gone = [x for x in listed if x not in current]
    lines = [TRACK_LINE.sub("**Track:** %s." % track(c), x, count=1) for x in lines]
    if not missing:
        return "\n".join(lines), [], gone
    rows = [boundary_row(b) for b in missing]
    if header is None:
        lines += ["", "| Item | Kind | Default | Decision | Evidence / notes |", "|---|---|---|---|---|"] + rows
    else:
        lines[last + 1:last + 1] = rows
        lines = [x for x in lines if x.strip() != NO_ITEMS_ROW]
    return "\n".join(lines), [b["id"] for b in missing], gone


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)


def cmd_define(a):
    if not ID_RX.match(a.id) or a.id in RESERVED:
        sys.exit("scope id must be lowercase letters, digits and dashes (and not 'all'): %s" % a.id)
    path = os.path.join(a.dir, a.id + ".json")
    if os.path.exists(path) and not a.force:
        sys.exit("%s exists; edit it, or pass --force to replace it" % path)
    if a.id == FOUNDATION:
        doc = {"schema": SCHEMA, "id": FOUNDATION, "kind": "foundation", "title": a.title or "Shared contracts"}
    else:
        doc = {"schema": SCHEMA, "id": a.id, "kind": "business", "title": a.title or a.id,
               "seeds": {"transactions": csv(a.transactions), "jobs": csv(a.jobs), "modules": csv(a.modules),
                         "programs": [p.upper() for p in csv(a.programs)], "waves": [int(w.replace("wave-", "")) for w in csv(a.waves)]},
               "exclude": [p.upper() for p in csv(a.exclude)], "depends_on": csv(a.depends_on),
               "follow_navigation": bool(a.follow_navigation), "poc": bool(a.poc)}
        if a.threshold is not None:
            doc.setdefault("parity", {})["thresholdPct"] = a.threshold
        if a.cases:
            doc.setdefault("parity", {})["cases"] = csv(a.cases)
    write(path, json.dumps(doc, indent=2) + "\n")
    print("wrote %s" % path)
    shared = os.path.join(a.dir, FOUNDATION + ".json")
    if a.id != FOUNDATION and not os.path.exists(shared):
        write(shared, json.dumps({"schema": SCHEMA, "id": FOUNDATION, "kind": "foundation", "title": "Shared contracts"}, indent=2) + "\n")
        print("wrote %s (the foundation scope that owns shared copybooks and data stores)" % shared)
    return 0


def cmd_promote(a):
    path = os.path.join(a.dir, a.id + ".json")
    if not os.path.exists(path):
        sys.exit("%s does not exist" % path)
    doc = load(path)
    if doc.get("poc") is not True:
        sys.exit("scope %s is not a proof of concept; nothing to promote" % a.id)
    doc["poc"] = False
    write(path, json.dumps(doc, indent=2) + "\n")
    print("promoted %s to a full scope: phase 8 (cutover runbook) now applies" % a.id)
    return 0


def run_close(a, gate):
    scope = Scope(a.scope)
    errors, notes = [], []
    if not ID_RX.match(scope.id) or scope.id in RESERVED:
        errors.append("scope id must be lowercase letters, digits and dashes (and not 'all'): %r" % scope.id)
    if os.path.splitext(os.path.basename(a.scope))[0] != scope.id:
        errors.append("scope file %s must be named after its id (%s.json)" % (a.scope, scope.id))
    if "poc" in scope.doc and not isinstance(scope.doc["poc"], bool):
        errors.append("\"poc\" must be true or false")
    if scope.foundation and scope.doc.get("poc"):
        errors.append("the foundation scope cannot be a proof of concept")
    if scope.foundation != (scope.id == FOUNDATION):
        errors.append("the foundation scope is the one with id %r and \"kind\": \"foundation\"" % FOUNDATION)
    system = System(load(a.inventory), load(a.waves) if a.waves and os.path.exists(a.waves) else None,
                    load(a.dynamic) if a.dynamic and os.path.exists(a.dynamic) else None)
    closures, errs = close_all(system, scope.dir)
    errors += errs
    if scope.foundation:
        closure = foundation_closure(system, scope, closures)
    else:
        closure, own = closures.get(scope.id, (None, []))
        errors += own + ownership_errors(scope.id, closures)
        if closure and (closure["copybooks"]["shared"] or any(d["owner"] == FOUNDATION for d in closure["data_stores"])) \
                and not os.path.exists(os.path.join(scope.dir, FOUNDATION + ".json")):
            errors.append("this scope uses shared contracts; define the foundation scope: tools/scope.py define shared --dir %s"
                          % os.path.relpath(scope.dir))
    out_dir = os.path.join(scope.dir, scope.id)
    template = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "templates", "scope.md")
    if closure:
        write(os.path.join(out_dir, "closure.json"), json.dumps(closure, indent=2) + "\n")
        write(os.path.join(out_dir, "BOUNDARY.md"), render_boundary(closure))
        md = os.path.join(out_dir, "SCOPE.md")
        if not os.path.exists(md) and os.path.exists(template):
            with open(template, encoding="utf-8") as f:
                write(md, draft_scope_md(closure, f.read()))
        elif os.path.exists(md):
            with open(md, encoding="utf-8") as f:
                old = f.read()
            new, added, gone = sync_scope_md(old, closure)
            if new != old:
                write(md, new)
            for x in added:
                notes.append("%s: new boundary item, added to SCOPE.md without a decision" % x)
            for x in gone:
                notes.append("%s: listed in SCOPE.md but no longer in the closure; delete its row" % x)
        notes[:0] = closure.get("seed_notes", [])
    if gate and closure:
        decisions = read_decisions(os.path.join(out_dir, "SCOPE.md"))
        if decisions is None:
            errors.append("missing %s" % os.path.relpath(os.path.join(out_dir, "SCOPE.md")))
        else:
            for b in closure["boundary"]:
                d = decisions.get(b["id"], "")
                if not d:
                    errors.append("%s: no decision in SCOPE.md (allowed: %s)" % (b["id"], ", ".join(b["allowed"])))
                elif decision_word(d) not in b["allowed"]:
                    errors.append("%s: decision %r is not one of %s" % (b["id"], d, ", ".join(b["allowed"])))
    summary = {"scope": scope.id, "kind": "foundation" if scope.foundation else "business"}
    if closure:
        summary.update({"programs": len(closure["programs"]["owned"]), "loc": closure["loc"],
                        "entry_transactions": len(closure["entry_points"]["transactions"]),
                        "entry_jobs": len(closure["entry_points"]["jobs"]),
                        "copybooks_owned": len(closure["copybooks"]["owned"]), "copybooks_shared": len(closure["copybooks"]["shared"]),
                        "data_stores": len(closure["data_stores"]), "boundary_items": len(closure["boundary"]),
                        "closure_hash": closure["closure_hash"], "out": os.path.relpath(out_dir)})
    summary["warnings"] = len(notes)
    summary["errors"] = len(errors)
    print(json.dumps(summary, indent=2))
    for n in notes:
        print("WARNING: %s" % n, file=sys.stderr)
    for e in errors:
        print("ERROR: %s" % e, file=sys.stderr)
    return 1 if errors else 0


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    d = sub.add_parser("define", help="write <dir>/<id>.json from seeds")
    d.add_argument("id")
    d.add_argument("--dir", default="modernization/scopes")
    d.add_argument("--title")
    for k in ("transactions", "jobs", "modules", "programs", "waves", "exclude", "depends-on"):
        d.add_argument("--" + k, help="comma-separated")
    d.add_argument("--follow-navigation", action="store_true", help="pull XCTL targets into the scope")
    d.add_argument("--poc", action="store_true", help="a proof of concept: stops after phase 7, no cutover runbook")
    d.add_argument("--threshold", type=float, help="parity threshold for this scope (default: the config value)")
    d.add_argument("--cases", help="comma-separated golden case names or globs for this scope (default: <id>-*)")
    d.add_argument("--force", action="store_true")
    pr = sub.add_parser("promote", help="turn a proof-of-concept scope into a full scope (re-opens phase 8)")
    pr.add_argument("id")
    pr.add_argument("--dir", default="modernization/scopes")
    for name, gate in (("close", False), ("check", True)):
        c = sub.add_parser(name, help="compute the closure" if not gate else "the scope definition gate")
        c.add_argument("--scope", required=True)
        c.add_argument("--inventory", required=True)
        c.add_argument("--waves")
        c.add_argument("--dynamic")
        c.set_defaults(gate=gate)
    a = ap.parse_args(argv)
    if a.cmd == "define":
        return cmd_define(a)
    if a.cmd == "promote":
        return cmd_promote(a)
    return run_close(a, a.gate)


if __name__ == "__main__":
    sys.exit(main())
