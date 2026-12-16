#!/usr/bin/env python3
"""postToolUse (Write): advisory checks on Java the agent just wrote.

Flags floating-point types near money/decimal names and unordered collections
in batch code. Advisory only: it adds context, it never blocks.
"""
import os
import re
from _common import emit, load_config, project_root, read_input

data = read_input()
ti = data.get("tool_input") or {}
path = ti.get("file_path") or ti.get("path") or ti.get("target_file") or ""
if not path.endswith(".java"):
    emit({})
p = path if os.path.isabs(path) else os.path.join(project_root(), path)
try:
    src = open(p, encoding="utf-8", errors="replace").read()
except OSError:
    emit({})
issues = []
for n, line in enumerate(src.splitlines(), 1):
    if re.search(r"\b(double|float|Double|Float)\b", line) and re.search(r"(?i)(amt|amount|bal|balance|rate|interest|price|total|fee|money|cost)", line):
        issues.append(f"line {n}: floating point near a money/decimal name -> use BigDecimal")
    if re.search(r"\bnew\s+HashMap\b|\bnew\s+HashSet\b", line):
        issues.append(f"line {n}: HashMap/HashSet iteration order is undefined -> LinkedHashMap/LinkedHashSet if order reaches output")
    if re.search(r"RoundingMode\.HALF_EVEN", line):
        issues.append(f"line {n}: HALF_EVEN differs from COBOL ROUNDED (HALF_UP); confirm against the source")
if issues:
    emit({"additional_context": f"java_guard on {os.path.basename(path)}:\n- " + "\n- ".join(issues[:10]) +
          "\nSee .cursor/skills/java-generation/references/cobol-semantics.md."})
emit({})
