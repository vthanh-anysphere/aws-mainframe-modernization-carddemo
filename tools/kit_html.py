"""Shared HTML helpers for the progress page and the repository wiki.

Pages are static and self-contained (inline CSS, no scripts, no external assets) so they open
from disk in any browser; browsers block file:// fetches, so everything is rendered up front.
The palette matches overview.html.
"""
import html
import json
import os
import re

CSS = """
:root{--bg:#f8fafc;--surface:#fff;--subtle:#f1f5f9;--border:#e2e8f0;--border-strong:#cbd5e1;--ink:#0f172a;
--ink-2:#334155;--muted:#64748b;--blue:#1d4ed8;--blue-soft:#eff6ff;--blue-border:#bfdbfe;--amber:#b45309;
--amber-soft:#fffbeb;--amber-border:#fcd34d;--emerald:#047857;--emerald-soft:#ecfdf5;--emerald-border:#6ee7b7;
--rose:#be123c;--rose-soft:#fff1f2;--rose-border:#fda4af;--indigo:#4338ca;--indigo-soft:#eef2ff;--indigo-border:#a5b4fc;
--sans:ui-sans-serif,-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,Helvetica,Arial,sans-serif;
--mono:ui-monospace,SFMono-Regular,Menlo,Monaco,Consolas,"Liberation Mono",monospace;--radius:12px}
*{box-sizing:border-box}body{margin:0;font-family:var(--sans);background:var(--bg);color:var(--ink);line-height:1.55;
-webkit-font-smoothing:antialiased}a{color:var(--blue);text-decoration:none}a:hover{text-decoration:underline}
code,pre{font-family:var(--mono)}code{font-size:.84em;background:var(--subtle);border:1px solid var(--border);
padding:1px 5px;border-radius:5px}
.topnav{position:sticky;top:0;z-index:5;background:rgba(255,255,255,.94);backdrop-filter:blur(8px);
border-bottom:1px solid var(--border)}.topnav-inner{max-width:1280px;margin:0 auto;padding:.7rem 1.5rem;display:flex;
gap:1rem;align-items:center;justify-content:space-between;flex-wrap:wrap}.brand{font-weight:700;color:var(--ink)}
.brand small{color:var(--muted);font-weight:500;margin-left:.5rem}.topnav nav a{margin-left:1rem;font-size:.9rem;color:var(--ink-2)}
.layout{max-width:1280px;margin:0 auto;padding:1.5rem;display:grid;grid-template-columns:240px 1fr;gap:1.75rem}
.layout.single{grid-template-columns:1fr}
.side{position:sticky;top:4rem;align-self:start;max-height:calc(100vh - 5rem);overflow:auto;font-size:.9rem}
.side h4{margin:1rem 0 .35rem;font-size:.72rem;text-transform:uppercase;letter-spacing:.06em;color:var(--muted)}
.side a{display:block;padding:.2rem .6rem;border-radius:6px;color:var(--ink-2)}.side a.on{background:var(--blue-soft);
color:var(--blue);font-weight:600}main{min-width:0}
h1{font-size:1.7rem;margin:.2rem 0 .4rem;letter-spacing:-.01em}h2{font-size:1.2rem;margin:2rem 0 .6rem;padding-bottom:.3rem;
border-bottom:1px solid var(--border)}h3{font-size:1rem;margin:1.3rem 0 .4rem}.lede{color:var(--ink-2);max-width:62rem}
.muted{color:var(--muted)}.small{font-size:.85rem}
.cards{display:grid;grid-template-columns:repeat(auto-fill,minmax(170px,1fr));gap:.75rem;margin:1rem 0}
.card{background:var(--surface);border:1px solid var(--border);border-radius:var(--radius);padding:.8rem 1rem;
box-shadow:0 1px 2px rgba(15,23,42,.05)}.card .n{font-size:1.5rem;font-weight:700}.card .l{color:var(--muted);font-size:.82rem}
table{width:100%;border-collapse:collapse;background:var(--surface);border:1px solid var(--border);border-radius:var(--radius);
overflow:hidden;font-size:.88rem;margin:.5rem 0 1rem}th,td{text-align:left;padding:.45rem .65rem;border-bottom:1px solid var(--border);
vertical-align:top}th{background:var(--subtle);font-weight:600;color:var(--ink-2);font-size:.8rem}tr:last-child td{border-bottom:0}
.pill{display:inline-block;padding:1px 8px;border-radius:999px;font-size:.75rem;font-weight:600;border:1px solid;white-space:nowrap}
.ok{background:var(--emerald-soft);color:var(--emerald);border-color:var(--emerald-border)}
.warn{background:var(--amber-soft);color:var(--amber);border-color:var(--amber-border)}
.bad{background:var(--rose-soft);color:var(--rose);border-color:var(--rose-border)}
.info{background:var(--blue-soft);color:var(--blue);border-color:var(--blue-border)}
.idle{background:var(--subtle);color:var(--muted);border-color:var(--border-strong)}
.hold{background:var(--indigo-soft);color:var(--indigo);border-color:var(--indigo-border)}
.cite{font-family:var(--mono);font-size:.8em;overflow-wrap:anywhere}td .pill{white-space:nowrap}
.box{background:var(--surface);border:1px solid var(--border);border-radius:var(--radius);padding:.9rem 1.1rem;margin:.75rem 0}
.box.bad{border-color:var(--rose-border);background:var(--rose-soft);color:var(--ink)}.box.warn{border-color:var(--amber-border);
background:var(--amber-soft);color:var(--ink)}.box.ok{border-color:var(--emerald-border);background:var(--emerald-soft);color:var(--ink)}
.box.info{border-color:var(--blue-border);background:var(--blue-soft);color:var(--ink)}
.scroll{overflow-x:auto;margin:.5rem 0 1rem}.scroll table{width:auto;min-width:100%;margin:0}
ul.tight{margin:.3rem 0;padding-left:1.2rem}ul.tight li{margin:.15rem 0}
footer{max-width:1280px;margin:2rem auto;padding:0 1.5rem 2rem;color:var(--muted);font-size:.8rem}
@media(max-width:900px){.layout{grid-template-columns:1fr}.side{position:static;max-height:none}}
"""


def esc(s):
    return html.escape("" if s is None else str(s), quote=True)


def slug(name):
    s = re.sub(r"[^A-Za-z0-9._-]+", "_", str(name)).strip("_")
    return s or "_"


def pill(text, cls):
    return '<span class="pill %s">%s</span>' % (cls, esc(text))


def table(headers, rows, empty="None."):
    if not rows:
        return '<p class="muted">%s</p>' % esc(empty)
    out = ["<table><thead><tr>"] + ["<th>%s</th>" % esc(h) for h in headers] + ["</tr></thead><tbody>"]
    for r in rows:
        out.append("<tr>" + "".join("<td>%s</td>" % c for c in r) + "</tr>")
    out.append("</tbody></table>")
    return "".join(out)


def cards(items):
    return '<div class="cards">' + "".join(
        '<div class="card"><div class="n">%s</div><div class="l">%s</div></div>' % (esc(n), esc(l)) for n, l in items) + "</div>"


def page(title, body, brand, nav=(), side="", rel_root="", subtitle=""):
    links = "".join('<a href="%s%s">%s</a>' % (rel_root, href, esc(label)) for label, href in nav)
    layout = '<div class="layout">%s<main>%s</main></div>' % (side, body) if side else \
        '<div class="layout single"><main>%s</main></div>' % body
    return ('<!DOCTYPE html>\n<html lang="en"><head><meta charset="utf-8">'
            '<meta name="viewport" content="width=device-width, initial-scale=1">'
            '<title>%s</title><style>%s</style></head><body>'
            '<div class="topnav"><div class="topnav-inner"><div class="brand">%s<small>%s</small></div><nav>%s</nav></div></div>'
            '%s<footer>Generated by the modernization kit from the files listed on this page. Regenerate; do not edit by hand.'
            '</footer></body></html>\n') % (esc(title), CSS, esc(brand), esc(subtitle), links, layout)


def load_json(path):
    if not path or not os.path.isfile(path):
        return None
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def write(path, text):
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)


def load_config(config_path):
    """(config dict, project root) with paths resolved by the caller against the root."""
    cfg = load_json(config_path) or {}
    return cfg, os.path.dirname(os.path.abspath(config_path))


def merged_rules(rules_dir):
    """Rules from <dir>/*.json and <dir>/programs/*.json, as trace_check.py merges them."""
    rules = []
    if not rules_dir or not os.path.isdir(rules_dir):
        return None
    files = sorted(os.path.join(rules_dir, f) for f in os.listdir(rules_dir) if f.endswith(".json"))
    prog = os.path.join(rules_dir, "programs")
    if os.path.isdir(prog):
        files += sorted(os.path.join(prog, f) for f in os.listdir(prog) if f.endswith(".json"))
    found = False
    for p in files:
        try:
            d = load_json(p)
        except ValueError:
            continue
        if isinstance(d, dict) and isinstance(d.get("rules"), list):
            found = True
            rules += [r for r in d["rules"] if isinstance(r, dict)]
    return rules if found else None


def markdown_section(path, title):
    """Lines of the '## <title>' section of a Markdown file (without the heading), or None."""
    if not path or not os.path.isfile(path):
        return None
    with open(path, encoding="utf-8", errors="replace") as f:
        lines = f.read().splitlines()
    out, inside = [], False
    for line in lines:
        if line.startswith("## "):
            if inside:
                break
            inside = line[3:].strip().lower() == title.lower()
            continue
        if inside:
            out.append(line)
    return out if inside or out else None


def table_rows(lines):
    """Data rows of the Markdown tables in lines (header and separator rows dropped)."""
    rows, header_seen = [], False
    for line in lines or []:
        s = line.strip()
        if not s.startswith("|"):
            header_seen = False
            continue
        cells = [c.strip() for c in s.strip("|").split("|")]
        if all(re.fullmatch(r":?-{2,}:?", c) for c in cells if c):
            continue
        if not header_seen:
            header_seen = True
            continue
        if any(cells):
            rows.append(cells)
    return rows
