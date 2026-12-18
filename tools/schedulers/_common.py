"""Helpers shared by scheduler modules."""
import re

KEYWORD_VALUE = re.compile(r"([A-Z][A-Z0-9_]*)\(\s*('(?:[^']|'')*'|[^()]*)\s*\)", re.I)


def job(rel, line, name, scheduler, **kw):
    d = {"name": name.upper(), "member": (kw.pop("member", None) or name).upper(), "predecessors": [],
         "triggers": [], "schedule": None, "scheduler": scheduler}
    d.update(kw)
    d["file"], d["line"] = rel, line
    return d


def names_in(value):
    """`(A,B)`, `A,B` or `A` -> ["A", "B"]."""
    v = value.strip()
    if v.startswith("(") and v.endswith(")"):
        v = v[1:-1]
    return [x.strip().upper() for x in re.split(r"[,\s]+", v) if x.strip()]


def keyword_values(text):
    """KEY(value) pairs of a batch-loader style statement, upper-cased keys."""
    return {m.group(1).upper(): m.group(2).strip().strip("'") for m in KEYWORD_VALUE.finditer(text)}


def is_comment(stripped):
    return not stripped or stripped.startswith(("/*", "*", "#", "--"))
