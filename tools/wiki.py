#!/usr/bin/env python3
"""Repository wiki: a navigable, multi-page HTML guide to the legacy system, for the people
doing the migration.

Built from what the kit already knows, never from memory:
  <artifacts>/inventory/inventory.json     facts with physical file:line (phase 1)
  <artifacts>/graph/waves.json             migration waves (phase 2, when it has run)
  <artifacts>/rules/                       business-rule catalog (phase 3, when it has run)
  knowledge-sources.json                   external sources the user named (phase 1 intake)
  <artifacts>/knowledge/claims.json        claims read from those sources, with a verdict against the code

Every statement links to the code (file:line). Every page ends with "Sources" (the code
locations and external sources the page drew on) and "Contradictions" (each place an external
source disagrees with the code, citing both; the code's behaviour is authoritative).

Usage:
  python3 tools/wiki.py --config modernize.config.json [--out <artifacts>/wiki]
        [--source-base-url https://github.example.com/owner/repo] [--source-ref <commit sha>] [--source-root <dir>]

Every code citation opens the original file on GitHub / GitHub Enterprise, pinned to a commit:
<base>/blob/<sha>/<path>#L<n> (or #L<a>-L<b>). The base URL and commit come from the git checkout
holding the legacy tree (tools/source_links.py), or from wiki.sourceBaseUrl / wiki.sourceRef /
wiki.sourceRoot in the config (the options above override those). There is no local fallback: if
neither yields a base URL and a commit, the build fails (exit 2) and says what to set. External
sources keep their own locators. Python 3 stdlib only; output is deterministic for the same
inputs. Exit 1 if a citation does not resolve to a real line.
"""
import argparse
import os
import shutil
import sys

from kit_html import cards, esc, load_config, load_json, merged_rules, page, pill, slug, table, write
from knowledge import CITE, TOPICS, Files, Index, cite, sources_path
from source_links import SourceLinkError, SourceLinks

SECTIONS = [
    ("Overview", "index.html"),
    ("Technology profile", "technology.html"),
    ("Programs", "programs.html"),
    ("Transactions and screens", "transactions.html"),
    ("Batch jobs", "jobs.html"),
    ("Schedule", "schedule.html"),
    ("Data stores", "data.html"),
    ("Copybooks", "copybooks.html"),
    ("Interfaces", "interfaces.html"),
    ("Migration waves", "waves.html"),
    ("Gaps and open points", "gaps.html"),
    ("External sources", "sources.html"),
    ("Contradictions", "contradictions.html"),
]
MARKER = ".generated-by-wiki"
SUPPORT_CLS = {"deep": "ok", "partial": "warn", "detected": "hold", "unsupported": "bad"}
VERDICT_CLS = {"agrees": "ok", "contradicts": "bad", "unverified": "warn"}
SKIP_DETAIL = {"file", "line", "name", "data_name", "resolved_from", "literal", "record_copybooks"}


def detail(f):
    parts = []
    for k, v in f.items():
        if k in SKIP_DETAIL or v in (None, "", [], {}, False):
            continue
        if isinstance(v, list):
            v = ", ".join(str(i) for i in v)
        elif isinstance(v, dict):
            v = ", ".join("%s=%s" % kv for kv in v.items())
        parts.append("%s: %s" % (k.replace("_", " "), v))
    return "; ".join(parts)


class Page:
    def __init__(self, wiki, rel, title, section, subjects=()):
        self.wiki, self.rel, self.title, self.section = wiki, rel, title, section
        self.depth = rel.count("/")
        self.up = "../" * self.depth
        self.subjects = list(subjects)
        self.cites = {}
        self.external = []
        self.body = []

    def add(self, html):
        self.body.append(html)

    def link(self, target, text):
        return '<a href="%s%s">%s</a>' % (self.up, target, esc(text))

    def c(self, ref):
        """Citation link for a fact dict or a 'file:line' string."""
        if isinstance(ref, dict):
            ref = cite(ref)
        if not ref:
            return ""
        m = CITE.match(ref)
        if not m:
            return esc(ref)
        f, line = m.group("file"), int(m.group("start"))
        end = int(m.group("end")) if m.group("end") else None
        self.cites.setdefault(f, set()).add(line)
        return '<a class="cite" href="%s">%s</a>' % (self.wiki.code_href(f, line, self, end), esc(ref))

    def cs(self, facts, limit=4):
        out = [self.c(f) for f in facts if f]
        out = [o for o in out if o]
        more = len(out) - limit
        return " ".join(out[:limit]) + (' <span class="muted small">+%d more</span>' % more if more > 0 else "")

    def subj(self, subject, text=None):
        href = self.wiki.subject_href(subject)
        name = text or subject.partition(":")[2] or subject
        return self.link(href, name) if href else esc(name)

    def render(self):
        w = self.wiki
        claims = [c for c in w.claims if c.get("subject") in self.subjects]
        agree = [c for c in claims if c.get("verdict") != "contradicts"]
        contra = [c for c in claims if c.get("verdict") == "contradicts"]
        body = list(self.body)
        if agree:
            body.append("<h2>What external sources say</h2>")
            body.append(table(["Claim", "Statement", "Source", "Verdict", "Code"], [
                [esc(c.get("id")), esc(c.get("statement")), w.source_ref(c, self), pill(c.get("verdict"), VERDICT_CLS.get(c.get("verdict"), "idle")),
                 self.cs(c.get("code") or []) or esc(c.get("note") or "")] for c in agree]))
        body.append('<h2 id="sources">Sources</h2>')
        files = sorted(self.cites)
        if files:
            body.append('<p class="small muted">Code locations this page cites (the legacy tree is the source of truth).</p><ul class="tight small">')
            for f in files:
                lines = sorted(self.cites[f])
                shown = ", ".join('<a class="cite" href="%s">%d</a>' % (w.code_href(f, n, self), n) for n in lines[:30])
                body.append("<li><code>%s</code> lines %s%s</li>" % (esc(f), shown, " +%d more" % (len(lines) - 30) if len(lines) > 30 else ""))
            body.append("</ul>")
        else:
            body.append('<p class="muted small">No code location on this page.</p>')
        used = sorted({c.get("source") for c in claims} | set(self.external))
        if used:
            body.append('<p class="small muted">External sources consulted for this page:</p><ul class="tight small">')
            for sid in used:
                s = w.sources.get(sid, {})
                body.append("<li>%s %s</li>" % (self.link("sources.html#%s" % slug(sid), sid), esc(s.get("title", ""))))
            body.append("</ul>")
        body.append('<h2 id="contradictions">Contradictions</h2>')
        if self.section == "contradictions.html":
            body.append('<p class="muted small">This page lists every contradiction recorded for the wiki (above).</p>')
        elif contra:
            body.append('<div class="box bad small">Where an external source disagrees with the code, the code is authoritative: '
                        'the migration reproduces what the code does. Each contradiction below cites both.</div>')
            body.append(w.contradiction_table(contra, self))
        else:
            body.append('<p class="muted small">None recorded for this page%s.</p>' % (
                "" if w.sources else " (no external source has been registered)"))
        side = ['<aside class="side"><h4>Wiki</h4>']
        for label, href in SECTIONS:
            side.append('<a href="%s%s"%s>%s</a>' % (self.up, href, ' class="on"' if href == self.section else "", esc(label)))
        side.append("<h4>On this page</h4><a href=\"#sources\">Sources</a><a href=\"#contradictions\">Contradictions</a></aside>")
        return page(self.title, "".join(body), w.project, side="".join(side), rel_root=self.up,
                    subtitle="repository wiki", nav=[("Wiki home", "index.html"), ("Progress", "../progress.html")])


class Wiki:
    def __init__(self, inv, legacy, root, out, waves=None, rules=None, sources=None, claims=None,
                 links=None, project="legacy system", findings=None):
        self.inv, self.ix = inv, Index(inv)
        self.files = Files(legacy, root)
        self.root, self.out = os.path.abspath(root), os.path.abspath(out)
        self.waves, self.rules = waves, rules
        self.sources_doc = sources
        self.sources = {s["id"]: s for s in (sources or {}).get("sources", []) if isinstance(s, dict) and s.get("id")}
        self.claims_doc = claims or {}
        self.claims = sorted([c for c in self.claims_doc.get("claims", []) if isinstance(c, dict)], key=lambda c: str(c.get("id")))
        self.links, self.project = links, project
        self.findings = findings
        self.pages = []
        self.wave_of = {}
        for w in (waves or {}).get("waves", []):
            for u in w.get("units", []):
                for p in u.get("programs", []):
                    self.wave_of[p] = w["wave"]
        self.unresolved = []

    # --- links --------------------------------------------------------------------------------
    def code_href(self, f, line, pg, end=None):
        n = self.files.length(f)
        if n is None or line > n or (end or line) > n:
            self.unresolved.append("%s:%d (on %s)" % (f, line, pg.rel))
            return "#"
        url = self.links.url(self.files.resolve(f), line, end)
        if not url:
            self.unresolved.append("%s:%d (on %s): outside the repository %s" % (f, line, pg.rel, self.links.root_dir))
            return "#"
        return esc(url)

    def subject_href(self, subject):
        kind, _, name = subject.partition(":")
        if kind == "program":
            return "programs/%s.html" % slug(name) if name in self.ix.programs else "gaps.html"
        if kind == "transaction":
            return "transactions.html#tx-%s" % slug(name)
        if kind == "mapset":
            return "transactions.html#ms-%s" % slug(name)
        if kind == "job":
            return "jobs/%s.html" % slug(name) if name in self.ix.jobs else "schedule.html#sj-%s" % slug(name)
        if kind == "dataset":
            return "data/%s.html" % slug(name) if name in self.ix.datasets or name in self.ix.vsam else "data.html"
        if kind == "table":
            return "data/table-%s.html" % slug(name) if name in self.ix.tables_defined or name in self.ix.tables_used else "data.html"
        if kind == "copybook":
            return "copybooks/%s.html" % slug(name) if name in self.ix.copybooks or name in self.ix.copybook_files else "copybooks.html"
        if kind == "queue":
            return "interfaces.html#q-%s" % slug(name)
        if kind == "technology":
            return "technology.html#t-%s" % slug(name.lower())
        return "index.html"

    def source_ref(self, c, pg):
        s = self.sources.get(c.get("source"), {})
        loc = s.get("location") or {}
        locator = str(c.get("locator") or "")
        if loc.get("type") == "path":
            m = CITE.match(locator)
            target = os.path.join(self.root, m.group("file") if m else locator)
            href = os.path.relpath(target, os.path.dirname(os.path.join(self.out, pg.rel))).replace(os.sep, "/")
            loc_html = '<a class="cite" href="%s">%s</a>' % (esc(href), esc(locator))
        elif loc.get("type") == "url" and locator.startswith(("http://", "https://")):
            loc_html = '<a class="cite" href="%s">%s</a>' % (esc(locator), esc(locator))
        else:
            loc_html = '<span class="cite">%s</span>' % esc(locator)
        return "%s %s<br>%s" % (pg.link("sources.html#%s" % slug(c.get("source")), c.get("source")), esc(s.get("title", "")), loc_html)

    def contradiction_table(self, contra, pg):
        rows = []
        for c in contra:
            quote = ('<blockquote class="small muted" style="margin:.3rem 0">%s</blockquote>' % esc(c["quote"])) if c.get("quote") else ""
            rows.append([
                "%s<br>%s" % (esc(c.get("id")), pg.subj(c.get("subject", ""), c.get("subject"))),
                "%s%s<div class=\"small\">%s</div>" % (esc(c.get("statement")), quote, self.source_ref(c, pg)),
                "%s<div class=\"small\">%s</div>" % (esc(c.get("code_behaviour")), pg.cs(c.get("code") or [], 6)),
                pill("code is authoritative", "ok"),
            ])
        return table(["Claim", "External source says", "The code does", "Resolution"], rows)

    def new(self, rel, title, section, subjects=()):
        p = Page(self, rel, title, section, subjects)
        self.pages.append(p)
        return p

    # --- pages --------------------------------------------------------------------------------
    def build(self):
        self.overview()
        self.technology()
        self.programs()
        self.transactions()
        self.jobs()
        self.schedule()
        self.data()
        self.copybooks()
        self.interfaces()
        self.wave_page()
        self.gaps()
        self.sources_page()
        self.contradictions_page()

    def overview(self):
        inv, s, x = self.inv, self.inv.get("summary", {}), self.inv.get("xref", {})
        p = self.new("index.html", "%s: repository wiki" % self.project, "index.html", ["system"])
        contra = sum(1 for c in self.claims if c.get("verdict") == "contradicts")
        p.add("<h1>%s</h1>" % esc(self.project))
        p.add('<p class="lede">A guide to the legacy system for the people migrating it, built from the phase 1 inventory of '
              '<code>%s</code>. Every statement links to the code (<span class="cite">file:line</span>). Where an external source '
              'was consulted it is cited too; where it disagrees with the code, the page says so under <b>Contradictions</b> and '
              'the code\'s behaviour is authoritative.</p>' % esc(inv.get("source_root")))
        p.add('<p class="small muted">Code links open <a href="%s">%s</a> at commit <code>%s</code>, so they keep pointing at the '
              'code this wiki was built from.</p>' % (esc(self.links.base), esc(self.links.base), esc(self.links.ref)))
        p.add(cards([
            (s.get("programs", 0), "programs (%d online, %d batch)" % (s.get("programs_online", 0), s.get("programs_batch", 0))),
            (sum((s.get("code_loc_by_language") or {}).values()), "lines of code"),
            (s.get("cics_transactions", 0), "CICS transactions"),
            (s.get("jcl_jobs", 0), "batch jobs (JCL)"),
            (s.get("scheduled_jobs", 0), "scheduled jobs"),
            (len(self.ix.datasets), "datasets"),
            (len(self.ix.tables_defined) or len(self.ix.tables_used), "Db2 tables"),
            (len(self.ix.copybooks), "copybooks referenced"),
            (len(self.sources), "external sources"),
            (contra, "contradictions with the code"),
        ]))
        langs = ", ".join("%s %s lines" % (k.upper() if len(k) < 5 else k.capitalize(), format(v, ",")) for k, v in sorted((s.get("code_loc_by_language") or {}).items()))
        p.add("<h2>How the system is organised</h2><ul class=\"tight\">")
        p.add("<li><b>Online:</b> %d CICS transactions start %d programs; screens come from %d BMS mapsets. See %s.</li>" % (
            s.get("cics_transactions", 0), len(self.ix.started_by_tx), s.get("bms_mapsets", 0), p.link("transactions.html", "Transactions and screens")))
        p.add("<li><b>Batch:</b> %d JCL jobs and %d PROCs with %d steps; %d jobs are in scheduler exports with %d dependencies. See %s and %s.</li>" % (
            s.get("jcl_jobs", 0), s.get("jcl_procs", 0), s.get("jcl_steps", 0), s.get("scheduled_jobs", 0), s.get("scheduler_dependencies", 0),
            p.link("jobs.html", "Batch jobs"), p.link("schedule.html", "Schedule")))
        p.add("<li><b>Code:</b> %s.</li>" % esc(langs or "none"))
        p.add("<li><b>Data:</b> %d VSAM clusters, %d GDG bases, %d Db2 tables defined, %d IMS databases. See %s.</li>" % (
            s.get("vsam_clusters", 0), s.get("gdg_bases", 0), s.get("db2_tables_defined", 0), s.get("ims_dbds", 0), p.link("data.html", "Data stores")))
        p.add("<li><b>Shared contracts:</b> %d copybooks are used by more than one program. See %s.</li>" % (
            s.get("shared_copybooks", 0), p.link("copybooks.html", "Copybooks")))
        gaps = len(inv.get("technology_profile", {}).get("gaps", []))
        p.add("<li><b>Technology:</b> %d products detected, %d below deep kit support. See %s.</li></ul>" % (
            s.get("technology_products", 0), gaps, p.link("technology.html", "Technology profile")))
        eps = x.get("entry_points", [])
        p.add("<h2>Entry points</h2><p class=\"small muted\">Programs started from outside the code: by a transaction, a job step or the scheduler. "
              "A program reached only from one of these is not dead code.</p>")
        rows = []
        for pid in sorted(eps):
            txs = self.ix.started_by_tx.get(pid, [])
            jobs = self.ix.run_by.get(pid, [])
            rows.append([p.subj("program:" + pid), ", ".join(p.subj("transaction:" + t["transid"]) for t in txs),
                         ", ".join(sorted({p.subj("job:" + j["job"]) for j in jobs})), p.cs(txs[:1] + jobs[:1], 2)])
        p.add(table(["Program", "Transactions", "Jobs", "Evidence"], rows))
        if self.findings:
            p.add('<p class="small">The agent\'s interpretation of these facts (classifications, complexity, open questions) is in '
                  '<a href="%s">FINDINGS.md</a>.</p>' % esc(os.path.relpath(self.findings, self.out).replace(os.sep, "/")))

    def technology(self):
        tp = self.inv.get("technology_profile", {})
        prods = {pr["id"]: pr for pr in tp.get("products", [])}
        subjects = ["technology:%s" % i for i in prods] + ["technology:%s" % pr["name"] for pr in prods.values()]
        p = self.new("technology.html", "Technology profile", "technology.html", subjects)
        p.add("<h1>Technology profile</h1><p class=\"lede\">Which product the system uses in each category, the evidence, and how well "
              "the kit supports it: deep (parsed into facts), partial, detected only, or unsupported.</p>")
        for cat in tp.get("categories", []):
            p.add("<h2>%s</h2>" % esc(cat["title"]))
            rows = []
            for pid in cat.get("products", []):
                pr = prods.get(pid)
                if not pr:
                    continue
                rows.append(['<span id="t-%s"></span><b>%s</b>' % (slug(pid), esc(pr["name"])),
                             pill(pr["support"], SUPPORT_CLS.get(pr["support"], "idle")), esc(pr.get("note", "")),
                             "%d member(s)" % pr.get("evidence_count", len(pr.get("files", []))), p.cs(pr.get("evidence", []), 3)])
            p.add(table(["Product", "Kit support", "What the kit reads", "Members", "Evidence"], rows))
        p.add("<h2>Gaps</h2>")
        p.add(table(["Product", "Support", "Why", "Members"], [
            [esc(g["name"]), pill(g["support"], SUPPORT_CLS.get(g["support"], "idle")), esc(g.get("reason")), esc(g.get("files"))]
            for g in tp.get("gaps", [])], "No product below deep support."))
        if tp.get("open_points"):
            p.add("<h2>Not determinable from the export</h2><ul class=\"tight\">%s</ul>" % "".join("<li>%s</li>" % esc(o) for o in tp["open_points"]))

    def program_rules(self, prog):
        if not self.rules:
            return []
        f = os.path.basename(prog["file"]).upper()
        out = []
        for r in self.rules:
            srcs = r.get("source") or []
            if any(os.path.basename(str(s.get("file", ""))).upper() == f for s in srcs) or ("-%s-" % prog["program_id"]) in str(r.get("id")):
                out.append(r)
        return out

    def programs(self):
        ix = self.ix
        p = self.new("programs.html", "Programs", "programs.html")
        p.add("<h1>Programs</h1><p class=\"lede\">Every program in the export with how it is started, its size and the complexity "
              "markers that make migration harder (GO TO, REDEFINES, OCCURS DEPENDING ON, ALTER, packed decimals).</p>")
        rows = []
        for pid in sorted(ix.programs):
            pr = ix.programs[pid]
            starts = [t["transid"] for t in ix.started_by_tx.get(pid, [])] + sorted({r["job"] for r in ix.run_by.get(pid, [])})
            rows.append([p.subj("program:" + pid), esc(pr["runtime"]), esc(pr["language"]), format(pr.get("loc", 0), ","),
                         esc(", ".join("%s %s" % (k, v) for k, v in sorted((pr.get("complexity_flags") or {}).items()))),
                         esc(", ".join(starts) or "-"), esc(self.wave_of.get(pid, "-")), p.c(pr)])
        p.add(table(["Program", "Runtime", "Language", "LOC", "Complexity markers", "Started by", "Wave", "Source"], rows))
        for pid in sorted(ix.programs):
            self.program_page(ix.programs[pid])

    def program_page(self, pr):
        ix, pid = self.ix, pr["program_id"]
        f = pr.get("facts", {})
        p = self.new("programs/%s.html" % slug(pid), "Program %s" % pid, "programs.html", ["program:" + pid])
        txs = ix.started_by_tx.get(pid, [])
        jobs = ix.run_by.get(pid, [])
        callers = ix.called_by.get(pid, [])
        p.add("<h1>%s</h1>" % esc(pid))
        p.add("<p>%s %s %s %s</p>" % (pill(pr["runtime"], "info"), pill(pr["language"], "idle"), pill("%s LOC" % format(pr.get("loc", 0), ","), "idle"),
                                      pill("wave %s" % self.wave_of[pid], "hold") if pid in self.wave_of else ""))
        how = []
        if txs:
            how.append("started online by transaction%s %s" % ("s" if len(txs) > 1 else "", ", ".join(p.subj("transaction:" + t["transid"]) for t in txs)))
        if jobs:
            how.append("run in batch by %s" % ", ".join(sorted({p.subj("job:" + j["job"]) for j in jobs})))
        if callers:
            how.append("called by %s" % ", ".join(sorted({p.subj("program:" + c["caller"]) for c in callers})))
        p.add("<p class=\"lede\"><b>%s</b> is a%s %s %s program of %s lines defined at %s. It is %s.</p>" % (
            esc(pid), "n" if pr["runtime"][:1] in "aeiou" else "", esc(pr["runtime"]), esc(pr["language"].upper() if pr["language"] in ("cobol", "pli") else pr["language"]),
            format(pr.get("loc", 0), ","), p.c(pr), "; ".join(how) if how else "not started by any transaction, job or other program in the export (see "
            + p.link("gaps.html", "Gaps") + ")"))
        p.add("<h2>How it is started</h2>")
        rows = [["transaction", p.subj("transaction:" + t["transid"]), p.c(t)] for t in txs]
        rows += [["job step", "%s step %s%s" % (p.subj("job:" + j["job"]), esc(j.get("step")), " via " + esc(j["via"]) if j.get("via") else ""), p.c(j)] for j in jobs]
        rows += [["%s" % (c.get("verb") or "CALL"), p.subj("program:" + c["caller"]), p.c(c)] for c in callers]
        p.add(table(["How", "From", "Evidence"], rows, "No inbound reference in the export."))
        p.add("<h2>What it calls</h2>")
        rows = []
        for c in ix.calls.get(pid, []):
            target = c["name"]
            cand = c.get("candidates")
            label = p.subj("program:" + target) if target in ix.programs else esc(target)
            if cand:
                label += ' <span class="small muted">(dynamic; candidates %s)</span>' % ", ".join(p.subj("program:" + x) for x in cand)
            rows.append([esc(c.get("verb") or "CALL"), label, p.c(c)])
        p.add(table(["How", "Target", "Evidence"], rows, "No outbound call."))
        groups = [
            ("Screens", "cics_maps", lambda x: p.subj("mapset:" + x["name"]) + (" map %s" % esc(x["map"]) if x.get("map") else "")),
            ("CICS files", "cics_files", None), ("Files (SELECT/ASSIGN)", "file_selects", None),
            ("Db2 tables", "sql_tables", lambda x: p.subj("table:" + x["name"])), ("IMS DL/I calls", "ims_dli", None),
            ("Queues", "cics_queues", lambda x: p.subj("queue:" + x["name"])), ("MQ queues", "mq_queues", lambda x: p.subj("queue:" + x["name"])),
            ("Copybooks", "copybooks", lambda x: p.subj("copybook:" + x["name"])),
        ]
        p.add("<h2>Screens and data</h2>")
        any_rows = False
        for title, key, fmt in groups:
            facts = f.get(key) or []
            if not facts:
                continue
            any_rows = True
            p.add("<h3>%s</h3>" % esc(title))
            p.add(table(["Name", "Detail", "Evidence"], [[fmt(x) if fmt else esc(x.get("name")), esc(detail(x)), p.c(x)] for x in facts]))
        if not any_rows:
            p.add('<p class="muted">No screen, file, table, queue or copybook reference.</p>')
        flags = pr.get("complexity_flags") or {}
        p.add("<h2>Complexity and build options</h2>")
        p.add("<p>%s</p>" % (", ".join("%s: %s" % (esc(k), esc(v)) for k, v in sorted(flags.items())) or "No complexity marker."))
        if pr.get("compile_options"):
            p.add(table(["Option", "Evidence"], [[esc(detail(o) or o.get("name")), p.c(o)] for o in pr["compile_options"]]))
        rules = self.program_rules(pr)
        if self.rules is not None:
            p.add("<h2>Business rules</h2>")
            p.add(table(["Rule", "Statement", "Status", "Source"], [
                [esc(r.get("id")), esc(r.get("statement") or r.get("title")),
                 pill(r.get("status"), "ok" if r.get("status") == "approved" else "warn") + (
                     '<div class="small muted">open question: %s</div>' % esc(r["open_question"]) if r.get("open_question") else ""),
                 p.cs(["%s:%s" % (s.get("file"), s.get("start_line")) for s in r.get("source") or []])]
                for r in rules], "No rule extracted for this program yet."))

    def transactions(self):
        ix = self.ix
        x = self.inv.get("xref", {})
        subjects = ["transaction:%s" % t for t in ix.transactions] + ["mapset:%s" % m for m in ix.mapsets]
        p = self.new("transactions.html", "Transactions and screens", "transactions.html", subjects)
        p.add("<h1>Transactions and screens</h1><p class=\"lede\">CICS transactions from the CSD, the program each one starts, its "
              "screens (BMS mapsets) and CICS files.</p><h2>Transactions</h2>")
        rows = []
        for tid in sorted(ix.transactions):
            t = ix.transactions[tid]
            rows.append(['<span id="tx-%s"></span><b>%s</b>' % (slug(tid), esc(tid)),
                         p.subj("program:" + t["program"]) + ("" if t.get("program_in_export", True) else " " + pill("not in export", "bad")),
                         ", ".join(p.subj("mapset:" + m) for m in t.get("mapsets", [])), esc(", ".join(t.get("cics_files", []))),
                         esc(t.get("group")), p.c(t)])
        p.add(table(["Transid", "Program", "Screens", "CICS files", "CSD group", "Definition"], rows, "No CICS transaction."))
        p.add("<h2>Screens (BMS mapsets)</h2>")
        users = x.get("mapsets", {}).get("users", {})
        rows = []
        for name in sorted(ix.mapsets):
            m = ix.mapsets[name]
            maps = m.get("maps", [])
            fields = sum(len(mp.get("fields", [])) for mp in maps)
            inputs = sum(1 for mp in maps for fl in mp.get("fields", []) if fl.get("role") in ("input", "in", "unprot") or (fl.get("name") and "UNPROT" in (fl.get("attrb") or [])))
            rows.append(['<span id="ms-%s"></span><b>%s</b>' % (slug(name), esc(name)), esc(", ".join(mp["name"] for mp in maps)),
                         "%d fields (%d input)" % (fields, inputs), ", ".join(p.subj("program:" + u) for u in users.get(name, [])), p.c(m)])
        p.add(table(["Mapset", "Maps", "Fields", "Used by", "Source"], rows, "No BMS mapset."))

    def jobs(self):
        ix = self.ix
        p = self.new("jobs.html", "Batch jobs", "jobs.html")
        p.add("<h1>Batch jobs</h1><p class=\"lede\">JCL jobs and catalogued PROCs, the application programs they run (including those "
              "started through DFSRRC00, IKJEFT01 or a PROC), their utilities and their place in the schedule.</p>")
        rows = []
        for name in sorted(ix.jobs):
            j = ix.jobs[name]
            utils = sorted({s.get("utility") for s in j.get("steps", []) if s.get("utility") and s.get("utility") != "application"})
            rows.append([p.subj("job:" + name), esc(j.get("kind")), len(j.get("steps", [])),
                         ", ".join(sorted({p.subj("program:" + r["program"]) for r in j.get("programs_run", [])})) or "-",
                         esc(", ".join(utils)), esc(", ".join(sorted({e["scheduler"] for e in ix.sched.get(name, [])})) or "-"), p.c(j)])
        p.add(table(["Job", "Kind", "Steps", "Programs", "Utilities", "Scheduler", "Source"], rows, "No JCL job."))
        for name in sorted(ix.jobs):
            self.job_page(ix.jobs[name])

    def job_page(self, j):
        ix, name = self.ix, j["job"]
        p = self.new("jobs/%s.html" % slug(name), "Job %s" % name, "jobs.html", ["job:" + name])
        p.add("<h1>%s</h1><p>%s %s</p>" % (esc(name), pill(j.get("kind"), "info"), p.c(j)))
        progs = sorted({r["program"] for r in j.get("programs_run", [])})
        p.add("<p class=\"lede\">%s has %d step%s and runs %s.</p>" % (esc(name), len(j.get("steps", [])), "" if len(j.get("steps", [])) == 1 else "s",
              ", ".join(p.subj("program:" + x) for x in progs) or "no application program (utilities only)"))
        p.add("<h2>Steps</h2>")
        p.add(table(["Step", "Program / PROC", "Kind", "Runs", "PARM", "Source"], [
            [esc(s.get("step")), esc(s.get("program") or s.get("proc")), esc(s.get("utility") or ""),
             ", ".join(p.subj("program:" + i["program"]) + (" (%s)" % esc(i["via"]) if i.get("via") else "") for i in s.get("invokes", [])),
             esc(s.get("parm") or ""), p.c(s)] for s in j.get("steps", [])]))
        p.add("<h2>Datasets</h2>")
        p.add(table(["DD", "Dataset", "Step", "DISP", "Source"], [
            [esc(d.get("dd")), p.subj("dataset:" + d["name"]) if d.get("name") in ix.datasets else esc(d.get("dsn") or d.get("name")),
             esc(d.get("step")), esc("/".join(str(v) for v in (d.get("disp") or {}).values() if v)), p.c(d)] for d in j.get("datasets", [])],
            "No dataset DD."))
        p.add("<h2>Schedule</h2>")
        rows = []
        for e in ix.sched.get(name, []):
            rows.append([esc(e["scheduler"]), esc(detail(e.get("schedule") or {}) if isinstance(e.get("schedule"), dict) else e.get("schedule")), p.c(e)])
        p.add(table(["Scheduler", "When", "Definition"], rows, "Not in any scheduler export."))
        starts = sorted({e["start_job"] for e in (self.waves or {}).get("scheduler", {}).get("next_cycle_edges", []) if e.get("start_job") == name})
        if starts:
            p.add('<div class="box info small">%s is the start-of-day job of a scheduler loop: links back into it start the next '
                  'cycle and are not used for wave order (%s).</div>' % (esc(name), p.link("schedule.html#cycles", "daily cycles")))
        deps = [d for d in ix.sched_deps if d["to"] == name or d["from"] == name]
        if deps:
            p.add(table(["Runs after", "Runs before", "Via", "Wave order", "Evidence"], [
                [p.subj("job:" + d["from"]) if d["to"] == name else "", p.subj("job:" + d["to"]) if d["from"] == name else "",
                 esc(d.get("via")), self.order_use(d), p.c(d)] for d in deps]))

    def schedule(self):
        ix = self.ix
        xs = self.inv.get("xref", {}).get("scheduler", {})
        p = self.new("schedule.html", "Schedule", "schedule.html", ["job:%s" % n for n in ix.sched if n not in ix.jobs])
        p.add("<h1>Schedule</h1><p class=\"lede\">Jobs as the scheduler exports define them, and the order between them.</p>")
        sw = (self.waves or {}).get("scheduler", {})
        if self.waves:
            self.cycle_sections(p, sw)
        p.add("<h2>Jobs</h2>")
        rows = []
        for name in sorted(ix.sched):
            for e in ix.sched[name]:
                rows.append(['<span id="sj-%s"></span>%s' % (slug(name), p.subj("job:" + name)), esc(e["scheduler"]),
                             esc(detail(e.get("schedule") or {}) if isinstance(e.get("schedule"), dict) else e.get("schedule")),
                             pill("JCL", "ok") if name in ix.jobs else pill("no JCL", "bad"), p.c(e)])
        p.add(table(["Job", "Scheduler", "When", "JCL", "Definition"], rows, "No scheduler export in the legacy tree."))
        p.add("<h2>Dependencies</h2>")
        if self.waves:
            p.add("<p class=\"small muted\">Phase 2 orders the waves by these links: a job's programs migrate after the programs of "
                  "the jobs it runs after. A daily schedule that loops is cut at its start-of-day job; the links back into it are "
                  "the next run of the schedule (next-cycle links) and are not used for order.</p>")
        p.add(table(["Before", "After", "Via", "Wave order", "Evidence"], [
            [p.subj("job:" + d["from"]), p.subj("job:" + d["to"]), esc(d.get("via")), self.order_use(d), p.c(d)] for d in ix.sched_deps],
            "No dependency."))
        p.add("<h2>Mismatches between the scheduler and the JCL</h2><ul class=\"tight\">")
        p.add("<li>Scheduled without JCL: %s</li>" % (", ".join(p.subj("job:" + n) for n in xs.get("scheduled_without_jcl", [])) or "none"))
        p.add("<li>JCL jobs not in any scheduler export: %s</li></ul>" % (", ".join(p.subj("job:" + n) for n in xs.get("jcl_jobs_not_scheduled", [])) or "none"))
        gaps = (self.waves or {}).get("scheduler", {}).get("gaps", [])
        if gaps:
            p.add("<h3>Scheduler input not fully read</h3>")
            p.add(table(["File", "Reason"], [[p.c("%s:1" % g["file"]), esc(g.get("reason"))] for g in gaps]))

    def dep_key(self, d):
        return (d.get("from"), d.get("to"), d.get("file"), d.get("line"))

    def order_use(self, d):
        """How phase 2 used a scheduler dependency: for order, ignored as a next-cycle link, or in an unbroken loop."""
        if not self.waves:
            return '<span class="muted small">phase 2 not run</span>'
        sw = self.waves.get("scheduler", {})
        if self.dep_key(d) in {self.dep_key(e) for e in sw.get("next_cycle_edges", [])}:
            start = next(e["start_job"] for e in sw["next_cycle_edges"] if self.dep_key(e) == self.dep_key(d))
            return pill("next-cycle link, not used", "hold") + '<div class="small muted">back into start-of-day job %s</div>' % esc(start)
        for u in sw.get("unbroken_cycles", []):
            if d.get("from") in u.get("jobs", []) and d.get("to") in u.get("jobs", []):
                return pill("unbroken loop, not used", "bad")
        return pill("orders waves", "ok")

    def cycle_sections(self, p, sw):
        cycles = {}
        for e in sw.get("next_cycle_edges", []):
            cycles.setdefault((e.get("start_job"), tuple(e.get("cycle", []))), []).append(e)
        p.add("<h2 id=\"cycles\">Daily cycles and next-cycle links</h2>")
        if not cycles:
            p.add('<p class="muted">No loop in the schedule.</p>')
        for (start, members), edges in sorted(cycles.items()):
            p.add("<h3>Cycle started by %s</h3>" % p.subj("job:" + start))
            p.add("<p class=\"small\">%d jobs in the loop: %s. These links run the next cycle and are ignored for wave order:</p>" % (
                len(members), ", ".join(p.subj("job:" + j) for j in members)))
            p.add(table(["From", "Back to", "Via", "Evidence"], [
                [p.subj("job:" + e["from"]), p.subj("job:" + e["to"]), esc(e.get("via")), p.c(e)] for e in edges]))
        if sw.get("unbroken_cycles"):
            p.add("<h3>Loops with no clear start-of-day job</h3><div class=\"box warn small\">Every link in these loops is an order "
                  "conflict until a person names the start-of-day job (record it in WAVES.md).</div>")
            p.add(table(["Jobs", "Candidates", "Why"], [
                [", ".join(p.subj("job:" + j) for j in u.get("jobs", [])), esc(", ".join(u.get("candidates", [])) or "none"), esc(u.get("reason"))]
                for u in sw["unbroken_cycles"]]))
        p.add("<h2>Order conflicts</h2>")
        p.add(table(["Program", "Would run after", "Jobs", "Why not used", "Evidence"], [
            [p.subj("program:" + c.get("program", "")), p.subj("program:" + c.get("after", "")), esc(c.get("jobs")), esc(c.get("reason")), p.c(c)]
            for c in sw.get("order_conflicts", [])], "None: every scheduler link that orders programs agrees with the call graph."))

    def data(self):
        ix, inv = self.ix, self.inv
        tables = sorted(set(ix.tables_defined) | set(ix.tables_used))
        p = self.new("data.html", "Data stores", "data.html")
        p.add("<h1>Data stores</h1><p class=\"lede\">Datasets (VSAM, GDG, sequential), Db2 tables and IMS databases, and the jobs and "
              "programs that touch each one. These become the PostgreSQL schema in phase 4.</p>")
        p.add("<h2>Datasets</h2>")
        rows = []
        for name in sorted(set(ix.datasets) | set(ix.vsam)):
            d = ix.datasets.get(name, {})
            defs = d.get("definitions") or [{"type": "VSAM " + str(c.get("organization") or ""), "file": c["file"], "line": c["line"]} for c in ix.vsam.get(name, [])]
            rows.append([p.subj("dataset:" + name), esc(", ".join(sorted({str(x.get("type")) for x in defs})) or "-"),
                         len(d.get("job_names", [])), len(d.get("program_names", [])),
                         esc(", ".join(c["name"] for c in d.get("cics_files", []))), p.cs(defs[:1] or d.get("jobs", [])[:1], 1)])
            self.dataset_page(name)
        p.add(table(["Dataset", "Defined as", "Jobs", "Programs", "CICS file", "Evidence"], rows, "No dataset."))
        p.add("<h2>Db2 tables</h2>")
        rows = []
        for t in tables:
            d = ix.tables_defined.get(t, [{}])[0]
            u = ix.tables_used.get(t, {})
            rows.append([p.subj("table:" + t), len(d.get("columns", [])), esc(", ".join(d.get("primary_key", []))),
                         ", ".join(p.subj("program:" + x) for x in u.get("programs", [])), esc(", ".join(u.get("ops", []))),
                         p.c(d) if d else pill("no DDL", "warn")])
            self.table_page(t)
        p.add(table(["Table", "Columns", "Primary key", "Programs", "Operations", "Definition"], rows, "No Db2 table."))
        p.add("<h2>IMS databases</h2>")
        p.add(table(["DBD", "Access", "Segments", "Source"], [
            [esc(d["name"]), esc("%s/%s" % (d.get("access"), d.get("method"))),
             esc(", ".join("%s%s" % (s["name"], " (parent %s)" % s["parent"] if s.get("parent") else "") for s in d.get("segments", []))), p.c(d)]
            for d in inv.get("ims", {}).get("dbds", [])], "No IMS database."))

    def dataset_page(self, name):
        ix = self.ix
        d = ix.datasets.get(name, {})
        p = self.new("data/%s.html" % slug(name), "Dataset %s" % name, "data.html", ["dataset:" + name])
        p.add("<h1 style=\"word-break:break-all\">%s</h1>" % esc(name))
        p.add("<h2>Definition</h2>")
        defs = d.get("definitions", [])
        rows = [[esc(x.get("type")), esc(detail({k: v for k, v in x.items() if k != "type"})), p.c(x)] for x in defs]
        rows += [["VSAM %s" % esc(c.get("organization") or ""), esc(detail({k: c.get(k) for k in ("keys", "recordsize", "data", "index")})), p.c(c)]
                 for c in ix.vsam.get(name, []) if not defs]
        p.add(table(["Type", "Attributes", "Source"], rows, "No catalog or IDCAMS definition in the export."))
        p.add("<h2>Jobs</h2>")
        p.add(table(["Job", "Step", "DD", "DISP", "Source"], [
            [p.subj("job:" + j["job"]), esc(j.get("step")), esc(j.get("dd")), esc(j.get("disp")), p.c(j)] for j in d.get("jobs", [])], "No job DD."))
        p.add("<h2>Programs</h2>")
        p.add(table(["Program", "File (SELECT)", "DD", "Record layout", "Via", "Source"], [
            [p.subj("program:" + x["program"]), esc(x.get("select")), esc(x.get("dd")),
             ", ".join(p.subj("copybook:" + c) for c in x.get("record_copybooks", [])), esc(x.get("via")), p.c(x)] for x in d.get("programs", [])],
            "No program reads or writes it through a job DD."))
        if d.get("cics_files"):
            p.add("<h2>CICS files</h2>")
            p.add(table(["File", "Operations", "Source"], [[esc(c["name"]), esc(", ".join(c.get("operations") or [])), p.c(c)] for c in d["cics_files"]]))
        if d.get("idcams"):
            p.add("<h2>IDCAMS</h2>")
            p.add(table(["Verb", "Role", "Source"], [[esc(c.get("verb")), esc(c.get("role")), p.c(c)] for c in d["idcams"]]))

    def table_page(self, name):
        ix = self.ix
        p = self.new("data/table-%s.html" % slug(name), "Db2 table %s" % name, "data.html", ["table:" + name])
        p.add("<h1>%s</h1>" % esc(name))
        for d in ix.tables_defined.get(name, []):
            p.add("<h2>Definition (%s)</h2><p>%s %s</p>" % (esc(d.get("source")), esc(d.get("qualified") or name), p.c(d)))
            p.add(table(["Column", "Type", "Nullable", "Line"], [
                [esc(c.get("name")), esc(c.get("type")), "yes" if c.get("nullable") else "no", p.c({"file": d["file"], "line": c["line"]}) if c.get("line") else ""]
                for c in d.get("columns", [])]))
        if not ix.tables_defined.get(name):
            p.add('<div class="box warn">No DDL or DCLGEN for this table in the export.</div>')
        u = ix.tables_used.get(name, {})
        p.add("<h2>Used by</h2>")
        p.add(table(["Program / job", "Operation", "Source"], [
            [p.subj("program:" + x["program"]) if x.get("program") else p.subj("job:" + x.get("job", "")), esc(x.get("op")), p.c(x)]
            for x in u.get("users", [])], "No program uses it."))

    def copybooks(self):
        ix = self.ix
        p = self.new("copybooks.html", "Copybooks", "copybooks.html")
        p.add("<h1>Copybooks</h1><p class=\"lede\">Copybooks shared by several programs, or used as a file's record layout, are "
              "contracts between programs: they change together and become shared Java records and tables.</p>")
        names = sorted(set(ix.copybooks) | set(ix.copybook_files))
        rows = []
        for n in names:
            c = ix.copybooks.get(n, {})
            f = ix.copybook_files.get(n)
            rows.append([p.subj("copybook:" + n), c.get("program_count", 0), pill("shared", "info") if c.get("shared") else "",
                         esc(", ".join(c.get("contexts", []))), len(c.get("datasets", [])),
                         p.c("%s:1" % f) if f else pill("system" if not c.get("in_export", True) else "not in export", "idle")])
            self.copybook_page(n)
        p.add(table(["Copybook", "Programs", "", "Where copied", "Datasets", "Source"], rows, "No copybook."))

    def copybook_page(self, n):
        ix = self.ix
        c = ix.copybooks.get(n, {})
        f = ix.copybook_files.get(n)
        p = self.new("copybooks/%s.html" % slug(n), "Copybook %s" % n, "copybooks.html", ["copybook:" + n])
        p.add("<h1>%s</h1><p>%s %s</p>" % (esc(n), pill("shared by %d programs" % c.get("program_count", 0), "info") if c.get("shared") else "",
                                         ("source " + p.c("%s:1" % f)) if f else pill("source not in the export", "warn")))
        users = []
        for pid in c.get("programs", []):
            for cb in ix.programs.get(pid, {}).get("facts", {}).get("copybooks", []):
                if cb["name"] == n:
                    users.append([p.subj("program:" + pid), esc(cb.get("context")), p.c(cb)])
        p.add("<h2>Copied by</h2>")
        p.add(table(["Program", "Section", "COPY statement"], users, "No program copies it."))
        if c.get("files") or c.get("datasets"):
            p.add("<h2>Record layout of</h2>")
            p.add(table(["Program", "File", "DD", "Organisation", "Source"], [
                [p.subj("program:" + x["program"]), esc(x.get("select")), esc(x.get("dd")), esc(x.get("organization")), p.c(x)] for x in c.get("files", [])]))
            p.add("<p>Datasets: %s</p>" % ", ".join(p.subj("dataset:" + d) for d in c.get("datasets", [])))

    def interfaces(self):
        ix, inv = self.ix, self.inv
        x = inv.get("xref", {})
        q = x.get("queues", {})
        p = self.new("interfaces.html", "Interfaces", "interfaces.html", ["queue:%s" % n for n in ix.queues])
        p.add("<h1>Interfaces</h1><p class=\"lede\">How the system talks to the outside: message queues, CICS transient data and "
              "temporary storage, file transfers, and calls into vendor runtimes.</p>")
        p.add("<h2>Queues</h2>")
        rows = []
        for n in sorted(ix.queues):
            e = ix.queues[n]
            rows.append(['<span id="q-%s"></span><b>%s</b>' % (slug(n), esc(n)), esc(e.get("type")),
                         ", ".join(sorted({p.subj("program:" + u["program"]) for u in e.get("users", []) if u.get("program")})) or "-",
                         pill("defined", "ok") if e.get("defined") or e.get("defined_in_mqsc") or e.get("definition") else pill("no definition", "warn"),
                         p.cs(e.get("users", []) + ([e["definition"]] if e.get("definition") else []), 3)])
        p.add(table(["Queue", "Type", "Programs", "Definition", "Evidence"], rows, "No queue."))
        if q.get("mq_runtime"):
            p.add("<h3>Queue names set at run time</h3>")
            p.add(table(["Program", "Field", "Set from", "Source"], [
                [p.subj("program:" + r["program"]), esc(r.get("data_name")), esc(", ".join(r.get("set_from") or [])), p.c(r)] for r in q["mq_runtime"]]))
        steps = [dict(s, job=j["job"]) for j in inv.get("jobs", []) for s in j.get("steps", []) if s.get("utility") == "transfer"]
        p.add("<h2>File transfers</h2>")
        p.add(table(["Job", "Step", "Program", "Source"], [[p.subj("job:" + s["job"]), esc(s.get("step")), esc(s.get("program")), p.c(s)] for s in steps],
                    "No file-transfer step."))
        p.add("<h2>Vendor and system runtimes called</h2>")
        sysref = (inv.get("summary", {}).get("system_references") or {})
        p.add(table(["Reference", "Uses"], [[esc(k), esc(v)] for k, v in sorted(sysref.items())], "None."))

    def wave_page(self):
        p = self.new("waves.html", "Migration waves", "waves.html")
        p.add("<h1>Migration waves</h1>")
        w = self.waves
        if not w:
            p.add('<div class="box info">Phase 2 has not produced <code>graph/waves.json</code> yet.</div>')
            return
        p.add("<p>%s</p><p class=\"lede\">%s</p>" % (pill(w.get("status", ""), "warn" if "PROPOSED" in str(w.get("status")) else "ok"), esc(w.get("ordering"))))
        sw = w.get("scheduler", {})
        if sw:
            p.add("<h2>Scheduler order</h2>")
            p.add(cards([(sw.get("dependencies", 0), "scheduler dependencies"), (sw.get("program_order_edges", 0), "program order links used"),
                         (len(sw.get("next_cycle_edges", [])), "next-cycle links ignored"), (len(sw.get("unbroken_cycles", [])), "loops without a start"),
                         (len(sw.get("order_conflicts", [])), "order conflicts"), (len(sw.get("gaps", [])), "scheduler gaps")]))
            starts = sorted({e["start_job"] for e in sw.get("next_cycle_edges", [])})
            p.add("<p class=\"small\">%s Details: %s.</p>" % (
                ("Loops cut at start-of-day job%s %s. " % ("s" if len(starts) > 1 else "", ", ".join(p.subj("job:" + s) for s in starts))) if starts else "",
                p.link("schedule.html#cycles", "schedule, daily cycles and order conflicts")))
        p.add("<h2>Shared contracts (settled in phase 4 first)</h2>")
        p.add(table(["Copybook", "Programs"], [[p.subj("copybook:" + c["copybook"]), c["used_by_programs"]] for c in w.get("shared_contracts", [])]))
        for wave in w.get("waves", []):
            units = wave.get("units", [])
            p.add("<h2>Wave %s <span class=\"muted small\">%d unit(s), %s LOC</span></h2>" % (esc(wave["wave"]), len(units), format(sum(u.get("loc", 0) for u in units), ",")))
            p.add(table(["Programs", "Runtime", "LOC", "Calls earlier waves", "Scheduled after (programs)", "Technology below deep support"], [
                [", ".join(p.subj("program:" + x) for x in u.get("programs", [])) + (" " + pill("cycle", "warn") if u.get("cycle") else ""),
                 esc(", ".join(u.get("runtime", []))), format(u.get("loc", 0), ","),
                 ", ".join(p.subj("program:" + x) for x in u.get("calls_into_earlier_waves", [])),
                 ", ".join(p.subj("program:" + str(s)) for s in u.get("scheduled_after", [])),
                 " ".join(pill("%s (%s)" % (t["name"], t["support"]), SUPPORT_CLS.get(t["support"], "idle")) for t in u.get("technologies", []) if t.get("support") != "deep")]
                for u in units]))

    def gaps(self):
        inv, x = self.inv, self.inv.get("xref", {})
        missing = x.get("programs_missing", [])
        p = self.new("gaps.html", "Gaps and open points", "gaps.html",
                     ["program:%s" % m["name"] for m in missing] + ["program:%s" % n for n in x.get("programs_unreferenced", [])])
        p.add("<h1>Gaps and open points</h1><p class=\"lede\">What the export does not answer. Each item needs a person: the owning team, "
              "operations, or a scoping decision. FINDINGS.md records who.</p>")
        p.add("<h2>Programs referenced but not in the export</h2>")
        p.add(table(["Program", "Referenced from", "Evidence"], [
            [esc(m["name"]), esc(", ".join("%s %s" % (r.get("via"), r.get("from")) for r in m.get("references", []))), p.cs(m.get("references", []))]
            for m in missing], "None."))
        p.add("<h2>Programs with no inbound reference</h2>")
        p.add("<p>%s</p>" % (", ".join(p.subj("program:" + n) for n in x.get("programs_unreferenced", [])) or "None."))
        p.add("<h2>Programs not reachable from an entry point</h2>")
        p.add("<p>%s</p>" % (", ".join(p.subj("program:" + n) for n in x.get("programs_not_reachable_from_entry_points", [])) or "None."))
        p.add("<h2>Dynamic call and XCTL targets not resolved</h2>")
        p.add(table(["Program", "Data name", "Evidence"], [
            [p.subj("program:" + d["program"]), esc(d.get("data_name")), p.c(d)] for d in x.get("unresolved_dynamic_targets", [])], "None."))
        p.add("<h2>Members the tool could not fully read</h2>")
        p.add(table(["File", "Kind", "Reason"], [[p.c("%s:1" % g["file"]), esc(g.get("kind")), esc(g.get("reason"))] for g in inv.get("parse_gaps", [])], "None."))
        p.add("<h2>Referenced members missing</h2>")
        p.add(table(["Member", "Detail"], [[esc(m.get("name") if isinstance(m, dict) else m), esc(detail(m) if isinstance(m, dict) else "")]
                                           for m in inv.get("referenced_members_missing", [])], "None."))
        tp = inv.get("technology_profile", {})
        p.add("<h2>Technology gaps</h2>")
        p.add(table(["Product", "Support", "Why"], [[p.link("technology.html#t-%s" % slug(g["product"]), g["name"]),
                                                     pill(g["support"], SUPPORT_CLS.get(g["support"], "idle")), esc(g.get("reason"))] for g in tp.get("gaps", [])], "None."))
        if tp.get("open_points"):
            p.add("<h2>Not determinable from the export</h2><ul class=\"tight\">%s</ul>" % "".join("<li>%s</li>" % esc(o) for o in tp["open_points"]))

    def sources_page(self):
        p = self.new("sources.html", "External sources", "sources.html")
        p.add("<h1>External sources</h1><p class=\"lede\">The legacy code is the primary source and is authoritative. The sources below "
              "were named by the user at the phase 1 knowledge intake (<code>knowledge-sources.json</code>) to explain it. Claims read "
              "from them are checked against the code.</p>")
        if self.sources_doc is None:
            p.add('<div class="box warn">The knowledge-source intake has not been answered: <code>knowledge-sources.json</code> is missing. '
                  'Phase 1 asks the user which external sources to consult and what each should inform.</div>')
            return
        if not self.sources:
            p.add('<div class="box info">The user named no external source: %s</div>' % esc(self.sources_doc.get("none_reason") or "no reason recorded"))
        reviewed = {r.get("source"): r for r in self.claims_doc.get("sources_reviewed", []) if isinstance(r, dict)}
        for sid in sorted(self.sources):
            s = self.sources[sid]
            loc = s.get("location") or {}
            if loc.get("type") == "path":
                where = '<a href="%s">%s</a>' % (esc(os.path.relpath(os.path.join(self.root, loc["path"]), self.out).replace(os.sep, "/")), esc(loc["path"]))
            elif loc.get("type") == "url":
                where = '<a href="%s">%s</a>' % (esc(loc.get("url")), esc(loc.get("url")))
            else:
                where = "MCP server <code>%s</code>: %s" % (esc(loc.get("server")), esc(loc.get("ref")))
            claims = [c for c in self.claims if c.get("source") == sid]
            p.add('<h2 id="%s">%s %s</h2>' % (slug(sid), esc(sid), esc(s.get("title"))))
            p.add("<p>%s %s</p>" % (pill(s.get("kind"), "idle"), where))
            p.add("<ul class=\"tight small\"><li><b>Informs:</b> %s</li><li><b>Purpose:</b> %s</li>%s%s</ul>" % (
                esc(", ".join("%s (%s)" % (t, TOPICS.get(t, "")) for t in s.get("informs", []))), esc(s.get("purpose")),
                "<li><b>Credentials:</b> from environment variable <code>%s</code></li>" % esc(s["credentials_env"]) if s.get("credentials_env") else "",
                "<li><b>Reviewed:</b> %s</li>" % esc(reviewed[sid].get("note")) if sid in reviewed else "<li><b>Reviewed:</b> %s</li>" % pill("not yet", "warn")))
            p.add(table(["Claim", "About", "Statement", "Where in the source", "Verdict"], [
                [esc(c.get("id")), p.subj(c.get("subject", ""), c.get("subject")), esc(c.get("statement")), self.source_ref(c, p).split("<br>")[-1],
                 pill(c.get("verdict"), VERDICT_CLS.get(c.get("verdict"), "idle"))] for c in claims], "No claim recorded from this source."))

    def contradictions_page(self):
        contra = [c for c in self.claims if c.get("verdict") == "contradicts"]
        unver = [c for c in self.claims if c.get("verdict") == "unverified"]
        p = self.new("contradictions.html", "Contradictions", "contradictions.html")
        p.add("<h1>Contradictions</h1><p class=\"lede\">Every place an external source disagrees with the code. The code's behaviour is "
              "authoritative: the migration reproduces it, and a source that is wrong is corrected or retired, never followed. If the code "
              "looks like the defect, record it as an open question for a human; do not change behaviour.</p>")
        p.add(cards([(len(contra), "contradictions"), (sum(1 for c in self.claims if c.get("verdict") == "agrees"), "claims confirmed by the code"),
                     (len(unver), "claims not checkable from the code")]))
        if contra:
            p.add(self.contradiction_table(contra, p))
        else:
            p.add('<p class="muted">No contradiction recorded.</p>')
        p.add("<h2>Claims the code cannot confirm</h2>")
        p.add(table(["Claim", "About", "Statement", "Source", "Why not checkable"], [
            [esc(c.get("id")), p.subj(c.get("subject", ""), c.get("subject")), esc(c.get("statement")), self.source_ref(c, p), esc(c.get("note"))]
            for c in unver], "None."))

    # --- output -------------------------------------------------------------------------------
    def write(self):
        placed = {s for pg in self.pages for s in pg.subjects}
        stray = sorted({c.get("subject") for c in self.claims if c.get("subject") not in placed})
        self.pages[0].subjects += stray
        marker = os.path.join(self.out, MARKER)
        if os.path.isdir(self.out) and os.listdir(self.out):
            if not os.path.isfile(marker):
                raise SystemExit("wiki: %s exists and was not written by wiki.py (no %s); choose another --out" % (self.out, MARKER))
            shutil.rmtree(self.out)
        write(marker, "Generated by tools/wiki.py. This folder is replaced on every run.\n")
        for pg in self.pages:
            write(os.path.join(self.out, pg.rel), pg.render())


def resolve_inputs(args):
    cfg, root = load_config(args.config) if args.config else ({}, os.getcwd())
    paths = cfg.get("paths", {})
    art = os.path.join(root, paths.get("artifacts", "modernization"))
    wcfg = cfg.get("wiki") or {}
    j = os.path.join
    return {
        "project": cfg.get("project") or "legacy system",
        "root": root,
        "inventory": args.inventory or j(art, "inventory", "inventory.json"),
        "legacy": args.legacy or j(root, paths.get("legacy", "legacy")),
        "out": args.out or j(art, "wiki"),
        "waves": args.waves or j(art, "graph", "waves.json"),
        "rules": args.rules or j(art, "rules"),
        "sources": args.sources or sources_path(cfg, root),
        "claims": args.claims or j(art, "knowledge", "claims.json"),
        "findings": j(art, "inventory", "FINDINGS.md"),
        "base_url": args.source_base_url or wcfg.get("sourceBaseUrl"),
        "ref": args.source_ref or wcfg.get("sourceRef"),
        "source_root": args.source_root if args.source_root is not None else wcfg.get("sourceRoot"),
    }


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--config", help="modernize.config.json; other paths default from it")
    for a in ("inventory", "legacy", "out", "waves", "rules", "sources", "claims", "source-base-url", "source-ref", "source-root"):
        ap.add_argument("--" + a)
    args = ap.parse_args(argv)
    r = resolve_inputs(args)
    inv = load_json(r["inventory"])
    if inv is None:
        print("wiki: no inventory yet (%s); run phase 1 first" % r["inventory"])
        return 0
    try:
        links = SourceLinks(r["legacy"], r["base_url"], r["ref"], r["source_root"])
    except SourceLinkError as e:
        print("FAIL: wiki not built: %s" % e)
        return 2
    w = Wiki(inv, r["legacy"], r["root"], r["out"], waves=load_json(r["waves"]), rules=merged_rules(r["rules"]),
             sources=load_json(r["sources"]), claims=load_json(r["claims"]), links=links,
             project=r["project"], findings=r["findings"] if os.path.isfile(r["findings"]) else None)
    w.build()
    w.write()
    n_cites = sum(len(v) for pg in w.pages for v in pg.cites.values())
    contra = sum(1 for c in w.claims if c.get("verdict") == "contradicts")
    rel = os.path.relpath(os.path.join(w.out, "index.html"))
    if w.unresolved:
        print("FAIL: wiki %s: %d citation(s) do not resolve to a line in the legacy tree:" % (rel, len(set(w.unresolved))))
        for u in sorted(set(w.unresolved))[:20]:
            print("  - " + u)
        return 1
    print("wiki: %s (%d pages, %d code citations, %d external source(s), %d contradiction(s))" % (
        rel, len(w.pages), n_cites, len(w.sources), contra))
    return 0


if __name__ == "__main__":
    sys.exit(main())
