#!/usr/bin/env python3
"""Phase 2 - Dependency graph and migration waves.

Reads inventory.json and builds a directed graph of:
  job -> program (JCL EXEC PGM / DSN RUN PROGRAM)
  program -> program (static CALL, CICS LINK/XCTL)
  program -> copybook (COPY / %INCLUDE / EXEC SQL INCLUDE)
  program -> data store (Db2 table, VSAM/CICS file, IMS, sequential file)

Then proposes migration *waves*: strongly-connected components of the
program-call graph, ordered leaves-first, so that every program is migrated
after the programs it calls. Copybooks shared by many programs are flagged as
"shared contracts" because their Java record / PostgreSQL table must be settled
before any dependent program is translated.

Outputs graph.json, graph.mmd (Mermaid), and waves.json. Waves are a proposal
for a human to approve; they are not a plan of record until signed off.

Usage:
  python3 tools/depgraph.py --inventory modernization/inventory/inventory.json --out modernization/graph
"""
import argparse
import json
import os
import sys
from collections import defaultdict


def tarjan(nodes, edges):
    index, low, stack, on, out = {}, {}, [], set(), []
    counter = [0]
    sys.setrecursionlimit(max(10000, len(nodes) * 4))

    def strong(v):
        index[v] = low[v] = counter[0]
        counter[0] += 1
        stack.append(v)
        on.add(v)
        for w in edges.get(v, ()):
            if w not in index:
                strong(w)
                low[v] = min(low[v], low[w])
            elif w in on:
                low[v] = min(low[v], index[w])
        if low[v] == index[v]:
            comp = []
            while True:
                w = stack.pop()
                on.discard(w)
                comp.append(w)
                if w == v:
                    break
            out.append(sorted(comp))

    for v in sorted(nodes):
        if v not in index:
            strong(v)
    return out  # reverse topological order (callees first)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--inventory", required=True)
    ap.add_argument("--out", required=True, help="output directory")
    ap.add_argument("--shared-threshold", type=int, default=3,
                    help="copybooks used by at least this many programs are flagged as shared contracts")
    a = ap.parse_args()
    inv = json.load(open(a.inventory))

    programs = {p["program_id"]: p for p in inv["programs"]}
    nodes, edges = [], []
    calls = defaultdict(set)
    copy_users = defaultdict(set)
    store_users = defaultdict(set)

    def node(nid, kind, **kw):
        nodes.append(dict(id=nid, kind=kind, **kw))

    for pid, p in programs.items():
        node(f"PGM:{pid}", "program", language=p["language"], runtime=p["runtime"], loc=p["loc"], file=p["file"])
        f = p["facts"]
        for c in f.get("calls", []) + f.get("cics_programs", []):
            if c["name"] in programs and c["name"] != pid:
                calls[pid].add(c["name"])
                edges.append({"from": f"PGM:{pid}", "to": f"PGM:{c['name']}", "type": "calls", "file": c["file"], "line": c["line"]})
        for c in f.get("copybooks", []):
            copy_users[c["name"]].add(pid)
            edges.append({"from": f"PGM:{pid}", "to": f"CPY:{c['name']}", "type": "copies", "file": c["file"], "line": c["line"]})
        for key, kind in (("sql_tables", "DB2"), ("cics_files", "VSAM"), ("files", "FILE")):
            for c in f.get(key, []):
                store_users[f"{kind}:{c['name']}"].add(pid)
                edges.append({"from": f"PGM:{pid}", "to": f"{kind}:{c['name']}", "type": "uses", "file": c["file"], "line": c["line"]})
        if f.get("ims_dli"):
            store_users["IMS:DLI"].add(pid)
            edges.append({"from": f"PGM:{pid}", "to": "IMS:DLI", "type": "uses", "file": f["ims_dli"][0]["file"], "line": f["ims_dli"][0]["line"]})
    for cpy, users in copy_users.items():
        node(f"CPY:{cpy}", "copybook", used_by=len(users))
    for st, users in store_users.items():
        node(st, "datastore", used_by=len(users))
    job_programs = defaultdict(list)
    for j in inv.get("jobs", []):
        node(f"JOB:{j['job']}", "job", file=j["file"])
        # v2 inventories list every program a job runs, including through PROCs, DFSRRC00 and DSN RUN
        runs = j.get("programs_run")
        if runs is None:
            runs = [{"program": s.get("program"), "file": s["file"], "line": s["line"]} for s in j["steps"]]
        for r in runs:
            if r.get("program") in programs:
                job_programs[j["job"]].append(r["program"])
                edges.append({"from": f"JOB:{j['job']}", "to": f"PGM:{r['program']}", "type": "executes", "file": r["file"], "line": r["line"]})

    comps = tarjan(list(programs), {k: sorted(v) for k, v in calls.items()})
    comp_of = {p: i for i, c in enumerate(comps) for p in c}
    level = {}
    for i, comp in enumerate(comps):  # callees appear first
        deps = {comp_of[c] for p in comp for c in calls.get(p, ()) if comp_of[c] != i}
        level[i] = 1 + max((level[d] for d in deps), default=-1)
    waves = defaultdict(list)
    for i, comp in enumerate(comps):
        waves[level[i]].append({
            "programs": comp,
            "cycle": len(comp) > 1,
            "loc": sum(programs[p]["loc"] for p in comp),
            "runtime": sorted({programs[p]["runtime"] for p in comp}),
            "calls_into_earlier_waves": sorted({c for p in comp for c in calls.get(p, ()) if comp_of[c] != i}),
        })
    system = ("DFH", "CMQ", "SQLCA", "SQLDA")
    shared = sorted(([c, len(u)] for c, u in copy_users.items()
                     if len(u) >= a.shared_threshold and not c.startswith(system)), key=lambda x: -x[1])
    os.makedirs(a.out, exist_ok=True)
    json.dump({"schema": "mainframe-graph/v1", "nodes": nodes, "edges": edges}, open(os.path.join(a.out, "graph.json"), "w"), indent=2)
    wave_list = [{"wave": w, "units": sorted(units, key=lambda u: -u["loc"]),
                  "loc": sum(u["loc"] for u in units)} for w, units in sorted(waves.items())]
    json.dump({"schema": "migration-waves/v1", "status": "PROPOSED - requires human approval",
               "ordering": "wave 0 has no calls into other in-scope programs; each later wave only calls earlier waves",
               "shared_contracts": [{"copybook": c, "used_by_programs": n} for c, n in shared],
               "batch_jobs": {k: v for k, v in sorted(job_programs.items())},
               "waves": wave_list}, open(os.path.join(a.out, "waves.json"), "w"), indent=2)

    def mid(s):
        return "".join(ch if ch.isalnum() else "_" for ch in s)
    mmd = ["flowchart LR"]
    for n in nodes:
        if n["kind"] == "program":
            mmd.append(f'  {mid(n["id"])}["{n["id"][4:]} ({n["runtime"]}, {n["loc"]} LOC)"]')
        elif n["kind"] == "datastore":
            mmd.append(f'  {mid(n["id"])}[("{n["id"]}")]')
        elif n["kind"] == "job":
            mmd.append(f'  {mid(n["id"])}{{{{"{n["id"]}"}}}}')
    seen = set()
    for e in edges:
        if e["type"] == "copies":
            continue  # copybook edges make the picture unreadable; they are in graph.json
        k = (e["from"], e["to"])
        if k in seen:
            continue
        seen.add(k)
        mmd.append(f'  {mid(e["from"])} -->|{e["type"]}| {mid(e["to"])}')
    open(os.path.join(a.out, "graph.mmd"), "w").write("\n".join(mmd) + "\n")
    print(json.dumps({"programs": len(programs), "call_edges": sum(len(v) for v in calls.values()),
                      "waves": len(wave_list), "cycles": sum(1 for c in comps if len(c) > 1),
                      "shared_contracts": len(shared)}, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
