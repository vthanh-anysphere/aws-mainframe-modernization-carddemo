"""IBM Workload Scheduler (distributed, formerly Tivoli Workload Scheduler): composer job stream definitions."""
import re

from schedulers._common import is_comment, job

ID = "iws-distributed"
NAME = "IWS distributed (composer)"
KIND = "scheduler_iws_distributed"
PRIORITY = 20
SUPPORT = "partial"
NOTE = ("composer SCHEDULE blocks: job streams, their jobs, FOLLOWS dependencies and ON/AT run cycles kept as "
        "text; job definitions (SCRIPTNAME/DOCOMMAND), resources and prompts are not interpreted")
SNIFF = re.compile(r"^\s*SCHEDULE\s+[A-Z0-9_@$-]+#[A-Z0-9_#@$.-]+", re.M)
_STREAM_KW = re.compile(r"^(ON|AT|EXCEPT|EVERY|UNTIL|CARRYFORWARD|PRIORITY|LIMIT|DESCRIPTION|DRAFT|VALIDFROM|"
                        r"TIMEZONE|TZ|DEADLINE|NEEDS|OPENS|FREEDAYS|KEYSCHED|MATCHING|FOLLOWS|ONUNTIL|VARTABLE)\b")
_JOB_KW = re.compile(r"^(FOLLOWS|AT|PRIORITY|UNTIL|NEEDS|OPENS|CONFIRMED|EVERY|DEADLINE|PROMPT|KEYJOB|ONUNTIL|"
                     r"MAXDUR|MINDUR|NOP)\b")


def _targets(text):
    out = []
    for t in re.split(r"[,\s]+", text.strip()):
        if not t or t in ("PREVIOUS", "SAMEDAY", "RELATIVE", "FROM", "TO", "WITHIN"):
            continue
        out.append(t.split(".")[-1].split("#")[-1])
    return out


def parse(lines, rel):
    jobs, unparsed = [], 0
    stream, in_jobs, last, stream_info = None, False, None, None
    for n, raw in enumerate(lines, 1):
        s = raw.rstrip("\r\n").strip()
        if is_comment(s):
            continue
        up = s.upper()
        m = re.match(r"^SCHEDULE\s+(\S+)", up)
        if m:
            stream = m.group(1).split("#")[-1]
            stream_info = {"job_stream": stream, "run": [], "follows": []}
            in_jobs, last = False, None
            continue
        if up == ":":
            in_jobs = True
            continue
        if up == "END":
            stream, in_jobs, last = None, False, None
            continue
        if stream is None:
            unparsed += 1
            continue
        if not in_jobs:
            km = _STREAM_KW.match(up)
            if not km:
                unparsed += 1
            elif km.group(1) == "FOLLOWS":
                stream_info["follows"] += _targets(up[len("FOLLOWS"):])
            elif km.group(1) in ("ON", "AT", "EXCEPT", "EVERY", "UNTIL", "OPENS", "DEADLINE"):
                stream_info["run"].append(s[:120])
            continue
        if not _JOB_KW.match(up):
            tok, _, rest = up.partition(" ")
            last = job(rel, n, tok.split("#")[-1], ID, application=stream, schedule=stream_info)
            jobs.append(last)
            up = rest.strip()
        if last is None:
            unparsed += 1
            continue
        fm = re.search(r"\bFOLLOWS\s+(.+?)(?=\s+(?:AT|PRIORITY|UNTIL|NEEDS|OPENS|CONFIRMED|EVERY|DEADLINE)\b|$)", up)
        if fm:
            for t in _targets(fm.group(1)):
                last["predecessors"].append({"job": t, "line": n})
    return {"jobs": jobs, "gaps": ["%d lines outside a SCHEDULE block not interpreted" % unparsed] if unparsed else []}
