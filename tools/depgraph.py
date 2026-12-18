#!/usr/bin/env python3
"""Phase 2 - Dependency graph and migration waves.

Reads inventory.json and builds a directed graph of:
  job -> program (JCL EXEC PGM / DSN RUN PROGRAM)
  job -> job     (scheduler order: Control-M conditions, CA-7 and other predecessors and triggers)
  program -> program (static CALL, CICS LINK/XCTL)
  program -> copybook (COPY / %INCLUDE / EXEC SQL INCLUDE)
  program -> data store (Db2 table, VSAM/CICS file, IMS, sequential file)

Then proposes migration *waves*: strongly-connected components of the
program-call graph, ordered leaves-first, so that every program is migrated
after the programs it calls. Scheduler order also counts: a program run by a
job that the scheduler starts after another job is migrated after the programs
of that earlier job, so its parity inputs can come from migrated code. Order
passes through jobs that run no in-scope program.

A daily schedule often loops: the last job triggers the first job of the next
run. Each cycle of jobs is cut at its start-of-day job: the job whose links
back from inside the cycle, once ignored, leave no cycle, choosing the one
with the fewest distinct jobs linking back when several qualify. Those links
back are listed under scheduler.next_cycle_edges (with file:line) and not used
for order; the rest of the cycle's order is kept. A cycle with no clear start
(a tie, as in a plain ring, or no job that breaks it) is left whole, listed
under scheduler.unbroken_cycles, and all its edges become order conflicts.

A scheduler edge that would contradict the call graph or close a cycle is not
used and is listed under scheduler.order_conflicts. Scheduler input the inventory could not read, and
dependencies on jobs with no JCL in the export, are listed under
scheduler.gaps rather than dropped. Copybooks shared by many programs are
flagged as "shared contracts" because their Java record / PostgreSQL table
must be settled before any dependent program is translated.

Each unit in waves.json carries the products its programs use (from the
inventory technology profile) with the kit's support level.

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

import tech_detect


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


def base_name(path):
    return os.path.splitext(os.path.basename(path))[0].upper()


def scheduler_order(inv, job_programs):
    """Program pairs (later, earlier, evidence) implied by scheduler order, job edges and gaps.

    Order passes through jobs that run no in-scope program (and jobs with no JCL), so
    A -> utility-only job -> C still puts C's programs after A's."""
    deps = inv.get("xref", {}).get("scheduler", {}).get("dependencies", [])
    member_of = {sj["name"]: sj.get("member") or sj["name"] for sj in inv.get("scheduler", {}).get("jobs", [])}
    jcl = {}
    for j in inv.get("jobs", []):
        if j.get("kind", "job") == "job":
            jcl[j["job"]] = j["job"]
            jcl.setdefault(base_name(j["file"]), j["job"])

    def resolve(name):
        for cand in (name, member_of.get(name)):
            if cand in jcl:
                return jcl[cand]
        return None

    preds, links, gaps, seen_gap = defaultdict(list), [], [], set()
    for d in deps:
        ends = []
        for name in (d["from"], d["to"]):
            r = resolve(name)
            if r is None and name not in seen_gap:
                seen_gap.add(name)
                gaps.append({"job": name, "reason": "scheduler dependency on a job with no JCL in the export; "
                             "order passes through it but its own programs are unknown",
                             "via": d.get("via"), "file": d.get("file"), "line": d.get("line")})
            ends.append(r or "?" + name)
        a, b = ends
        if a == b:
            continue
        preds[b].append((a, d))
        links.append((a, b, d))
    next_cycle, unbroken = break_schedule_cycles(preds)
    cut = {id(e["dep"]) for e in next_cycle}
    job_edges = []
    for a, b, d in links:
        if not a.startswith("?") and not b.startswith("?"):
            e = {"from": f"JOB:{a}", "to": f"JOB:{b}", "type": "precedes", "via": d.get("via"),
                 "file": d.get("file"), "line": d.get("line")}
            if id(d) in cut:
                e["next_cycle"] = True
            job_edges.append(e)
    for g in inv.get("parse_gaps", []):
        if str(g.get("kind", "")).startswith("scheduler_"):
            gaps.append({"file": g["file"], "reason": "scheduler input not fully read: " + g["reason"]})

    pairs = []
    for job in sorted(preds):
        mine = sorted(set(job_programs.get(job, ())))
        if not mine:
            continue
        stack, seen = [(job, None)], {job}
        while stack:
            cur, first = stack.pop()
            for up, d in sorted(preds.get(cur, ()), key=lambda x: (x[0], x[1].get("line") or 0)):
                if up in seen:
                    continue
                seen.add(up)
                ev = first or d
                theirs = sorted(set(job_programs.get(up, ())))
                if theirs:
                    for p in mine:
                        for q in theirs:
                            if p != q:
                                pairs.append((p, q, {"jobs": "%s -> %s" % (up.lstrip("?"), job), "via": ev.get("via"),
                                                     "file": ev.get("file"), "line": ev.get("line")}))
                else:
                    stack.append((up, ev))
    next_cycle = [{"from": e["dep"]["from"], "to": e["dep"]["to"], "via": e["dep"].get("via"),
                   "file": e["dep"].get("file"), "line": e["dep"].get("line"), "start_job": e["start"],
                   "cycle": e["cycle"]} for e in next_cycle]
    return pairs, job_edges, gaps, len(deps), next_cycle, unbroken


def break_schedule_cycles(preds):
    """Cut each job-level scheduler cycle at its start-of-day job; mutates preds.

    A job S of a cycle qualifies as start-of-day when dropping the cycle's links into S leaves the
    cycle without a loop; among qualifying jobs the one with the fewest distinct jobs linking back
    into it wins. Its links back are next-cycle links (the next run of the schedule), not order.
    A tie or no qualifying job means no clear start: the cycle is left intact, so its edges become
    order conflicts. Only the graph's shape decides, never input or processing order."""
    succ = defaultdict(set)
    for b, ps in preds.items():
        for a, _ in ps:
            succ[a].add(b)
    nodes = sorted(set(succ) | set(preds))
    cut, unbroken = [], []
    for comp in tarjan(nodes, {n: sorted(succ.get(n, ())) for n in nodes}):
        if len(comp) < 2:
            continue
        members = set(comp)
        cost = {}
        for s in comp:
            inner = {n: sorted(m for m in succ.get(n, ()) if m in members and m != s) for n in comp}
            if all(len(c) == 1 for c in tarjan(comp, inner)):
                cost[s] = len({a for a, _ in preds[s] if a in members})
        best = min(cost.values(), default=None)
        starts = sorted(s for s, c in cost.items() if c == best)
        names = [n.lstrip("?") for n in comp]
        if len(starts) != 1:
            unbroken.append({"jobs": names, "candidates": [s.lstrip("?") for s in starts],
                             "reason": "no clear start-of-day job (%s); every scheduler edge in this cycle is "
                                       "an order conflict" % ("candidates tie: " + ", ".join(
                                           s.lstrip("?") for s in starts) if starts else "no job breaks the cycle")})
            continue
        s = starts[0]
        back = sorted((p for p in preds[s] if p[0] in members), key=lambda p: (p[0], p[1].get("file") or "",
                                                                              p[1].get("line") or 0))
        preds[s] = [p for p in preds[s] if p[0] not in members]
        cut.extend({"dep": d, "start": s.lstrip("?"), "cycle": names} for _, d in back)
    return cut, unbroken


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

    pairs, job_edges, sched_gaps, n_deps, next_cycle, unbroken = scheduler_order(inv, job_programs)
    in_unbroken = {j for c in unbroken for j in c["jobs"]}
    edges.extend(job_edges)

    comps = tarjan(list(programs), {k: sorted(v) for k, v in calls.items()})
    comp_of = {p: i for i, c in enumerate(comps) for p in c}
    dep_c = {i: {comp_of[c] for p in comp for c in calls.get(p, ()) if comp_of[c] != i} for i, comp in enumerate(comps)}

    def reaches(src, dst):
        stack, seen = [src], {src}
        while stack:
            for n in dep_c[stack.pop()]:
                if n == dst:
                    return True
                if n not in seen:
                    seen.add(n)
                    stack.append(n)
        return False

    # Scheduler edges against the call graph are dropped first; then every scheduler edge inside a
    # cycle of the combined graph is dropped, so the result never depends on processing order.
    conflicts, sched = [], []
    for p, q, ev in sorted(pairs, key=lambda x: (x[0], x[1], x[2]["jobs"])):
        if p not in comp_of or q not in comp_of or comp_of[p] == comp_of[q]:
            continue
        if reaches(comp_of[q], comp_of[p]):
            conflicts.append(dict(program=p, after=q, **ev, reason="contradicts the call graph; not used for waves"))
        else:
            sched.append((p, q, ev))
    combined = {i: set(d) for i, d in dep_c.items()}
    for p, q, _ in sched:
        combined[comp_of[p]].add(comp_of[q])
    scc_of = {c: k for k, cs in enumerate(tarjan(list(combined), {i: sorted(d) for i, d in combined.items()}))
              for c in cs}
    sched_after, used = defaultdict(set), set()
    for p, q, ev in sched:
        ci, cj = comp_of[p], comp_of[q]
        if scc_of[ci] == scc_of[cj]:
            jobs = {j.strip() for j in ev["jobs"].split("->")}
            why = " with no clear start-of-day job" if jobs <= in_unbroken else ""
            conflicts.append(dict(program=p, after=q, **ev, reason="part of a cycle in the scheduler order%s; "
                                  "not used for waves" % why))
            continue
        if cj not in dep_c[ci]:
            used.add((ci, cj))
        sched_after[ci].add(q)
    for ci, cj in used:
        dep_c[ci].add(cj)
    used = len(used)

    level = {}

    def lvl(i):
        if i not in level:
            level[i] = 1 + max((lvl(d) for d in sorted(dep_c[i])), default=-1)
        return level[i]

    prof = inv.get("technology_profile")
    by_file = tech_detect.products_by_file(prof) if prof else {}
    rank = {pp["name"]: (k, pp["support"]) for k, pp in enumerate(prof["products"])} if prof else {}

    def technologies(comp):
        names = {n for p in comp for n in by_file.get(programs[p]["file"], ())}
        return [{"name": n, "support": rank[n][1]} for n in sorted(names, key=lambda n: rank[n][0])]

    waves = defaultdict(list)
    for i, comp in enumerate(comps):
        waves[lvl(i)].append({
            "programs": comp,
            "cycle": len(comp) > 1,
            "loc": sum(programs[p]["loc"] for p in comp),
            "runtime": sorted({programs[p]["runtime"] for p in comp}),
            "calls_into_earlier_waves": sorted({c for p in comp for c in calls.get(p, ()) if comp_of[c] != i}),
            "scheduled_after": sorted(sched_after[i]),
            "technologies": technologies(comp),
        })
    system = ("DFH", "CMQ", "SQLCA", "SQLDA")
    shared = sorted(([c, len(u)] for c, u in copy_users.items()
                     if len(u) >= a.shared_threshold and not c.startswith(system)), key=lambda x: -x[1])
    os.makedirs(a.out, exist_ok=True)
    json.dump({"schema": "mainframe-graph/v1", "nodes": nodes, "edges": edges}, open(os.path.join(a.out, "graph.json"), "w"), indent=2)
    wave_list = [{"wave": w, "units": sorted(units, key=lambda u: -u["loc"]),
                  "loc": sum(u["loc"] for u in units)} for w, units in sorted(waves.items())]
    json.dump({"schema": "migration-waves/v1", "status": "PROPOSED - requires human approval",
               "ordering": "wave 0 has no calls into other in-scope programs and no scheduler predecessors; each "
                           "later wave only calls earlier waves and runs after them in the schedule",
               "shared_contracts": [{"copybook": c, "used_by_programs": n} for c, n in shared],
               "batch_jobs": {k: v for k, v in sorted(job_programs.items())},
               "scheduler": {"dependencies": n_deps, "job_edges": len(job_edges), "program_order_edges": used,
                             "gaps": sched_gaps, "next_cycle_edges": next_cycle, "unbroken_cycles": unbroken,
                             "order_conflicts": conflicts},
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
                      "shared_contracts": len(shared), "scheduler_job_edges": len(job_edges),
                      "scheduler_program_order_edges": used, "scheduler_gaps": len(sched_gaps),
                      "scheduler_next_cycle_edges": len(next_cycle), "scheduler_unbroken_cycles": len(unbroken),
                      "scheduler_order_conflicts": len(conflicts)}, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
