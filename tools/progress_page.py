#!/usr/bin/env python3
"""Progress page: one static HTML file that shows a human where the migration stands.

It is rendered entirely from the existing sources of truth, never from hand-entered status:
  runner/phases.json                           phases, gates, human gates
  <artifacts>/.runner-state.json               gate results, approvals, history (incl. approval-cleared)
  <artifacts>/inventory/inventory.json         summary, technology profile, gaps (phase 1)
  <artifacts>/inventory/FINDINGS.md            "Open questions" section (phase 1)
  knowledge-sources.json, knowledge/claims.json  intake status, contradictions with the code
  <artifacts>/graph/waves.json                 wave plan (phase 2)
  <artifacts>/rules/                           rule catalog: status, approvals, open questions (phase 3)
  <artifacts>/parity/report.json               parity results (phase 7)
  <artifacts>/scopes/                          scope definitions, closures and boundary decisions; with scopes the
                                               state is runner-state/v2 and the page adds a scopes x phases matrix
  approvers.json (approval.registry)           approver public keys; an approval counts only when its signature verifies
                                               (tools/approvals.py), otherwise the page shows it as not counting

The runner regenerates it after every state change (run --runtime ide, gate, approve), so it is
current whenever .runner-state.json is. Browsers block file:// fetches, so the page is static
and self-contained: open <artifacts>/progress.html from disk.

Usage:  python3 tools/progress_page.py --config modernize.config.json [--out <artifacts>/progress.html]
Python 3 stdlib only; deterministic for the same inputs (it shows the state's own timestamps).
"""
import argparse
import os
import re
import sys

from approvals import DEFINITION, EXCEPTIONS, load_registry, problem as approval_problem
from kit_html import cards, esc, load_config, load_json, markdown_section, merged_rules, page, pill, table, table_rows, write
from knowledge import sources_path
from scope import decision_word, read_decisions

KIT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
STATUS = {
    "approved": ("approved", "ok"), "passed": ("gate passed", "ok"), "awaiting-approval": ("awaiting approval", "hold"),
    "failed": ("gate failed", "bad"), "in-progress": ("in progress", "info"), "gate-skipped": ("gate skipped", "warn"),
    "stale": ("stale", "warn"), "unverified": ("approval does not count", "bad"),
}
FOUNDATION = "shared"
FOUNDATION_PHASES = ("4-data", "6-generate")
SUPPORT_CLS = {"deep": "ok", "partial": "warn", "detected": "hold", "unsupported": "bad"}
TPL = re.compile(r"\{\{\s*([\w.]+)\s*\}\}")


def tpl(s, ctx):
    def rep(m):
        v = ctx
        for k in m.group(1).split("."):
            v = v.get(k) if isinstance(v, dict) else None
        return m.group(0) if v is None else str(v)
    return TPL.sub(rep, s)


def phase_done(p, st):
    s = st.get("status")
    return s == "approved" or (s == "passed" and not p.get("human_gate"))


def find_phases(kit):
    for cand in (os.path.join(kit, "runner", "phases.json"),):
        d = load_json(cand)
        if d:
            return d["phases"]
    return []


def rel(path, base):
    return os.path.relpath(path, base).replace(os.sep, "/")


def delegated_note(st):
    if not st.get("delegated_by"):
        return ""
    return "<br>%s" % pill("recorded by an agent, delegated by %s" % st["delegated_by"], "warn")


def unverified_note(st):
    return "<br>%s" % pill("does not count: %s" % st["unverified"], "bad") if st.get("unverified") else ""


def mark_unverified(state_doc, reg, project):
    """Approvals whose signature does not verify get status "unverified" (and the reason), so nothing below counts them."""
    out = []

    def check(label, rec, kind, phase, scope):
        if rec and rec.get("approved_by"):
            why = approval_problem(rec, reg, project, kind, phase, scope)
            if why:
                rec.update(status="unverified", unverified=why)
                out.append((label, rec))
    v2 = state_doc.get("schema") == "runner-state/v2"
    for pid, rec in sorted((state_doc.get("phases") or {}).items()):
        check(pid, rec, "phase", pid, "")
    check("7-verify exceptions", state_doc.get("exceptions"), EXCEPTIONS, EXCEPTIONS, "")
    for sid, sc in sorted((state_doc.get("scopes") or {}).items()):
        check("scope %s definition" % sid, sc.get("definition"), DEFINITION, DEFINITION, sid)
        check("7-verify exceptions (scope %s)" % sid, sc.get("exceptions"), EXCEPTIONS, EXCEPTIONS, "" if sid == "all" else sid)
        for pid, rec in sorted((sc.get("phases") or {}).items()):
            check("%s (scope %s)" % (pid, sid) if v2 else pid, rec, "phase", pid, sid)
    return out


def gate_records(state_doc, own, sphases, art):
    """(label, record, human gate) for every gate that applies: system phases, then each scope's definition and phases."""
    out = [(p["id"], (state_doc.get("phases") or {}).get(p["id"], {}), bool(p.get("human_gate"))) for p in own]
    if state_doc.get("schema") != "runner-state/v2":
        return out
    sdir = os.path.join(art, "scopes")
    files = sorted(f[:-5] for f in os.listdir(sdir) if f.endswith(".json")) if os.path.isdir(sdir) else []
    recorded = state_doc.get("scopes") or {}
    for sid in sorted(set(files) | set(recorded)):
        doc = load_json(os.path.join(sdir, sid + ".json")) or {}
        rec = recorded.get(sid, {})
        found = sid == FOUNDATION and doc.get("kind") == "foundation"
        if sid != "all":
            out.append(("scope %s definition" % sid, rec.get("definition") or {}, True))
        for p in sphases:
            if (found and p["id"] not in FOUNDATION_PHASES) or (doc.get("poc") is True and p is sphases[-1]):
                continue
            out.append(("%s (scope %s)" % (p["id"], sid), (rec.get("phases") or {}).get(p["id"], {}), bool(p.get("human_gate"))))
    return out


def drift_note(st, key, drifted):
    if key not in drifted:
        return ""
    return "<br>%s" % pill("stale: outputs changed since %s" % ("approval" if st.get("approved_by") else "the gate"), "warn")


def build(cfg, root, out, kit=KIT, drifted=frozenset()):
    paths = cfg.get("paths", {})
    art = os.path.join(root, paths.get("artifacts", "modernization"))
    out_dir = os.path.dirname(os.path.abspath(out))
    phases = find_phases(kit)
    state_path = os.path.join(art, ".runner-state.json")
    state_doc = load_json(state_path) or {}
    v2 = state_doc.get("schema") == "runner-state/v2"
    reg = load_registry(root, cfg)
    unverified = mark_unverified(state_doc, reg, cfg.get("project"))
    state = state_doc.get("phases", {})
    sys_last = next((i for i, p in enumerate(phases) if p["id"] == "2-graph"), len(phases) - 1)
    scoped = {p["id"] for p in phases[sys_last + 1:]} if v2 else set()
    own = [p for p in phases if p["id"] not in scoped]
    inv_path = os.path.join(art, "inventory", "inventory.json")
    inv = load_json(inv_path)
    findings = os.path.join(art, "inventory", "FINDINGS.md")
    waves_path = os.path.join(art, "graph", "waves.json")
    waves = load_json(waves_path)
    rules = merged_rules(os.path.join(art, "rules"))
    parity_path = os.path.join(art, "parity", "report.json")
    parity = load_json(parity_path)
    ks_path = sources_path(cfg, root)
    ks = load_json(ks_path)
    claims_path = os.path.join(art, "knowledge", "claims.json")
    claims = (load_json(claims_path) or {}).get("claims", []) if ks else []
    wiki_index = os.path.join(art, "wiki", "index.html")
    ctx = dict(cfg, pkg=rel(kit, root), configPath="modernize.config.json",
               paths=dict(paths, knowledgeSources=rel(ks_path, root)),
               scope={"id": "", "sub": "", "programsArg": "", "casesArg": "", "scopeArg": "", "dir": "",
                      "threshold": (cfg.get("parity") or {}).get("thresholdPct")})

    def link(path, text=None):
        if os.path.exists(path):
            return '<a href="%s">%s</a>' % (esc(rel(path, out_dir)), esc(text or rel(path, root)))
        return '<span class="muted">%s (not yet)</span>' % esc(text or rel(path, root))

    body = []
    recs = list(state.values()) + [r for sc in state_doc.get("scopes", {}).values() for r in [sc.get("definition", {})] + list(sc.get("phases", {}).values())]
    latest = max([s.get("at", "") or "" for s in recs] + [s.get("approved_at", "") or "" for s in recs] + [""])
    body.append("<h1>%s: migration progress</h1>" % esc(cfg.get("project") or "Legacy system"))
    body.append('<p class="lede">Rendered from the kit\'s records: %s, %s and the phase outputs linked below. Nothing on this page is '
                'typed by hand; the runner regenerates it after every <code>run</code>, <code>gate</code> and <code>approve</code>.%s</p>' % (
                    link(state_path, ".runner-state.json"), link(os.path.join(kit, "runner", "phases.json"), "runner/phases.json"),
                    " State last changed %s (UTC)." % esc(latest.replace("T", " ")[:19]) if latest else ""))

    # --- next action ---
    nxt = None
    for p in own:
        st = state.get(p["id"], {})
        if not phase_done(p, st):
            nxt = (p, st)
            break
    if nxt:
        p, st = nxt
        s = st.get("status")
        if s == "awaiting-approval":
            msg = "<b>%s</b> passed its gate and waits for a named human: %s A person runs <code>node %s/runner/modernize.mjs approve %s --by \"Name, role\"</code>; agents never approve." % (
                esc(p["id"]), esc(p.get("approval")), esc(ctx["pkg"]), esc(p["id"]))
            cls = "info"
        elif s == "failed":
            msg = "<b>%s</b>: the last gate failed. Fix the first failure below and rerun <code>gate %s</code>." % (esc(p["id"]), esc(p["id"]))
            cls = "bad"
        elif s == "in-progress":
            msg = "<b>%s</b> is in progress. Finish with <code>node %s/runner/modernize.mjs gate %s</code>." % (esc(p["id"]), esc(ctx["pkg"]), esc(p["id"]))
            cls = "info"
        else:
            msg = "Next: start <b>%s</b> (%s) with <code>node %s/runner/modernize.mjs run %s --runtime ide</code>." % (
                esc(p["id"]), esc(p["title"]), esc(ctx["pkg"]), esc(p["id"]))
            cls = "warn" if s else "info"
        body.append('<div class="box %s">%s</div>' % (cls, msg))
    elif v2:
        body.append('<div class="box ok">The system phases are done; phases %s to %s run per scope. Each scope\'s next step is in the '
                    '<a href="#scopes">Scopes</a> matrix.</div>' % (esc(phases[sys_last + 1]["id"]), esc(phases[-1]["id"])))
    elif phases:
        body.append('<div class="box ok">Every phase gate has passed and every human gate is approved.</div>')

    if unverified:
        body.append('<div class="box bad"><b>Approvals that do not count.</b> %d recorded approval(s) do not verify against the approver '
                    'registry (%s), so the runner treats those phases as not approved: %s. A named human approves them again with their own key.</div>' % (
                        len(unverified), esc(reg["source"]), "; ".join("%s (%s): %s" % (esc(k), esc(r.get("approved_by")), esc(r["unverified"])) for k, r in unverified)))
    elif not reg.get("ref"):
        body.append('<div class="box warn"><b>Approver registry not pinned.</b> %s. Any edit in this checkout can add an approver, so '
                    'these approvals are only as trustworthy as the checkout. Remove <code>approval.trustWorkingTree</code> and set '
                    '<code>approval.trustRef</code> to a protected branch; CI runs <code>verify-approvals --trust-ref &lt;branch&gt;</code>.</div>' % esc(reg["source"]))
    recs_all = gate_records(state_doc, own, phases[sys_last + 1:] if v2 else [], art)
    deleg = [(k, r) for k, r, _ in recs_all if r.get("delegated_by") and r.get("status") == "approved"]
    if deleg:
        body.append('<div class="box warn"><b>Delegated approvals.</b> %d approval(s) in force were signed with a delegate key that a human '
                    'issued to an agent, not by the approver in their own terminal: %s</div>' % (
                        len(deleg), "; ".join("%s approved as %s, delegated by %s" % (esc(k), esc(r.get("approved_by")), esc(r.get("delegated_by"))) for k, r in deleg)))
    failed = [(k, r) for k, r, _ in recs_all if r.get("status") == "failed"]
    if failed:
        body.append('<div class="box bad"><b>Failed gates.</b> %s</div>' % "; ".join(
            "%s%s" % (esc(k), ": " + esc((r.get("gate_failures") or [""])[0])[:200] if r.get("gate_failures") else "") for k, r in failed))
    done = sum(1 for p in own if phase_done(p, state.get(p["id"], {})))
    human = [(k, r) for k, r, h in recs_all if h]
    scope_recs = recs_all[len(own):]
    open_q = []
    body.append(cards([("%d / %d" % (done, len(own)), "system phases done" if v2 else "phases done")]
                      + ([("%d / %d" % (sum(1 for k, r, h in scope_recs if r.get("status") == "approved" or (r.get("status") == "passed" and not h)),
                                       len(scope_recs)), "scope gates done")] if v2 else [])
                      + [("%d / %d" % (sum(1 for k, r in human if r.get("status") == "approved"), len(human)), "human approvals in force"),
                         (len(failed), "failed gates"),
                         (sum(len([x for x in r.get("history", []) if x.get("event") == "approval-cleared"]) for k, r, _ in recs_all), "approvals withdrawn (history)")]))

    # --- phases ---
    body.append("<h2>Phases</h2>")
    rows = []
    for i, p in enumerate(phases):
        st = state.get(p["id"], {})
        label, cls = STATUS.get(st.get("status"), ("not started", "idle"))
        if p["id"] in scoped:
            st, label, cls = {}, "per scope", "info"
        gate = p.get("gate") or {}
        checks = []
        for f in gate.get("files", []):
            if p["id"] in scoped:
                checks.append("per scope: <code>%s</code>" % esc(tpl(f, dict(ctx, scope=dict(ctx["scope"], sub="/<scope>")))))
                continue
            path = os.path.join(root, tpl(f, ctx))
            checks.append("%s %s" % ("&#10003;" if os.path.exists(path) else "&#10007;", link(path)))
        for g in gate.get("globs", []):
            checks.append("glob <code>%s</code>" % esc(tpl(g, ctx)))
        for c in gate.get("commands", []):
            tool = re.search(r"tools/(\w+\.py)", c)
            checks.append("runs <code>%s</code>" % esc(tool.group(1) if tool else tpl(c, ctx).split()[0]))
        appr = ""
        if p["id"] in scoped:
            appr = '<span class="small">%s, per scope (<a href="#scopes">Scopes</a>)</span>' % esc(p.get("approval") or "none") if p.get("human_gate") else ""
        elif p.get("human_gate"):
            if st.get("unverified"):
                appr = "%s<br><b>%s</b>%s" % (pill("approval does not count", "bad"), esc(st["approved_by"]), unverified_note(st))
            elif st.get("approved_by"):
                appr = "%s<br><b>%s</b><br><span class=\"small muted\">%s%s</span>%s" % (
                    pill("approved", "ok"), esc(st["approved_by"]), esc((st.get("approved_at") or "")[:19].replace("T", " ")),
                    " &middot; " + esc(st["note"]) if st.get("note") else "", delegated_note(st))
            else:
                appr = "%s<br><span class=\"small\">%s</span>" % (pill("needs approval", "hold" if st.get("status") == "awaiting-approval" else "idle"), esc(p.get("approval")))
        fails = st.get("gate_failures") or []
        hist = st.get("history") or []
        extra = ""
        if fails:
            extra += '<div class="box bad small"><b>Gate failures</b><ul class="tight">%s</ul></div>' % "".join("<li><code>%s</code></li>" % esc(f) for f in fails[:8])
        if hist:
            extra += '<div class="small muted"><b>History</b><ul class="tight">%s</ul></div>' % "".join(
                "<li>%s: approval by %s (given %s%s%s) cleared %s, %s</li>" % (
                    esc(h.get("event")), esc(h.get("approved_by")), esc((h.get("approved_at") or "")[:19].replace("T", " ")),
                    ", note: " + esc(h["note"]) if h.get("note") else "",
                    ", recorded by an agent, delegated by " + esc(h["delegated_by"]) if h.get("delegated_by") else "",
                    esc((h.get("cleared_at") or "")[:19].replace("T", " ")), esc(h.get("reason"))) for h in hist)
        rows.append(["<b>%s</b><br>%s%s" % (esc(p["id"]), esc(p["title"]), extra),
                     "%s<br><span class=\"small muted\">%s%s</span>%s" % (pill(label, cls), esc((st.get("at") or "")[:19].replace("T", " ")),
                                                                      " &middot; " + esc(st["runtime"]) if st.get("runtime") else "",
                                                                      drift_note(st, p["id"], drifted)),
                     '<div class="small">%s</div>' % "<br>".join(checks), appr or '<span class="muted small">none</span>'])
    body.append(table(["Phase", "Status", "Gate checks", "Human gate"], rows, "runner/phases.json not found."))
    if v2:
        body.append(scopes_section(state_doc, phases[sys_last + 1:], art, inv, ctx, link, drifted))

    # --- inventory and gaps ---
    body.append("<h2>Inventory</h2>")
    if inv:
        s = inv.get("summary", {})
        body.append(cards([(s.get("programs", 0), "programs"), (sum((s.get("code_loc_by_language") or {}).values()), "lines of code"),
                           (s.get("cics_transactions", 0), "transactions"), (s.get("jcl_jobs", 0), "batch jobs"),
                           (s.get("datasets", 0), "datasets"), (s.get("technology_products", 0), "products detected")]))
        body.append('<p class="small">%s &middot; %s &middot; %s &middot; %s</p>' % (
            link(os.path.join(art, "inventory", "INVENTORY.md"), "INVENTORY.md"), link(findings, "FINDINGS.md"),
            link(wiki_index, "Repository wiki"), link(os.path.join(art, "graph", "WAVES.md"), "WAVES.md")))
        tp = inv.get("technology_profile", {})
        body.append("<h3>Technology profile</h3>")
        prods = sorted(tp.get("products", []), key=lambda x: (["unsupported", "detected", "partial", "deep"].index(x.get("support", "deep")), x["name"]))
        body.append("<p>%s</p>" % " ".join(pill("%s: %s" % (x["name"], x["support"]), SUPPORT_CLS.get(x["support"], "idle")) for x in prods))
        x = inv.get("xref", {})
        gaps = [["Technology below deep support", "%s" % esc(", ".join("%s (%s)" % (g["name"], g["support"]) for g in tp.get("gaps", [])) or "none")],
                ["Programs referenced but missing", esc(", ".join(m["name"] for m in x.get("programs_missing", [])) or "none")],
                ["Programs with no inbound reference", esc(", ".join(x.get("programs_unreferenced", [])) or "none")],
                ["Dynamic targets unresolved", esc(", ".join("%s %s" % (d["program"], d.get("data_name")) for d in x.get("unresolved_dynamic_targets", [])) or "none")],
                ["Members not fully read (parse gaps)", "<br>".join(esc("%s: %s" % (g["file"], g.get("reason", ""))) for g in inv.get("parse_gaps", [])) or "none"],
                ["Scheduled jobs without JCL", esc(", ".join(x.get("scheduler", {}).get("scheduled_without_jcl", [])) or "none")]]
        if waves:
            seen = {(g["file"], g.get("reason")) for g in inv.get("parse_gaps", [])}
            sg = [g for g in waves.get("scheduler", {}).get("gaps", []) if g.get("job") or (g.get("file"), g.get("reason", "").replace("scheduler input not fully read: ", "", 1)) not in seen]
            gaps.append(["Scheduler input not fully read or jobs without JCL", esc("; ".join(
                ("%s: %s" % (g["job"], "no JCL") if g.get("job") else "%s: %s" % (g.get("file"), g.get("reason", ""))[:160]) for g in sg) or "none")])
            gaps.append(["Scheduler loops without a start-of-day job", esc("; ".join(", ".join(u.get("jobs", [])) for u in waves.get("scheduler", {}).get("unbroken_cycles", [])) or "none")])
        body.append("<h3>Gaps</h3>" + table(["Gap", "Items"], gaps))
        open_q += [("Inventory: not determinable from the export", esc(o), "") for o in tp.get("open_points", [])]
    else:
        body.append('<p class="muted">Phase 1 has not produced inventory.json yet.</p>')

    rows = table_rows(markdown_section(findings, "Open questions"))
    sec = markdown_section(findings, "Open questions") or []
    if rows:
        open_q += [("FINDINGS.md", esc(" | ".join(c for c in r if c)), "") for r in rows]
    else:
        open_q += [("FINDINGS.md", esc(l.strip()[2:]), "") for l in sec if l.strip().startswith(("- ", "* "))]

    # --- knowledge sources ---
    body.append("<h2>External knowledge sources</h2>")
    if ks is None:
        body.append('<div class="box warn">Not asked yet: <code>%s</code> is missing. Phase 1 asks the user which ' % esc(rel(ks_path, root)) +
                    'external sources to consult (docs, wikis, runbooks, SME notes, tickets) and what each should inform.</div>')
    else:
        srcs = ks.get("sources") or []
        contra = [c for c in claims if c.get("verdict") == "contradicts"]
        unver = [c for c in claims if c.get("verdict") == "unverified"]
        body.append(cards([(len(srcs), "sources"), (len(claims), "claims checked"), (len(contra), "contradict the code"), (len(unver), "not checkable")]))
        if not srcs:
            body.append('<p class="muted">The user named no external source: %s</p>' % esc(ks.get("none_reason")))
        body.append(table(["Source", "Kind", "Informs", "Purpose"], [[esc("%s %s" % (s.get("id"), s.get("title"))), esc(s.get("kind")),
                                                                     esc(", ".join(s.get("informs") or [])), esc(s.get("purpose"))] for s in srcs], ""))
        if contra:
            body.append('<p class="small">%d contradiction(s) between external sources and the code; the code is authoritative. Details: %s</p>' % (
                len(contra), link(os.path.join(art, "wiki", "contradictions.html"), "wiki contradictions page")))
        open_q += [("Knowledge %s (%s)" % (c.get("id"), c.get("subject")), esc(c.get("statement")), esc(c.get("note"))) for c in unver]

    # --- waves ---
    body.append("<h2>Wave plan</h2>")
    if waves:
        st2 = state.get("2-graph", {})
        ok2 = bool(st2.get("approved_by")) and not st2.get("unverified")
        appr = "approved by %s" % st2["approved_by"] if ok2 else "not approved"
        body.append("<p>%s %s</p>" % (pill(waves.get("status", ""), "warn" if "PROPOSED" in str(waves.get("status")) else "ok"),
                                      pill("architecture lead: " + appr, "ok" if ok2 else "hold")))
        rows = []
        for w in waves.get("waves", []):
            units = w.get("units", [])
            progs = [p for u in units for p in u.get("programs", [])]
            below = sorted({"%s (%s)" % (t["name"], t["support"]) for u in units for t in u.get("technologies", []) if t.get("support") != "deep"})
            rows.append(["wave %s" % esc(w["wave"]), len(progs), format(sum(u.get("loc", 0) for u in units), ","),
                         esc(", ".join(progs[:14]) + (" +%d more" % (len(progs) - 14) if len(progs) > 14 else "")),
                         " ".join(pill(b, "warn") for b in below)])
        body.append(table(["Wave", "Programs", "LOC", "Members", "Below deep support"], rows))
        sw = waves.get("scheduler") or {}
        if sw:
            starts = sorted({e.get("start_job") for e in sw.get("next_cycle_edges", []) if e.get("start_job")})
            body.append('<p class="small"><b>Scheduler order:</b> %d dependencies, %d used to order programs; %d next-cycle link(s) ignored%s; '
                        '%d loop(s) without a start-of-day job; %d order conflict(s). %s</p>' % (
                            sw.get("dependencies", 0), sw.get("program_order_edges", 0), len(sw.get("next_cycle_edges", [])),
                            " (loop%s cut at %s)" % ("s" if len(starts) > 1 else "", esc(", ".join(starts))) if starts else "",
                            len(sw.get("unbroken_cycles", [])), len(sw.get("order_conflicts", [])),
                            link(os.path.join(art, "wiki", "schedule.html"), "Schedule in the wiki")))
            open_q += [("Wave plan: scheduler loop", "Which job starts the day in the loop %s?" % esc(", ".join(u.get("jobs", []))),
                        esc(u.get("reason"))) for u in sw.get("unbroken_cycles", [])]
            open_q += [("Wave plan: order conflict", "%s would run after %s (%s)" % (esc(c.get("program")), esc(c.get("after")), esc(c.get("jobs"))),
                        esc(c.get("reason"))) for c in sw.get("order_conflicts", [])]
    else:
        body.append('<p class="muted">Phase 2 has not produced waves.json yet.</p>')

    # --- rules ---
    body.append("<h2>Business rules</h2>")
    if rules is not None:
        by = {}
        for r in rules:
            by[r.get("status") or "?"] = by.get(r.get("status") or "?", 0) + 1
        body.append(cards([(len(rules), "rules")] + [(v, k) for k, v in sorted(by.items())]))
        open_q += [("Rule %s" % r.get("id"), esc(r.get("open_question")), esc(r.get("status"))) for r in rules if r.get("open_question")]
        body.append('<p class="small">%s</p>' % link(os.path.join(art, "rules", "TRACEABILITY.md"), "TRACEABILITY.md"))
    else:
        body.append('<p class="muted">Phase 3 has not produced a rule catalog yet.</p>')

    # --- parity ---
    body.append("<h2>Parity</h2>")
    if parity:
        s = parity.get("summary", {})
        ok = s.get("meets_threshold")
        body.append("<p>%s</p>" % pill("meets threshold" if ok else "below threshold", "ok" if ok else "bad"))
        body.append(cards([("%s%%" % s.get("functional_parity_pct"), "functional parity (all cases)"),
                           ("%s%%" % s.get("measured_parity_pct", s.get("functional_parity_pct")), "measured parity"),
                           ("%s%%" % s.get("record_parity_pct"), "record parity"), ("%s%%" % s.get("threshold_pct"), "threshold"),
                           ("%s / %s" % (s.get("cases_passing"), s.get("cases")), "cases passing"), (s.get("cases_not_measured", 0), "cases not measured")]))
        body.append(coverage_lines(s))
        body.append(table(["Case", "Result", "Files"], [[esc(r.get("case")), pill("pass", "ok") if r.get("pass") else pill("not measured", "warn") if r.get("measured") is False else pill("fail", "bad"),
                                                        esc(r.get("reason")) if r.get("measured") is False else
                                                        esc(", ".join("%s %s (%s/%s records)" % (f.get("file"), f.get("status"), f.get("matching"), f.get("records")) for f in r.get("files", [])))]
                                                       for r in parity.get("results", [])]))
        body.append('<p class="small">%s</p>' % link(os.path.join(art, "parity", "report.md"), "parity/report.md"))
    else:
        body.append('<p class="muted">Phase 7 has not produced parity/report.json yet.</p>')

    # --- open questions ---
    body.append("<h2>Open questions</h2>")
    body.append(table(["From", "Question", "Status / note"], [list(q) for q in open_q], "None recorded."))

    body.append("<h2>Sources of this page</h2><ul class=\"tight small\">%s</ul>" % "".join("<li>%s</li>" % link(p) for p in (
        os.path.join(kit, "runner", "phases.json"), state_path, inv_path, findings, ks_path, claims_path, waves_path,
        os.path.join(art, "rules"), parity_path)))
    return page("%s: migration progress" % (cfg.get("project") or "Legacy system"), "".join(body), cfg.get("project") or "Legacy system",
                subtitle="migration progress", nav=[("Repository wiki", rel(wiki_index, out_dir))])


def coverage_lines(s):
    out = []
    if s.get("programs"):
        p = s["programs"]
        out.append("Program coverage: %s of %s programs exercised by a measured case, %s by a passing case%s." % (
            p.get("measured"), p.get("total"), p.get("passing"), "; not measured: " + esc(", ".join(p["not_measured"])) if p.get("not_measured") else ""))
    if s.get("rules"):
        r = s["rules"]
        out.append("Rule coverage: %s of %s approved rules exercised by a measured case, %s by a passing case%s." % (
            r.get("exercised"), r.get("approved"), r.get("passing"), "; not exercised: " + esc(", ".join(r["not_exercised"])) if r.get("not_exercised") else ""))
    return '<p class="small">%s</p>' % "<br>".join(out) if out else ""


def cell(st, human, stale=False):
    label, cls = STATUS.get(st.get("status"), ("not started", "idle"))
    who = '<br><span class="small">%s</span>' % esc(st["approved_by"]) if human and st.get("approved_by") else ""
    return pill(label, cls) + who + (delegated_note(st) + unverified_note(st) if human else "") + (
        "<br>%s" % pill("stale: outputs changed", "warn") if stale else "")


def next_step(sid, definition, applicable, recs, pkg):
    run = "node %s/runner/modernize.mjs" % pkg
    d = definition.get("status")
    if sid != "all" and d != "approved":
        if d in ("awaiting-approval", "unverified"):
            return "The architecture lead approves the definition: <code>%s approve scope --scope %s --by \"Name, role\"</code>" % (esc(run), esc(sid))
        return "Record a decision for each boundary item, then <code>%s scope gate %s</code>" % (esc(run), esc(sid))
    for p in applicable:
        st = recs.get(p["id"], {})
        if not phase_done(p, st):
            s = st.get("status")
            if s == "awaiting-approval":
                return "%s waits for a named human: %s" % (esc(p["id"]), esc(p.get("approval")))
            if s in ("failed", "in-progress", "stale"):
                return "%s is %s: <code>%s gate %s --scope %s</code>" % (esc(p["id"]), esc(STATUS[s][0]), esc(run), esc(p["id"]), esc(sid))
            return "Start %s: <code>%s run %s --scope %s --runtime ide</code>" % (esc(p["id"]), esc(run), esc(p["id"]), esc(sid))
    return "Every applicable phase is done."


def scopes_section(state_doc, sphases, art, inv, ctx, link, drifted=frozenset()):
    """Scopes x phases matrix plus a coverage strip, from scopes/*.json, their closures and the v2 state."""
    sdir = os.path.join(art, "scopes")
    files = sorted(f[:-5] for f in os.listdir(sdir) if f.endswith(".json")) if os.path.isdir(sdir) else []
    recorded = state_doc.get("scopes", {})
    ids = sorted(set(files) | set(recorded), key=lambda x: (x == "all", x == FOUNDATION, x))
    out = ['<h2 id="scopes">Scopes</h2>',
           '<p class="small">Phases 0 to 2 cover the whole system; each scope carries its own chunk through the later phases. '
           'A proof of concept stops after 7-verify and has no cutover runbook until it is promoted.</p>']
    rows, owned, tx_in, jobs_in, pocs = [], set(), set(), set(), 0
    all_rules = merged_rules(os.path.join(art, "rules")) or []
    for sid in ids:
        doc = load_json(os.path.join(sdir, sid + ".json")) or {}
        c = load_json(os.path.join(sdir, sid, "closure.json")) or {}
        rec = recorded.get(sid, {})
        found = sid == FOUNDATION and doc.get("kind") == "foundation"
        poc = doc.get("poc") is True
        pocs += poc
        progs = [p["program"] for p in (c.get("programs") or {}).get("owned", [])]
        owned |= set(progs)
        tx_in |= {t["transid"] for t in (c.get("entry_points") or {}).get("transactions", [])}
        jobs_in |= set((c.get("entry_points") or {}).get("jobs", []))
        if found:
            size = "%d shared copybooks, %d data stores" % (len((c.get("copybooks") or {}).get("owned", [])), len(c.get("data_stores", [])))
        elif c:
            size = "%d programs, %s LOC, waves %s" % (len(progs), format(c.get("loc", 0), ","), ", ".join(map(str, c.get("waves", []))) or "-")
        else:
            size = "closure not computed yet" if sid != "all" else "recorded before scopes were defined"
        mine = [r for r in all_rules if str(r.get("id", ""))[3:str(r.get("id", "")).rfind("-")] in set(progs)]
        if progs and all_rules:
            size += '<br><span class="small">rules: %d approved of %d</span>' % (sum(1 for r in mine if r.get("status") == "approved"), len(mine))
        par = (load_json(os.path.join(art, "parity", sid, "report.json")) or {}).get("summary")
        if par:
            size += '<br>%s' % pill("parity %s%% (threshold %s%%)" % (par.get("functional_parity_pct"), par.get("threshold_pct")),
                                     "ok" if par.get("meets_threshold") else "bad")
            if "cases_measured" in par:
                size += '<br><span class="small">%s of %s cases measured (measured parity %s%%)</span>' % (
                    par.get("cases_measured"), par.get("cases"), par.get("measured_parity_pct"))
        boundary = c.get("boundary", [])
        if boundary:
            dec = read_decisions(os.path.join(sdir, sid, "SCOPE.md")) or {}
            open_items = sum(1 for b in boundary if decision_word(dec.get(b["id"])) not in b.get("allowed", []))
            size += '<br><span class="small">%d boundary items, %s</span>' % (len(boundary), "%d without a decision" % open_items if open_items else "all decided")
        applicable, cells = [], []
        for p in sphases:
            if found and p["id"] not in FOUNDATION_PHASES:
                cells.append('<span class="muted small">n/a</span>')
            elif poc and p is sphases[-1]:
                cells.append(pill("n/a (POC)", "idle"))
            else:
                applicable.append(p)
                cells.append(cell(rec.get("phases", {}).get(p["id"], {}), p.get("human_gate"), "%s@%s" % (p["id"], sid) in drifted))
        name = "<b>%s</b>%s%s" % (esc(sid), " " + pill("POC", "info") if poc else "", " " + pill("foundation", "idle") if found else "")
        if doc.get("title") and doc["title"] != sid:
            name += '<br><span class="small">%s</span>' % esc(doc["title"])
        if c:
            name += '<br><span class="small">%s</span>' % link(os.path.join(sdir, sid, "BOUNDARY.md"), "BOUNDARY.md")
        defn = '<span class="muted small">implicit</span>' if sid == "all" else cell(rec.get("definition", {}), True)
        rows.append([name, size, defn] + cells + [next_step(sid, rec.get("definition", {}), applicable, rec.get("phases", {}), esc(ctx["pkg"]))])
    out.append(cards([(len([i for i in ids if i != "all"]), "scopes"), (pocs, "proofs of concept"),
                      ("%d / %d" % (len(owned), len((inv or {}).get("programs", []))) if inv else len(owned), "programs in a scope")]))
    out.append('<div class="scroll">%s</div>' % table(["Scope", "Closure", "Definition"] + [p["id"] for p in sphases] + ["Next"], rows, "No scope defined yet."))
    if inv:
        progs = [p["program_id"] for p in inv.get("programs", [])]
        free = [p for p in progs if p not in owned]
        txs = sorted({t["transid"] for t in (inv.get("xref") or {}).get("transactions") or [] if t.get("transid")})
        jobs = sorted({j["job"] for j in inv.get("jobs", []) if j.get("kind", "job") == "job"})
        out.append("<h3>Coverage</h3>" + table(["", "In a scope", "In no scope"], [
            ["Programs", "%d of %d" % (len(progs) - len(free), len(progs)), esc(", ".join(free[:30]) + (" +%d more" % (len(free) - 30) if len(free) > 30 else "")) or "none"],
            ["Batch jobs", "%d of %d" % (len([j for j in jobs if j in jobs_in]), len(jobs)), esc(", ".join(j for j in jobs if j not in jobs_in)) or "none"],
        ] + ([["Transactions", "%d of %d" % (len([t for t in txs if t in tx_in]), len(txs)), esc(", ".join(t for t in txs if t not in tx_in)) or "none"]] if txs else [])))
    return "".join(out)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--config", default="modernize.config.json")
    ap.add_argument("--out")
    ap.add_argument("--kit", default=KIT, help=argparse.SUPPRESS)
    ap.add_argument("--drifted", default="", help="phases whose outputs changed since their gate or approval, as computed by the runner: "
                                                 "comma-separated <phase> or <phase>@<scope>")
    args = ap.parse_args(argv)
    if not os.path.isfile(args.config):
        print("progress page: config not found: %s" % args.config)
        return 2
    cfg, root = load_config(args.config)
    out = args.out or os.path.join(root, cfg.get("paths", {}).get("artifacts", "modernization"), "progress.html")
    write(out, build(cfg, root, out, args.kit, frozenset(x for x in args.drifted.split(",") if x)))
    print("progress page: %s" % os.path.relpath(out))
    return 0


if __name__ == "__main__":
    sys.exit(main())
