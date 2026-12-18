#!/usr/bin/env python3
"""Declared evidence: each wave or pull request names, before any code is written, the artifact
that will convince a reviewer, and verification checks that artifact exists.

A declaration is a Markdown table (templates/evidence.md) whose rows start with a kind:

  | Kind | Artifact | What it must show |
  |---|---|---|
  | parity-diff | modernization/parity/report.md | nightly-* cases byte-identical; diffs/ empty |
  | rule-traceability | modernization/rules/TRACEABILITY.md | BR-PAY001-001..014 each cited in code and a test |

Kinds:
  parity-diff         parity report and diff artifacts (tools/parity_run.py)
  rule-traceability   traceability matrix (tools/trace_check.py --code)
  statechart          state machine of a posting/settlement/batch-restart flow: Mermaid
                      stateDiagram or a TLA+ module (templates/statechart.md)
  edge-case-summary   edge-case fixtures and what each proves (boundaries, sign, overflow, empty input)
  property-tests      property-based or stateful tests (jqwik) with the invariants they check
  guardrail-scan      tools/guardrail_scan.py --json output

Checks: at least one declaration; known kinds; artifact paths relative and inside the project.
With --require-artifacts each artifact exists and is not empty, and a statechart artifact holds
a state diagram or TLA+ module.

Usage:
  python3 tools/evidence_check.py --dir modernization/evidence [--require-artifacts] [--root .]
  python3 tools/evidence_check.py PR_BODY.md [--require-artifacts]
Exit codes: 0 ok, 1 problems, 2 usage error.
"""
import argparse
import glob
import os
import re
import sys

KINDS = {
    "parity-diff": "parity report and diff artifacts",
    "rule-traceability": "traceability matrix",
    "statechart": "state machine (Mermaid stateDiagram or TLA+)",
    "edge-case-summary": "edge-case fixtures summary",
    "property-tests": "property-based / stateful tests",
    "guardrail-scan": "guardrail scan output",
}
ROW = re.compile(r"^\s*\|\s*`?([a-z][a-z-]+)`?\s*\|\s*`?([^|`]*?)`?\s*\|(.*)\|\s*$")
STATECHART = re.compile(r"stateDiagram|-{4,}\s*MODULE\b|\bstatechart\b", re.I)


def evidence_lines(text):
    """(line number, line) of the "Evidence" section when the file has one (a PR body), else of the whole file."""
    lines = list(enumerate(text.splitlines(), 1))
    start = next((i for i, (_, l) in enumerate(lines) if re.match(r"^#{1,6}\s.*\bevidence\b", l, re.I)), None)
    if start is None:
        return lines
    level = len(lines[start][1]) - len(lines[start][1].lstrip("#"))
    end = next((i for i in range(start + 1, len(lines))
                if re.match(r"^#{1,%d}\s" % level, lines[i][1])), len(lines))
    return lines[start + 1:end]


def declarations(text):
    out = []
    for n, line in evidence_lines(text):
        m = ROW.match(line)
        if not m or m.group(1) == "kind" or set(m.group(2)) <= set("-: "):
            continue
        out.append({"line": n, "kind": m.group(1), "artifact": m.group(2).strip(), "shows": m.group(3).strip().strip("|").strip()})
    return out


def check_file(path, root, require):
    problems = []
    with open(path, encoding="utf-8") as f:
        decls = declarations(f.read())
    rel = os.path.relpath(path)
    if not decls:
        return [f"{rel}: no evidence declared (a table row: | <kind> | <artifact path> | <what it must show> |)"], []
    for d in decls:
        where = f"{rel}:{d['line']}"
        if d["kind"] not in KINDS:
            problems.append(f"{where}: unknown evidence kind {d['kind']!r} (one of: {', '.join(KINDS)})")
            continue
        art = d["artifact"]
        if not art or art.startswith("<"):
            problems.append(f"{where}: {d['kind']}: no artifact path")
            continue
        if os.path.isabs(art) or ".." in art.replace("\\", "/").split("/"):
            problems.append(f"{where}: {d['kind']}: artifact must be a path inside the project: {art}")
            continue
        if not d["shows"] or d["shows"].startswith("<"):
            problems.append(f"{where}: {d['kind']}: say what the artifact must show")
        if require:
            full = os.path.join(root, art)
            if not os.path.exists(full):
                problems.append(f"{where}: {d['kind']}: declared artifact does not exist: {art}")
            elif os.path.isdir(full) and not any(os.scandir(full)):
                problems.append(f"{where}: {d['kind']}: declared artifact directory is empty: {art}")
            elif os.path.isfile(full) and os.path.getsize(full) == 0:
                problems.append(f"{where}: {d['kind']}: declared artifact is empty: {art}")
            elif d["kind"] == "statechart" and os.path.isfile(full):
                with open(full, encoding="utf-8", errors="replace") as f:
                    if not STATECHART.search(f.read()):
                        problems.append(f"{where}: statechart: {art} holds no stateDiagram or TLA+ MODULE")
    return problems, decls


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("files", nargs="*", help="declaration files (an evidence file or a PR body)")
    ap.add_argument("--dir", help="directory of declarations (*.md); at least one is required")
    ap.add_argument("--root", default=".", help="project root the artifact paths are relative to")
    ap.add_argument("--require-artifacts", action="store_true", help="every declared artifact must exist and not be empty")
    a = ap.parse_args()
    files = list(a.files)
    if a.dir:
        found = sorted(glob.glob(os.path.join(a.dir, "*.md")))
        if not found:
            print(f"FAIL: no evidence declaration under {a.dir}: before a wave is generated, copy templates/evidence.md "
                  f"to {a.dir}/<wave>.md and name the artifact that will convince the reviewer")
            return 1
        files += found
    if not files:
        ap.error("give declaration files or --dir")
    problems, count, kinds = [], 0, set()
    for f in files:
        if not os.path.isfile(f):
            problems.append(f"{f}: not found")
            continue
        p, decls = check_file(f, a.root, a.require_artifacts)
        problems += p
        count += len(decls)
        kinds |= {d["kind"] for d in decls if d["kind"] in KINDS}
    for p in problems:
        print(f"FAIL: {p}")
    if problems:
        return 1
    print(f"OK: {count} evidence declaration(s) in {len(files)} file(s) ({', '.join(sorted(kinds))})"
          + ("; every artifact exists" if a.require_artifacts else ""))
    return 0


if __name__ == "__main__":
    sys.exit(main())
