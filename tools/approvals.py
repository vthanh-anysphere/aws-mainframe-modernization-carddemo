#!/usr/bin/env python3
"""Verify the signed phase approvals in <artifacts>/.runner-state.json against the approver registry.

runner/modernize.mjs signs every approval with the approver's Ed25519 key (see runner/approvals.mjs); this module
checks those signatures with Python 3 stdlib only, so the progress page and CI agree with the runner without Node.
An approval counts only when its signature verifies with a key listed in the registry (approvers.json, or
approval.registry in the config), read from approval.trustRef (or --trust-ref) when set, and the registry entry may
approve that phase. Checking that the covered outputs are unchanged is the runner's job (`verify-approvals`).

Usage:  python3 tools/approvals.py verify --config modernize.config.json [--trust-ref origin/main] [--json out.json]
Exit codes: 0 every recorded approval verifies, 1 at least one does not, 2 usage error.
"""
import argparse
import base64
import hashlib
import json
import os
import subprocess
import sys

PAYLOAD_SCHEMA = "modernize-approval/v1"
REGISTRY_SCHEMA = "modernize-approvers/v1"
DEFINITION = "scope"

# Ed25519 verification (RFC 8032, section 5.1.7), pure Python.
_P = 2 ** 255 - 19
_L = 2 ** 252 + 27742317777372353535851937790883648493
_D = -121665 * pow(121666, _P - 2, _P) % _P
_I = pow(2, (_P - 1) // 4, _P)


def _recover_x(y, sign):
    if y >= _P:
        return None
    x2 = (y * y - 1) * pow(_D * y * y + 1, _P - 2, _P) % _P
    if x2 == 0:
        return None if sign else 0
    x = pow(x2, (_P + 3) // 8, _P)
    if (x * x - x2) % _P:
        x = x * _I % _P
    if (x * x - x2) % _P:
        return None
    return _P - x if (x & 1) != sign else x


_GY = 4 * pow(5, _P - 2, _P) % _P
_GX = _recover_x(_GY, 0)
_G = (_GX, _GY, 1, _GX * _GY % _P)


def _add(a, b):
    A = (a[1] - a[0]) * (b[1] - b[0]) % _P
    B = (a[1] + a[0]) * (b[1] + b[0]) % _P
    C = 2 * a[3] * b[3] * _D % _P
    D = 2 * a[2] * b[2] % _P
    E, F, G, H = B - A, D - C, D + C, B + A
    return (E * F % _P, G * H % _P, F * G % _P, E * H % _P)


def _mul(s, pt):
    q = (0, 1, 1, 0)
    while s:
        if s & 1:
            q = _add(q, pt)
        pt = _add(pt, pt)
        s >>= 1
    return q


def _decompress(b):
    if len(b) != 32:
        return None
    y = int.from_bytes(b, "little")
    sign, y = y >> 255, y & ((1 << 255) - 1)
    x = _recover_x(y, sign)
    return None if x is None else (x, y, 1, x * y % _P)


def ed25519_verify(public, message, signature):
    if len(public) != 32 or len(signature) != 64:
        return False
    a, r = _decompress(public), _decompress(signature[:32])
    s = int.from_bytes(signature[32:], "little")
    if a is None or r is None or s >= _L:
        return False
    h = int.from_bytes(hashlib.sha512(signature[:32] + public + message).digest(), "little") % _L
    lhs, rhs = _mul(s, _G), _add(r, _mul(h, a))
    return (lhs[0] * rhs[2] - rhs[0] * lhs[2]) % _P == 0 and (lhs[1] * rhs[2] - rhs[1] * lhs[2]) % _P == 0


def _b64u(s):
    return base64.urlsafe_b64decode(s + "=" * (-len(s) % 4))


def fingerprint(raw):
    return hashlib.sha256(raw).hexdigest()[:16]


def canonical(obj):
    """Sorted keys, no whitespace, string values: the bytes runner/approvals.mjs signs."""
    return "{%s}" % ",".join("%s:%s" % (json.dumps(k, ensure_ascii=False), json.dumps(obj[k] if obj[k] is not None else "", ensure_ascii=False))
                             for k in sorted(obj))


def payload(rec, project, kind, phase, scope):
    return canonical({
        "schema": PAYLOAD_SCHEMA, "project": project or "", "kind": kind, "phase": phase, "scope": scope or "",
        "covers": (rec.get("closure_hash") if kind == DEFINITION else rec.get("outputs_hash")) or "",
        "approved_by": rec.get("approved_by") or "", "approved_at": rec.get("approved_at") or "", "note": rec.get("note") or "",
        "delegated_by": rec.get("delegated_by") or "", "forced": "true" if rec.get("forced") else "false",
    }).encode("utf-8")


def load_registry(root, cfg, trust_ref=None):
    """{'entries', 'source', 'ref', 'error'} for the approver registry, from the working tree or a git ref."""
    rel = (cfg.get("approval") or {}).get("registry") or "approvers.json"
    ref = trust_ref if trust_ref is not None else (cfg.get("approval") or {}).get("trustRef")
    if ref:
        source = "%s at %s" % (rel, ref)
        r = subprocess.run(["git", "-C", root, "show", "%s:./%s" % (ref, rel)], capture_output=True, text=True)
        if r.returncode:
            return {"entries": [], "source": source, "ref": ref, "error": "cannot read %s at git ref %s: %s" % (rel, ref, (r.stderr.strip().splitlines() or [""])[0])}
        text = r.stdout
    else:
        source = "%s (working tree)" % rel
        p = os.path.join(root, rel)
        if not os.path.isfile(p):
            return {"entries": [], "source": source, "ref": None, "error": "no approver registry: %s does not exist" % rel}
        with open(p, encoding="utf-8") as f:
            text = f.read()
    try:
        doc = json.loads(text)
    except ValueError as e:
        return {"entries": [], "source": source, "ref": ref, "error": "%s is not valid JSON (%s)" % (source, e)}
    entries = [a for a in doc.get("approvers") or [] if isinstance(a, dict) and str(a.get("key", "")).startswith("ed25519:") and a.get("name")]
    err = None if doc.get("schema") == REGISTRY_SCHEMA else "%s: schema must be %s" % (source, REGISTRY_SCHEMA)
    return {"entries": entries, "source": source, "ref": ref, "error": err}


def problem(rec, reg, project, kind, phase, scope):
    """None when rec is an approval that verifies for this phase and scope, else the reason it does not count."""
    if not rec or not rec.get("approved_by"):
        return "not approved"
    sig = rec.get("signature") or {}
    if not sig.get("value") or not sig.get("key"):
        return "unsigned (recorded without an approver key, or edited by hand)"
    if reg.get("error"):
        return reg["error"]
    entry, raw = None, b""
    for a in reg["entries"]:
        try:
            k = _b64u(a["key"][8:])
        except ValueError:
            continue
        if fingerprint(k) == sig["key"]:
            entry, raw = a, k
            break
    if entry is None:
        return "key %s is not in %s" % (sig["key"], reg["source"])
    if entry["name"] != rec["approved_by"]:
        return "key %s belongs to %s, not %s" % (sig["key"], entry["name"], rec["approved_by"])
    if entry.get("phases") and phase not in entry["phases"]:
        return "%s may approve only %s (%s)" % (entry["name"], ", ".join(entry["phases"]), reg["source"])
    if (entry.get("delegated_by") or "") != (rec.get("delegated_by") or ""):
        return "delegation does not match %s" % reg["source"]
    try:
        ok = ed25519_verify(raw, payload(rec, project, kind, phase, scope), _b64u(sig["value"]))
    except ValueError:
        ok = False
    return None if ok else "signature does not match the record (phase, scope, outputs, approver, time or note changed after signing)"


def recorded(state_doc):
    """(label, record, kind, phase, scope) for every approval in a runner state document."""
    out, v2 = [], state_doc.get("schema") == "runner-state/v2"
    for pid, rec in sorted((state_doc.get("phases") or {}).items()):
        if rec.get("approved_by"):
            out.append((pid, rec, "phase", pid, ""))
    for sid, sc in sorted((state_doc.get("scopes") or {}).items()):
        d = sc.get("definition") or {}
        if d.get("approved_by"):
            out.append(("scope %s definition" % sid, d, DEFINITION, DEFINITION, sid))
        for pid, rec in sorted((sc.get("phases") or {}).items()):
            if rec.get("approved_by"):
                out.append(("%s (scope %s)" % (pid, sid) if v2 else pid, rec, "phase", pid, sid))
    return out


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    v = sub.add_parser("verify")
    v.add_argument("--config", default="modernize.config.json")
    v.add_argument("--trust-ref", help="read the registry from this git ref (overrides approval.trustRef)")
    v.add_argument("--json")
    a = ap.parse_args(argv)
    if not os.path.isfile(a.config):
        print("config not found: %s" % a.config, file=sys.stderr)
        return 2
    with open(a.config, encoding="utf-8") as f:
        cfg = json.load(f)
    root = os.path.dirname(os.path.abspath(a.config))
    sp = os.path.join(root, (cfg.get("paths") or {}).get("artifacts", "modernization"), ".runner-state.json")
    state = {}
    if os.path.isfile(sp):
        with open(sp, encoding="utf-8") as f:
            state = json.load(f)
    reg = load_registry(root, cfg, a.trust_ref)
    rows = [{"approval": lbl, "approved_by": rec["approved_by"], "problem": problem(rec, reg, cfg.get("project"), kind, ph, sc)}
            for lbl, rec, kind, ph, sc in recorded(state)]
    print("Approver registry: %s%s" % (reg["source"], " - " + reg["error"] if reg["error"] else ", %d key(s)" % len(reg["entries"])))
    for r in rows:
        print("  %s  %-34s %s%s" % ("FAIL" if r["problem"] else "ok  ", r["approval"], r["approved_by"], " - " + r["problem"] if r["problem"] else ""))
    bad = sum(1 for r in rows if r["problem"])
    print("%d approval(s), %d that do not count" % (len(rows), bad))
    if a.json:
        with open(a.json, "w", encoding="utf-8") as f:
            json.dump({"registry": reg["source"], "error": reg["error"], "approvals": rows}, f, indent=2)
            f.write("\n")
    return 1 if bad or reg["error"] else 0


if __name__ == "__main__":
    sys.exit(main())
