"""AutoSys Workload Automation (Broadcom): JIL job definitions."""
import re

from schedulers._common import job

ID = "autosys"
NAME = "AutoSys"
KIND = "scheduler_autosys"
PRIORITY = 20
SUPPORT = "partial"
NOTE = ("JIL insert_job blocks: job type, box, command or JCL member, condition (success/failure/done/terminated/"
        "notrunning/exitcode) as predecessors, days and start times; calendars, global variables and lookback are "
        "not evaluated")
SNIFF = re.compile(r"^\s*(INSERT_JOB|UPDATE_JOB)\s*:", re.M)
_KEY = re.compile(r"(?:^|\s)([a-z][a-z_]{2,})\s*:\s*", re.I)
_COND = re.compile(r"\b(s|success|f|failure|d|done|t|terminated|n|notrunning|e|exitcode)\s*\(\s*([A-Za-z0-9_.#@$-]+)",
                   re.I)
_STATUS = {"s": "success", "f": "failure", "d": "done", "t": "terminated", "n": "notrunning", "e": "exitcode"}
_SCHEDULE_KEYS = ("date_conditions", "days_of_week", "start_times", "start_mins", "run_calendar", "exclude_calendar",
                  "run_window", "timezone")


def parse(lines, rel):
    jobs, cur, unparsed, unevaluated = [], None, 0, 0
    for n, raw in enumerate(lines, 1):
        s = re.sub(r"/\*.*?\*/", "", raw.rstrip("\r\n")).strip()
        if not s or s.startswith("#"):
            continue
        keys = list(_KEY.finditer(s))
        if not keys or keys[0].start() > 1:
            unparsed += 1
            continue
        for i, m in enumerate(keys):
            key = m.group(1).lower()
            val = s[m.end(): keys[i + 1].start() if i + 1 < len(keys) else len(s)].strip().strip('"')
            if key in ("insert_job", "update_job"):
                cur = job(rel, n, val, ID, task_type=None)
                jobs.append(cur)
            elif key in ("delete_job", "delete_box"):
                cur = None
            elif cur is None:
                unparsed += 1
            elif key == "job_type":
                cur["task_type"] = val.upper()
            elif key == "box_name":
                cur["box"] = val.upper()
            elif key == "jcl_member":
                cur["member"] = val.upper()
            elif key in ("command", "machine", "jcl_library", "owner"):
                cur[key] = val
            elif key == "condition":
                for st, name in _COND.findall(val):
                    cur["predecessors"].append({"job": name.upper(), "line": n,
                                                "status": _STATUS.get(st[0].lower(), st.lower())})
                if re.search(r"\bv\s*\(|,\s*\d+\.\d+\s*\)", val, re.I):
                    unevaluated += 1
            elif key in _SCHEDULE_KEYS:
                cur["schedule"] = cur["schedule"] or {}
                cur["schedule"][key] = val
    gaps = []
    if unparsed:
        gaps.append("%d JIL lines not interpreted" % unparsed)
    if unevaluated:
        gaps.append("%d conditions use global variables or lookback, which are not evaluated" % unevaluated)
    return {"jobs": jobs, "gaps": gaps}
