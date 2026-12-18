#!/usr/bin/env python3
"""Mechanical guardrails for the migrated code: the checks that used to be prose in .cursor/rules.

Fails (exit 1) on:
  suppression       a warning suppression or lint/test disable anywhere under the scanned paths:
                    @SuppressWarnings, @SuppressFBWarnings, CHECKSTYLE:OFF, NOSONAR, NOPMD,
                    // noinspection, # noqa, # type: ignore, pylint: disable, eslint-disable,
                    @ts-ignore, @Disabled/@Ignore on tests
  build-bypass      a build file or analyser config that weakens the checks: skipped or
                    non-failing Checkstyle/SpotBugs/tests, exclude or suppression filter files,
                    -Xlint:-..., -nowarn, Checkstyle suppression filters
  floating-point    double/float/Double/Float or a float literal in production Java/Kotlin
                    (src/main/), comments and string literals ignored
  protected-path    with --base-ref: a file under the legacy tree or the golden outputs that
                    was modified, deleted, renamed or retyped since the base ref, committed or
                    not. New files (a first import, a new golden capture) are allowed.

There is no allow-list and no inline escape on purpose: a finding is fixed at its cause or
raised with a human as an open question. The build in templates/target-project enforces the
same rules (Checkstyle, ArchUnit, javac -Werror); this scan is the fast, build-free layer the
hooks and CI share.

Usage:
  python3 tools/guardrail_scan.py [--config modernize.config.json] [--paths migrated other/dir]
                                  [--base-ref origin/main] [--json out.json]
Exit codes: 0 clean, 1 findings, 2 usage error.
"""
import argparse
import json
import os
import re
import subprocess
import sys

SKIP_DIRS = {".git", "target", "build", "node_modules", ".gradle", ".idea", "__pycache__", ".mvn"}
TEXT_EXT = {".java", ".kt", ".kts", ".groovy", ".py", ".js", ".mjs", ".cjs", ".ts", ".tsx", ".sql", ".xml",
            ".properties", ".yml", ".yaml", ".gradle", ".json", ".sh", ".md"}
CODE_EXT = {".java", ".kt", ".kts", ".groovy", ".py", ".js", ".mjs", ".cjs", ".ts", ".tsx", ".sql", ".sh", ".gradle"}
JVM_EXT = {".java", ".kt"}

SUPPRESSIONS = [
    ("@SuppressWarnings", re.compile(r"@(?:java\.lang\.)?SuppressWarnings\b"), JVM_EXT),
    ("@SuppressFBWarnings", re.compile(r"@(?:[\w.]+\.)?SuppressFBWarnings\b"), JVM_EXT),
    ("@Disabled/@Ignore test", re.compile(r"@(?:org\.junit\.jupiter\.api\.)?Disabled\w*\b|@(?:org\.junit\.)?Ignore\b"), JVM_EXT),
    ("CHECKSTYLE:OFF", re.compile(r"CHECKSTYLE\s*:?\s*OFF", re.I), CODE_EXT),
    ("NOSONAR", re.compile(r"\bNOSONAR\b"), CODE_EXT),
    ("NOPMD", re.compile(r"\bNOPMD\b"), CODE_EXT),
    ("noinspection", re.compile(r"//\s*noinspection\b"), CODE_EXT),
    ("# noqa", re.compile(r"#\s*noqa\b", re.I), {".py"}),
    ("# type: ignore", re.compile(r"#\s*type:\s*ignore\b"), {".py"}),
    ("pylint: disable", re.compile(r"pylint:\s*disable"), {".py"}),
    ("eslint-disable", re.compile(r"eslint-disable"), {".js", ".mjs", ".cjs", ".ts", ".tsx"}),
    ("@ts-ignore", re.compile(r"@ts-(?:ignore|nocheck|expect-error)\b"), {".ts", ".tsx", ".js"}),
]
BUILD_FILES = re.compile(r"(^|/)(pom\.xml|build\.gradle(\.kts)?|settings\.gradle(\.kts)?|checkstyle[\w.-]*\.xml|spotbugs[\w.-]*\.xml|"
                         r"\.mvn/maven\.config|\.mvn/jvm\.config|gradle\.properties)$")
BUILD_BYPASS = [
    ("skipped check", re.compile(r"<skip>\s*true\s*</skip>|<(?:%(p)s)>\s*true|-D(?:%(p)s)(?!\s*=\s*false)\b|^\s*(?:%(p)s)\s*=\s*true"
                                 % {"p": r"checkstyle\.skip|spotbugs\.skip|maven\.test\.skip|skipTests|maven\.test\.failure\.ignore"})),
    ("non-failing check", re.compile(r"<(failOnViolation|failOnError|failsOnError|failOnWarning)>\s*false\s*<|"
                                     r"<testFailureIgnore>\s*true|ignoreFailures\s*=?\s*true|<maxAllowedViolations>\s*[1-9]")),
    ("exclude or suppression file", re.compile(r"excludeFilterFile|suppressionsLocation|<suppressionsFile|excludeBugsFile")),
    ("disabled compiler warnings", re.compile(r"-Xlint:-|-nowarn\b|<showWarnings>\s*false|<compilerArgument>\s*-Xlint:none")),
    ("Checkstyle suppression filter", re.compile(r"<module\s+name=\"(SuppressionFilter|SuppressWarningsHolder|SuppressionCommentFilter|"
                                                 r"SuppressWithPlainTextCommentFilter|SuppressWithNearbyCommentFilter|SuppressionXpathFilter|"
                                                 r"SuppressionSingleFilter)\"")),
]
FLOAT_TYPES = re.compile(r"\b(double|float|Double|Float)\b")
FLOAT_LITERAL = re.compile(r"(?<![\w.])(\d+\.\d*|\.\d+|\d+)([eE][+-]?\d+)?[fFdD]\b")


def strip_comments_and_strings(text):
    """Blank out comments and string/char literals, keeping line structure (Java/Kotlin lexical rules, text blocks included)."""
    out, i, n = [], 0, len(text)
    while i < n:
        c = text[i]
        if text.startswith("//", i):
            j = text.find("\n", i)
            j = n if j < 0 else j
            out.append(" " * (j - i))
            i = j
        elif text.startswith("/*", i):
            j = text.find("*/", i + 2)
            j = n if j < 0 else j + 2
            out.append(re.sub(r"[^\n]", " ", text[i:j]))
            i = j
        elif text.startswith('"""', i):
            j = text.find('"""', i + 3)
            j = n if j < 0 else j + 3
            out.append(re.sub(r"[^\n]", " ", text[i:j]))
            i = j
        elif c in "\"'":
            j = i + 1
            while j < n and text[j] != c and text[j] != "\n":
                j += 2 if text[j] == "\\" else 1
            j = min(j + 1, n)
            out.append(" " * (j - i))
            i = j
        else:
            out.append(c)
            i += 1
    return "".join(out)


def is_main_source(rel):
    return "/src/main/" in "/" + rel.replace(os.sep, "/")


def scan_text(rel, text):
    """Findings [(line, rule, message)] for one file's text; rel decides which checks apply."""
    rel = rel.replace(os.sep, "/")
    ext = os.path.splitext(rel)[1].lower()
    findings = []
    lines = text.splitlines()
    for rule_name, rx, exts in SUPPRESSIONS:
        if ext in exts:
            for n, line in enumerate(lines, 1):
                if rx.search(line):
                    findings.append((n, "suppression", f"{rule_name} is not allowed: fix the cause the warning points at, "
                                                        "or raise it with a human as an open question"))
    if BUILD_FILES.search(rel):
        for rule_name, rx in BUILD_BYPASS:
            for n, line in enumerate(lines, 1):
                if rx.search(line):
                    findings.append((n, "build-bypass", f"{rule_name}: the build checks must run and fail the build"))
    if ext in JVM_EXT and is_main_source(rel):
        code = strip_comments_and_strings(text).splitlines()
        for n, line in enumerate(code, 1):
            if FLOAT_TYPES.search(line) or FLOAT_LITERAL.search(line):
                findings.append((n, "floating-point", "binary floating point in production code: COBOL decimals are exact; "
                                                      "use Money / PicNumber / BigDecimal with an explicit CobolRounding"))
    return sorted(set(findings))


def walk(root):
    if os.path.isfile(root):
        yield root
        return
    for d, dirs, files in os.walk(root):
        dirs[:] = sorted(x for x in dirs if x not in SKIP_DIRS)
        for f in sorted(files):
            yield os.path.join(d, f)


def scan_paths(paths, base="."):
    findings = []
    for p in paths:
        full = p if os.path.isabs(p) else os.path.join(base, p)
        if not os.path.exists(full):
            continue
        for f in walk(full):
            rel = os.path.relpath(f, base)
            name = os.path.basename(f)
            if os.path.splitext(f)[1].lower() not in TEXT_EXT and not BUILD_FILES.search(rel.replace(os.sep, "/")) and name != "maven.config":
                continue
            try:
                with open(f, encoding="utf-8", errors="replace") as fh:
                    text = fh.read()
            except OSError:
                continue
            findings += [(rel, n, r, m) for n, r, m in scan_text(rel, text)]
    return findings


def git(args, cwd):
    r = subprocess.run(["git", *args], cwd=cwd, capture_output=True, text=True)
    return r.returncode, r.stdout, r.stderr


def protected_changes(protected, base_ref, cwd="."):
    """Files under the protected paths that were modified/deleted/renamed/retyped since base_ref, or are so in the working tree."""
    code, _, err = git(["rev-parse", "--verify", "--quiet", base_ref + "^{commit}"], cwd)
    if code != 0:
        return None, f"base ref {base_ref!r} not found (fetch it first, e.g. git fetch origin <branch>)"
    rels = [p for p in protected if p]
    out = []
    code, diff, err = git(["diff", "--name-status", "--no-renames", f"{base_ref}...HEAD", "--", *rels], cwd)
    if code != 0:
        return None, err.strip()
    for line in diff.splitlines():
        status, _, name = line.partition("\t")
        if status and status[0] != "A":
            out.append((name, status[0], "since " + base_ref))
    code, st, err = git(["status", "--porcelain", "--no-renames", "--untracked-files=no", "--", *rels], cwd)
    for line in st.splitlines():
        xy, name = line[:2], line[3:]
        if any(ch in "MDTR" for ch in xy):
            out.append((name, xy.strip()[0], "uncommitted"))
    return sorted(set(out)), None


def load_config(path):
    if path and os.path.isfile(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    return {}


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--config", default="modernize.config.json", help="modernize.config.json (paths.migrated, paths.legacy, parity.goldenPath)")
    ap.add_argument("--paths", nargs="*", help="paths to scan (default: paths.migrated from the config)")
    ap.add_argument("--base-ref", help="git ref the change is compared with for the protected-path check (CI: the PR base)")
    ap.add_argument("--json", help="write the findings as JSON here")
    a = ap.parse_args()
    cfg = load_config(a.config)
    base = os.path.dirname(os.path.abspath(a.config)) if os.path.isfile(a.config) else os.getcwd()
    paths = a.paths if a.paths else [cfg.get("paths", {}).get("migrated", "migrated")]
    findings = scan_paths(paths, base)
    protected_report = []
    if a.base_ref:
        protected = [cfg.get("paths", {}).get("legacy", "legacy"), cfg.get("parity", {}).get("goldenPath", "golden")]
        changes, err = protected_changes(protected, a.base_ref, base)
        if err:
            print(f"guardrail_scan: {err}", file=sys.stderr)
            return 2
        for name, status, when in changes:
            findings.append((name, 0, "protected-path", f"{ {'M': 'modified', 'D': 'deleted', 'T': 'type changed', 'R': 'renamed'}.get(status, status)} "
                                                        f"({when}): the legacy tree and golden outputs are read-only sources of truth"))
            protected_report.append(name)
    findings.sort()
    for rel, n, rule, msg in findings:
        print(f"{rel}:{n}: [{rule}] {msg}" if n else f"{rel}: [{rule}] {msg}")
    scanned = ", ".join(paths) + (f"; protected paths vs {a.base_ref}" if a.base_ref else "")
    if a.json:
        os.makedirs(os.path.dirname(os.path.abspath(a.json)), exist_ok=True)
        with open(a.json, "w", encoding="utf-8") as f:
            json.dump({"schema": "guardrail-scan/v1", "scanned": paths, "base_ref": a.base_ref,
                       "findings": [{"file": r, "line": n, "rule": k, "message": m} for r, n, k, m in findings]}, f, indent=2)
    if findings:
        print(f"FAIL: {len(findings)} guardrail finding(s) in {scanned}")
        return 1
    print(f"OK: no guardrail findings in {scanned}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
