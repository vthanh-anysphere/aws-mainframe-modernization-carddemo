"""Pluggable job-scheduler parsers.

Every module in this package (except names starting with `_`) is one scheduler
product. Adding a scheduler means adding one file here; inventory.py and
tech_detect.py find it automatically. A module must define:

  ID       scheduler id written to each job's `scheduler` field ("control-m")
  NAME     product name shown in reports ("Control-M")
  KIND     member kind for its exports ("scheduler_controlm")
  SUPPORT  kit support for its exports: "deep", "partial" or "detected"
  NOTE     one sentence: what the parser reads and what it leaves out
  SNIFF    compiled regex that recognises an export from its first 200 lines
           (upper-cased text)
  parse(lines, rel) -> {"jobs": [...], "gaps": ["reason", ...]}

and may define:

  JCL_MARKERS  list of (compiled regex, description) found in JCL or in-stream
               cards when the product drives the job (AutoEdit variables, trailer
               steps), so the product is detected even without an export
  PRIORITY     sniff order, lower first (default 50)

Each job is a dict with `name`, `member`, `scheduler`, `file`, `line`, and any of
`predecessors` / `triggers` ([{"job", "line"}]), `in_conditions` /
`out_conditions` ([{"name", "sign"}]) and `schedule`, which is what
inventory.py's cross-reference reads. Stdlib only and deterministic.
"""
import importlib
import os
import pkgutil

REQUIRED = ("ID", "NAME", "KIND", "SUPPORT", "NOTE", "SNIFF", "parse")
SUPPORT = ("deep", "partial", "detected")
_modules = None


def modules():
    """All scheduler modules, in sniff order."""
    global _modules
    if _modules is None:
        found = []
        here = os.path.dirname(os.path.abspath(__file__))
        for info in sorted(pkgutil.iter_modules([here]), key=lambda m: m.name):
            if info.name.startswith("_"):
                continue
            mod = importlib.import_module("%s.%s" % (__name__, info.name))
            missing = [a for a in REQUIRED if not hasattr(mod, a)]
            if missing:
                raise ImportError("scheduler module %s lacks %s" % (info.name, ", ".join(missing)))
            if mod.SUPPORT not in SUPPORT:
                raise ImportError("scheduler module %s has SUPPORT %r" % (info.name, mod.SUPPORT))
            found.append(mod)
        _modules = sorted(found, key=lambda m: (getattr(m, "PRIORITY", 50), m.ID))
    return _modules


def sniff(text_head_upper):
    for m in modules():
        if m.SNIFF.search(text_head_upper):
            return m.KIND
    return None


def by_kind(kind):
    return next((m for m in modules() if m.KIND == kind), None)


def by_id(sched_id):
    return next((m for m in modules() if m.ID == sched_id), None)


def kinds():
    return {m.KIND for m in modules()}
