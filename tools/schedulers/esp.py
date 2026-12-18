"""ESP Workload Automation (Broadcom, formerly Cybermation ESP): application definitions."""
import re

from schedulers._common import is_comment, job

ID = "esp"
NAME = "ESP"
KIND = "scheduler_esp"
PRIORITY = 20
SUPPORT = "partial"
NOTE = ("APPL/JOB...ENDJOB blocks: jobs, MEMBER, RELEASE (successors), AFTER (predecessors) and RUN/DELAYSUB "
        "schedule statements; IF/DO logic, symbolic variables, resources and calendars are counted, not interpreted")
SNIFF = re.compile(r"^\s*APPL\s+[A-Z0-9#@$]+[\s\S]*^\s*ENDJOB\b", re.M)
JCL_MARKERS = [(re.compile(r"%ESP[A-Z]+\b"), "ESP built-in symbolic variable")]
_SCHEDULE = {"RUN", "NORUN", "DELAYSUB", "EARLYSUB", "LATESUB", "DUEOUT", "ABANDON", "SCHEDULE"}
_RECOGNISED = {"JCLLIB", "TEMPLIB", "COPYJCL", "OPTIONS", "SUBAPPL", "NOTIFY", "SEND", "TAG", "PREREQ", "POSTREQ",
               "RESOURCE", "CCCHK", "ESP", "DOCLIB", "ENDJOB", "ENDTEMPL", "INVOKE"}


def _statements(lines):
    cur = None
    for n, raw in enumerate(lines, 1):
        s = raw.rstrip("\r\n")[:72].strip()
        if is_comment(s):
            continue
        if cur is not None:
            cur["text"] += " " + s.rstrip("-+").strip()
        else:
            cur = {"text": s.rstrip("-+").strip(), "line": n}
        if not s.endswith(("-", "+")):
            yield cur
            cur = None
    if cur:
        yield cur


def parse(lines, rel):
    jobs, appl, cur, unparsed, ignored = [], None, None, 0, {}
    for st in _statements(lines):
        verb, _, rest = st["text"].upper().partition(" ")
        rest = rest.strip()
        names = [x for x in re.findall(r"[A-Z0-9#@$][A-Z0-9#@$.]*", rest) if x not in ("ADD", "DROP", "TO")]
        if verb == "APPL":
            appl = names[0] if names else None
        elif verb == "JOB" and names:
            cur = job(rel, st["line"], names[0].split(".")[0], ID, application=appl)
            if re.search(r"\b(LINK|TASK)\b", rest):
                cur["task"] = True
            jobs.append(cur)
        elif verb == "ENDJOB":
            cur = None
        elif cur is not None and verb == "MEMBER" and names:
            cur["member"] = names[0]
        elif cur is not None and verb == "RELEASE":
            cur["triggers"] += [{"job": x.split(".")[0], "line": st["line"]} for x in names]
        elif cur is not None and verb == "AFTER":
            cur["predecessors"] += [{"job": x.split(".")[0], "line": st["line"]} for x in names]
        elif cur is not None and verb in _SCHEDULE:
            cur["schedule"] = cur["schedule"] or {"statements": []}
            cur["schedule"]["statements"].append(st["text"][:120])
        elif verb in _RECOGNISED or verb in ("IF", "DO", "ENDDO", "ELSE", "THEN"):
            ignored[verb] = ignored.get(verb, 0) + 1
        else:
            unparsed += 1
    gaps = []
    if unparsed:
        gaps.append("%d ESP statements not interpreted" % unparsed)
    noted = {k: v for k, v in ignored.items() if k not in ("ENDJOB", "JCLLIB", "TEMPLIB")}
    if noted:
        gaps.append("statements recognised but not interpreted: %s" %
                    ", ".join("%s x%d" % kv for kv in sorted(noted.items())))
    return {"jobs": jobs, "gaps": gaps}
