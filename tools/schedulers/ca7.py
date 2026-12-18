"""CA-7 (Broadcom Workload Automation CA 7): batch terminal input and LJOB listings.

Two layouts are read:
  * batch terminal input (DB.x screens, JOBCONN/JTRG ADD statements): keyword level, by
    legacy_parsers.parse_ca7;
  * LJOB listings (LIST=ALL, RQMT, TRIG ...): one block per job, opened by the command echo
    (`LJOB,JOB=name`) or the page header (`JOB=name LIST=...  PAGE nnnn`), with the job row
    (name, JCL id, JCL member, system) and dashed section banners. Inside REQUIREMENTS-type
    sections `JOB=x` is a predecessor; inside TRIGGERED JOBS it is a job this job triggers;
    inside TRIGGERED BY it is a job that triggers this one. `JOB=x` there never defines a job.
"""
import re

import legacy_parsers as lp
from schedulers._common import job

ID = "ca-7"
NAME = "CA-7"
KIND = "scheduler_ca7"
PRIORITY = 60
SUPPORT = "partial"
NOTE = ("batch terminal input (keyword level) and LJOB listings: jobs, JCL member, job requirements "
        "(predecessors), triggered jobs and dataset triggers; schedules (SCHID calendars), user and "
        "dataset requirements are recorded but not resolved, and lines it cannot read are counted as a parse gap")
SNIFF = re.compile(r"\bCA-?7\b|\bLJOB\b|\bSCHID\s*=|\bJOBCONN\b|\bTRGID\s*=|\bDEMAND,JOB=")
JCL_MARKERS = [
    (re.compile(r"^(//\*)?#(JI|JO|XI|XO|JEND|XEND|SCC|NTR|ARF|MSG|HLD|RES)\b"), "CA-7 JCL override statement"),
    (re.compile(r"\bPGM=U7SVC\b"), "CA-7 command step (U7SVC)"),
]

NAME_RX = r"[A-Z0-9#@$]+"
MAX_NAME = 8
LJOB = re.compile(r"^\s*1?\s*LJOB\b.*?\bJOB=(%s)" % NAME_RX, re.I)
PAGE = re.compile(r"^\s*1?\s*JOB=(%s)\s+LIST=\S*.*\bPAGE\s+\d+\s*$" % NAME_RX, re.I)
BANNER = re.compile(r"^\s*-{3,}\s*([A-Z][A-Z /&.-]*?)\s*-{3,}\s*$", re.I)
COLUMNS = re.compile(r"^\s*(JOB\s+-+JCL-+|NAME\s+ID\s+MEMBER\b)", re.I)
JOB_ROW = re.compile(r"^\s*(%s)\s+(\d{1,3})\s+(%s)\s+(\S+)" % (NAME_RX, NAME_RX), re.I)
JOB_REF = re.compile(r"^\s*(/)?\s*JOB=(%s)" % NAME_RX, re.I)
DSN_REF = re.compile(r"^\s*(/)?\s*DSN=([A-Z0-9#@$.()+-]+)", re.I)
OTHER_REQ = re.compile(r"^\s*(/)?\s*(USR|NWK|HOLD|JCLOVRD|VRM|RSRC)=", re.I)
SCHID = re.compile(r"\bSCHID=(\d+)", re.I)

PREDECESSOR_SECTIONS = ("REQUIREMENT", "PREDECESSOR", "TRIGGERED BY", "TRIGGERING JOB")
TRIGGER_SECTIONS = ("TRIGGERED JOB", "JOB TRIGGER", "JOBS TRIGGERED")
DATASET_TRIGGER_SECTIONS = ("DATASET TRIGGER", "DSN TRIGGER")
INFO_SECTIONS = ("JOB INFORMATION", "SCHEDULE", "STEP", "DD", "PROSE", "NETWORK", "ARF", "VRM", "RESOURCE")


def _section_kind(title):
    t = title.upper()
    for kind, keys in (("dataset_trigger", DATASET_TRIGGER_SECTIONS), ("trigger", TRIGGER_SECTIONS),
                       ("predecessor", PREDECESSOR_SECTIONS), ("info", INFO_SECTIONS)):
        if any(t.startswith(k) for k in keys):
            return kind
    return "unknown"


def is_listing(lines):
    return any(LJOB.match(ln) or PAGE.match(ln) for ln in lines)


def parse_listing(lines, rel, start):
    """Jobs from an LJOB listing, from line index `start` on; returns (jobs, unparsed, recognised)."""
    jobs, cur, section, title, skipping = {}, None, None, None, False
    unparsed, recognised, invalid = 0, {}, {}

    def note(what):
        recognised[what] = recognised.get(what, 0) + 1

    def valid(name, n):
        if len(name) <= MAX_NAME:
            return True
        invalid.setdefault(name, n)
        return False

    for n in range(start + 1, len(lines) + 1):
        s = lp.strip_eol(lines[n - 1])
        t = s.strip()
        if not t or t.startswith("**"):
            continue
        m = LJOB.match(s) or PAGE.match(s)
        if m:
            name = m.group(1).upper()
            if not valid(name, n):
                # the block of a job that cannot exist is skipped, never credited to the previous job
                cur, section, title, skipping = None, None, None, True
                continue
            skipping = False
            if cur is None or cur["name"] != name:
                cur = jobs.setdefault(name, job(rel, n, name, "ca-7", dataset_triggers=[], dataset_requirements=[]))
                section = title = None
            continue
        if COLUMNS.match(s):
            continue
        if cur is None:
            if not skipping:
                unparsed += 1
            continue
        m = JOB_ROW.match(s)
        if m and m.group(1).upper() == cur["name"] and section is None:
            cur["member"], cur["system"] = m.group(3).upper(), m.group(4).upper()
            continue
        m = BANNER.match(s)
        if m:
            title = m.group(1).upper()
            section = _section_kind(title)
            continue
        if section in ("predecessor", "trigger"):
            m = JOB_REF.match(s)
            if m:
                ref = m.group(2).upper()
                schid = SCHID.search(s)
                if not valid(ref, n):
                    pass
                elif m.group(1):
                    note("negative job requirement")
                elif section == "trigger":
                    cur["triggers"].append({"job": ref, "line": n, **({"schid": schid.group(1)} if schid else {})})
                elif ref != cur["name"]:
                    cur["predecessors"].append({"job": ref, "line": n})
                continue
            m = DSN_REF.match(s)
            if m and section == "predecessor":
                cur["dataset_requirements"].append({"dsn": m.group(2).upper(), "line": n,
                                                    **({"negative": True} if m.group(1) else {})})
                note("dataset requirement")
                continue
            m = OTHER_REQ.match(s)
            if m and section == "predecessor":
                note("%s requirement" % m.group(2).upper())
                continue
        elif section == "dataset_trigger":
            m = DSN_REF.match(s)
            if m:
                cur["dataset_triggers"].append({"dsn": m.group(2).upper(), "line": n})
                continue
        elif section == "info":
            note(title)
            continue
        unparsed += 1
    for j in jobs.values():
        if not j["dataset_requirements"]:
            del j["dataset_requirements"]
    return list(jobs.values()), unparsed, recognised, invalid


def parse(lines, rel):
    start = next((i for i, ln in enumerate(lines) if LJOB.match(ln) or PAGE.match(ln)), None)
    head = lines if start is None else lines[:start]
    r = lp.parse_ca7(head, rel)
    jobs, unparsed, recognised, invalid = r["jobs"], r["unparsed_lines"], {}, {}
    if start is not None:
        listed, unparsed_l, recognised, invalid = parse_listing(lines, rel, start)
        by_name = {j["name"]: j for j in jobs}
        for j in listed:
            if j["name"] in by_name:
                old = by_name[j["name"]]
                for k in ("predecessors", "triggers", "dataset_triggers"):
                    old[k] = (old.get(k) or []) + j.get(k, [])
            else:
                jobs.append(j)
        unparsed += unparsed_l
    gaps = []
    if invalid:
        gaps.append("job names longer than %d characters, not valid CA-7 job names; their listing blocks and the "
                    "triggers and requirements naming them are not read: %s" %
                    (MAX_NAME, ", ".join("%s (line %d)" % kv for kv in sorted(invalid.items()))))
    if unparsed:
        gaps.append("%d lines not interpreted (CA-7 keyword extraction)" % unparsed)
    if recognised:
        gaps.append("listing lines recognised but not interpreted: %s" %
                    ", ".join("%s x%d" % kv for kv in sorted(recognised.items())))
    return {"jobs": jobs, "gaps": gaps}
