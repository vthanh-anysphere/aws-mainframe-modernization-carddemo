"""Control-M (BMC): XML table/folder exports and Automation API JSON."""
import re

import legacy_parsers as lp

ID = "control-m"
NAME = "Control-M"
KIND = "scheduler_controlm"
PRIORITY = 30
SUPPORT = "deep"
NOTE = ("XML (DEFTABLE, SMART_FOLDER, FOLDER) and JSON exports: jobs, folders, IN/OUT conditions, schedules, "
        "ON/DO and SHOUT; calendars are named but not expanded")
SNIFF = re.compile(r"<(DEFTABLE|SCHED_TABLE|SMART_FOLDER|FOLDER|TABLE)\b|<JOB\s[^>]*JOBNAME=|"
                   r"\"TYPE\"\s*:\s*\"(JOB|FOLDER|SIMPLEFOLDER)")
JCL_MARKERS = [
    (re.compile(r"%%[A-Z$][A-Z0-9_$#@.]*"), "Control-M AutoEdit variable or statement"),
    (re.compile(r"\bPGM=(CTMAPI|IOAAPI|CTMCND|IOACND)\b"), "Control-M utility step"),
]


def parse(lines, rel):
    r = lp.parse_controlm(lines, rel)
    return {"jobs": r["jobs"], "gaps": [r["error"]] if r.get("error") else []}
