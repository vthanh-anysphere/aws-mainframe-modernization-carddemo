"""IBM Workload Scheduler for z/OS (formerly OPC, now IBM Z Workload Scheduler): batch loader input."""
import re

from schedulers._common import is_comment, job, keyword_values

ID = "iws-zos"
NAME = "IWS for z/OS (OPC)"
KIND = "scheduler_iws_zos"
PRIORITY = 20
SUPPORT = "partial"
NOTE = ("batch loader statements: ADSTART applications, ADOP operations (job names), ADDEP predecessors inside and "
        "across applications, ADRUN/ADRULE run cycles kept as text; special resources, ETT and other statements "
        "are counted, not interpreted")
SNIFF = re.compile(r"^\s*AD(START|OP|DEP|RUN)\s+[A-Z]+\(", re.M)
JCL_MARKERS = [
    (re.compile(r"^//\*%OPC\s+(SCAN|SETVAR|BEGIN|END|SEARCH|TABLE|RECOVER|FETCH|SETFORM)\b"), "OPC JCL directive"),
    (re.compile(r"[&%?](OYMD1|OCDATE|OADID|OLYMD|OCYMD)\b"), "OPC supplied JCL variable"),
    (re.compile(r"\bPGM=EQQEVPGM\b"), "OPC event step (EQQEVPGM)"),
]
_VERB = re.compile(r"^(AD[A-Z]{1,6}|ACTION|OPTIONS)\b(.*)$", re.I)
_INTERPRETED = {"ADSTART", "ADOP", "ADDEP", "ADRUN", "ADRULE"}


def _statements(lines):
    cur = None
    for n, raw in enumerate(lines, 1):
        s = raw.rstrip("\r\n")[:72].strip()
        if is_comment(s):
            continue
        m = _VERB.match(s)
        if m:
            if cur:
                yield cur
            cur = {"verb": m.group(1).upper(), "text": m.group(2), "line": n}
        elif cur:
            cur["text"] += " " + s
        else:
            yield {"verb": None, "text": s, "line": n}
    if cur:
        yield cur


def _opno(v):
    return str(int(v)) if v and v.strip().isdigit() else (v or "").strip().upper()


def parse(lines, rel):
    jobs, ops, runs, pending = [], {}, {}, []
    app, last, unparsed, ignored = None, None, 0, {}
    for st in _statements(lines):
        v, kv = st["verb"], keyword_values(st["text"])
        if v == "ADSTART":
            app, last = kv.get("ADID", "").upper() or None, None
            runs.setdefault(app, [])
        elif v == "ADOP" and kv.get("JOBN"):
            last = job(rel, st["line"], kv["JOBN"], ID, application=app, operation=_opno(kv.get("OPNO")),
                       workstation=(kv.get("WSID") or "").upper() or None)
            jobs.append(last)
            ops[(app, last["operation"])] = last
        elif v == "ADDEP" and last is not None:
            pending.append((last, kv, st["line"]))
        elif v in ("ADRUN", "ADRULE"):
            runs.setdefault(app, []).append(re.sub(r"\s+", " ", st["text"]).strip()[:160])
        elif v in _INTERPRETED or v is None:
            unparsed += 1
        else:
            ignored[v] = ignored.get(v, 0) + 1
    for j, kv, n in pending:
        pre_app = (kv.get("PREADID") or "").upper() or j["application"]
        tgt = ops.get((pre_app, _opno(kv.get("PREOPNO"))))
        if tgt:
            j["predecessors"].append({"job": tgt["name"], "line": n})
        else:
            j["predecessors"].append({"job": "%s.%s" % (pre_app, _opno(kv.get("PREOPNO"))), "line": n,
                                      "external": True})
    for j in jobs:
        if runs.get(j["application"]):
            j["schedule"] = {"run_cycles": runs[j["application"]]}
    gaps = []
    if unparsed:
        gaps.append("%d batch loader statements not interpreted" % unparsed)
    if ignored:
        gaps.append("statements recognised but not interpreted: %s" %
                    ", ".join("%s x%d" % kv for kv in sorted(ignored.items())))
    return {"jobs": jobs, "gaps": gaps}
