#!/usr/bin/env python3
"""Guardrails on code the agent writes under the migrated tree (paths.migrated).

--pre (preToolUse, Write): denies a write whose new text adds a warning suppression
(any marker listed in tools/guardrail_scan.py), a build bypass (skipped or
non-failing checks, exclude files) or binary floating point in production Java. The checks
are tools/guardrail_scan.py's, the same ones CI and the phase 6 gate run.

default (postToolUse, Write): advisory context on the Java file just written: the same
findings over the whole file, plus unordered collections and RoundingMode used outside the
COBOL primitives. It never blocks.
"""
import importlib.util
import os
import re
import sys

from _common import emit, load_config, project_root, read_input

PRE = "--pre" in sys.argv[1:]
CONTENT_KEYS = ("content", "contents", "new_string", "file_text", "code_edit", "text")


def scanner():
    here = os.path.dirname(os.path.abspath(__file__))
    for cand in (os.path.join(here, "..", "..", "tools", "guardrail_scan.py"),
                 os.path.join(project_root(), "tools", "guardrail_scan.py")):
        if os.path.isfile(cand):
            spec = importlib.util.spec_from_file_location("guardrail_scan", cand)
            mod = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(mod)
            return mod
    return None


def new_text(ti):
    parts = [ti[k] for k in CONTENT_KEYS if isinstance(ti.get(k), str)]
    for e in ti.get("edits") or []:
        if isinstance(e, dict):
            parts += [e[k] for k in CONTENT_KEYS if isinstance(e.get(k), str)]
    return "\n".join(parts)


data = read_input()
ti = data.get("tool_input") or {}
path = ti.get("file_path") or ti.get("path") or ti.get("target_file") or ""
if not path:
    emit({"permission": "allow"} if PRE else {})
root = project_root()
full = os.path.normpath(path if os.path.isabs(path) else os.path.join(root, path))
migrated = os.path.normpath(os.path.join(root, load_config().get("paths", {}).get("migrated", "migrated")))
in_migrated = full == migrated or full.startswith(migrated + os.sep)
rel = os.path.relpath(full, root)
gs = scanner()

if PRE:
    if not in_migrated or gs is None:
        emit({"permission": "allow"})
    found = gs.scan_text(rel, new_text(ti))
    if not found:
        emit({"permission": "allow"})
    listing = "\n".join(f"- {rel}:{n}: [{r}] {m}" for n, r, m in found[:10])
    emit({"permission": "deny", "user_message": f"Blocked a write to {rel}: it adds a guardrail violation",
          "agent_message": f"This write was blocked by the migrated-code guardrails (tools/guardrail_scan.py; CI and the phase 6 gate run the same checks):\n"
                           f"{listing}\nSuppressions and floating point have no escape hatch. Fix the cause (Money/PicNumber with an explicit "
                           "CobolRounding for decimals), or record an open question for a human in migrated/MIGRATION_NOTES.md."})

if not path.endswith(".java"):
    emit({})
try:
    with open(full, encoding="utf-8", errors="replace") as f:
        src = f.read()
except OSError:
    emit({})
issues = [f"line {n}: [{r}] {m}" for n, r, m in (gs.scan_text(rel, src) if gs and in_migrated else [])]
in_primitives = "/platform/cobol/" in full.replace(os.sep, "/")
for n, line in enumerate(src.splitlines(), 1):
    if re.search(r"\bnew\s+(HashMap|HashSet|Hashtable)\b|\b(Set|Map)\.(of|copyOf)\(", line):
        issues.append(f"line {n}: unordered collection; iteration order is undefined -> LinkedHashMap/LinkedHashSet/TreeMap if order reaches output")
    if not in_primitives and re.search(r"\bRoundingMode\.|\bMathContext\b", line):
        issues.append(f"line {n}: rounding outside platform.cobol -> state the COBOL intent with CobolRounding (ROUNDED MODE, truncation)")
if issues:
    emit({"additional_context": f"java_guard on {os.path.basename(path)}:\n- " + "\n- ".join(issues[:10]) +
          "\nSee .cursor/skills/java-generation/references/cobol-semantics.md."})
emit({})
