#!/usr/bin/env python3
"""preToolUse (Write|Delete) and beforeShellExecution: block writes to the legacy tree and golden outputs,
and keep phase approvals human.

The legacy source is the specification and the golden outputs are the answer key;
an agent that edits either can make any migration "pass". Reads are always allowed.
Golden capture is allowed only through the configured parity.goldenCommand.
The runner's state file records gate results and human approvals. Agents record gate
results only through `modernize.mjs run <phase> --runtime ide` and `modernize.mjs gate <phase>`;
`modernize.mjs approve` and direct edits of .runner-state.json are denied, with --delegated-by too (in the IDE the
approver is at hand). Outside the IDE the runner itself refuses approve in an agent session unless --delegated-by
names the human who delegated it.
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
STATE = ".runner-state.json"
APPROVE_MSG = ("Phase approvals are recorded only by the named human approver, in their own terminal. Agents never run "
               "`modernize.mjs approve`. Record the gate with `modernize.mjs gate <phase>` and tell the user who needs to approve.")
STATE_MSG = (f"{STATE} is written only by runner/modernize.mjs. Record a gate result with `modernize.mjs gate <phase>`; "
             "approvals are recorded by a named human with `modernize.mjs approve`.")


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


def segments(cmd):
    """Simple commands as word lists: split on ; & | ( ) and newlines outside quotes, redirections kept as tokens."""
    try:
        lex = shlex.shlex(cmd, posix=True, punctuation_chars=";&|<>()\n")
        lex.whitespace = " \t\r"
        lex.whitespace_split = True
        toks = list(lex)
    except ValueError:
        toks = re.findall(r"[;&|()\n]+|[<>]+|[^\s;&|()<>]+", cmd)
    out, cur = [], []
    for t in toks:
        if t and set(t) <= set(";&|()\n"):
            out, cur = out + [cur] if cur else out, []
        else:
            cur.append(t)
    return out + [cur] if cur else out


def program(words):
    """Drop leading VAR=value assignments and wrappers such as sudo or env."""
    while words and (re.match(r"^\w+=", words[0]) or words[0] in ("sudo", "env", "command", "exec", "time", "nohup")):
        words = words[1:]
    return words


def is_state(word):
    return os.path.basename(word) == STATE


def deny_state():
    emit({"permission": "deny", "user_message": f"Blocked a shell write to {STATE}", "agent_message": STATE_MSG})


if "--shell" in sys.argv:
    cmd = data.get("command", "")
    for words in segments(cmd):
        if any(set(t) <= set("<>") and ">" in t and is_state(nxt) for t, nxt in zip(words, words[1:])):
            deny_state()
        words = program(words)
        if not words:
            continue
        prog, args = os.path.basename(words[0]), [w for w in words[1:] if not w.startswith("-")]
        if prog in ("node", "npx", "bun") and args:
            prog, args = os.path.basename(args[0]), args[1:]
        if prog in ("modernize", "modernize.mjs") and args[:1] == ["approve"]:
            emit({"permission": "deny", "user_message": "Blocked an agent from recording a phase approval",
                  "agent_message": APPROVE_MSG})
        if prog in ("rm", "mv", "tee", "truncate", "unlink", "shred", "chmod", "ln") and any(map(is_state, args)) \
                or prog in ("cp", "install", "rsync") and args and is_state(args[-1]) \
                or prog == "sed" and any(w.startswith("-i") or w == "--in-place" for w in words) and any(map(is_state, args)) \
                or prog == "git" and args[:1] in (["checkout"], ["restore"], ["rm"]) and any(map(is_state, args)):
            deny_state()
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
if path and os.path.basename(path) == STATE:
    emit({"permission": "deny", "user_message": f"Blocked {data.get('tool_name', 'write')} to {STATE}", "agent_message": STATE_MSG})
if inside(path) or (data.get("tool_name") == "Delete" and contains_protected(path)):
    emit({"permission": "deny", "user_message": f"Blocked {data.get('tool_name', 'write')} to {os.path.relpath(path, root) if os.path.isabs(path) else path}",
          "agent_message": MSG.format(what=path)})
emit({"permission": "allow"})
