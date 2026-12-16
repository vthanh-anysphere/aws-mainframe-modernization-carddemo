#!/usr/bin/env python3
"""preToolUse (Write|Delete) and beforeShellExecution: block writes to the legacy tree and golden outputs.

The legacy source is the specification and the golden outputs are the answer key;
an agent that edits either can make any migration "pass". Reads are always allowed.
Golden capture is allowed only through the configured parity.goldenCommand.
This is a guardrail against agent mistakes, not a sandbox: pair it with file permissions
or a read-only mount for the legacy tree when that matters.
"""
import os
import re
import shlex
import sys
from _common import emit, load_config, project_root, protected_dirs, read_input

data = read_input()
cfg = load_config()
prot = protected_dirs(cfg)
root = project_root()
MSG = ("{what} is read-only in this workspace: the legacy source is the specification and golden outputs are the answer key. "
       "Change the migrated code instead. If the legacy tree genuinely needs a change, a human does it outside the agent.")


def inside(path):
    if not path:
        return False
    p = os.path.normpath(path if os.path.isabs(path) else os.path.join(data.get("cwd") or root, path))
    return any(p == d or p.startswith(d + os.sep) for d in prot)


def contains_protected(path):
    """True when path is a protected path or an ancestor of one (rm -rf golden, mv legacy old)."""
    if not path:
        return False
    p = os.path.normpath(path if os.path.isabs(path) else os.path.join(data.get("cwd") or root, path))
    return any(d == p or d.startswith(p.rstrip(os.sep) + os.sep) for d in prot)


if "--shell" in sys.argv:
    cmd = data.get("command", "")
    golden_cmd = cfg.get("parity", {}).get("goldenCommand")
    if golden_cmd and cmd.strip() == golden_cmd.strip():
        emit({"permission": "allow"})
    # Removing or moving a protected path or any of its ancestors
    for seg in re.split(r"[;&|]+", cmd):
        try:
            words = shlex.split(seg)
        except ValueError:
            words = seg.split()
        while words and ("=" in words[0] or words[0] in ("sudo", "env", "command")):
            words = words[1:]
        if words and os.path.basename(words[0]) in ("rm", "rmdir", "mv", "unlink", "shred"):
            for w in words[1:]:
                if not w.startswith("-") and contains_protected(w):
                    emit({"permission": "deny", "user_message": f"Blocked removing or moving {w}",
                          "agent_message": MSG.format(what=w) + " Removing or moving a directory that contains it is blocked too."})
    rels = [os.path.relpath(d, root) for d in prot]
    writes = r"(>>?|\btee\b|\brm\b|\bmv\b|\bcp\b[^|;&]*\s|\bsed\s+-i|\btruncate\b|\bchmod\b|\bgit\s+(checkout|restore|rm)\b)"
    for rel in rels:
        if re.search(writes + r"[^|;&]*(\s|=|/|^)" + re.escape(rel) + r"(/|\s|$)", cmd):
            # cp FROM the protected dir is fine; only a protected path as the last argument is a write
            m = re.search(r"\bcp\b.*\s(\S+)\s*$", cmd)
            if m and not inside(m.group(1)) and not re.search(r"(>>?|\brm\b|\bmv\b|sed\s+-i|tee)", cmd):
                continue
            emit({"permission": "deny", "user_message": f"Blocked a shell write to {rel}",
                  "agent_message": MSG.format(what=rel)})
    emit({"permission": "allow"})

ti = data.get("tool_input") or {}
path = ti.get("file_path") or ti.get("path") or ti.get("target_file") or ti.get("filePath")
if inside(path) or (data.get("tool_name") == "Delete" and contains_protected(path)):
    emit({"permission": "deny", "user_message": f"Blocked {data.get('tool_name', 'write')} to {os.path.relpath(path, root) if os.path.isabs(path) else path}",
          "agent_message": MSG.format(what=path)})
emit({"permission": "allow"})
