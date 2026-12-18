#!/usr/bin/env python3
"""postToolUse (Shell): when a parity run fails, steer the agent to triage instead of guessing.

Adapted from the post-verify triage hook in the internal COBOL-to-Java demo (see NOTICE.md).
Silent on success and on unrelated commands.
"""
import json
from _common import emit, read_input

data = read_input()
cmd = (data.get("tool_input") or {}).get("command", "") or data.get("command", "")
if not any(k in cmd for k in ("parity.py", "verify-migration", "run-migrated")):
    emit({})
out = data.get("tool_output")
exit_code, text = None, ""
if isinstance(out, str):
    try:
        o = json.loads(out)
        exit_code = o.get("exitCode", o.get("exit_code"))
        text = "\n".join(filter(None, [o.get("stdout"), o.get("stderr")]))
    except Exception:
        text = out
elif isinstance(out, dict):
    exit_code = out.get("exitCode", out.get("exit_code"))
    text = "\n".join(filter(None, [out.get("stdout"), out.get("stderr")]))
text = text or data.get("output", "")
if exit_code == 0 or "MEETS THRESHOLD" in text or "MIGRATION VERIFIED" in text:
    emit({})
if exit_code is None and not text:
    emit({})
lines = text.splitlines()
start = next((i for i, l in enumerate(lines) if l.startswith("@@")), None)
excerpt = "\n".join(lines[start:start + 12]) if start is not None else "\n".join([l for l in lines if l.strip()][-10:])
emit({"additional_context":
      "Parity check did not pass. Before editing Java:\n"
      "1. Use the equivalence-diff-triage skill; hand the first divergence to the equivalence-debugger subagent.\n"
      "2. Fix the smallest thing in the migrated code only. Legacy, golden and parity config are the answer key.\n"
      "3. Re-run and re-count.\n\nFirst divergence / last output:\n" + excerpt})
