#!/usr/bin/env python3
"""preToolUse (Write|Delete) and beforeShellExecution: block writes to the legacy tree and golden outputs,
and keep phase approvals human.

The legacy source is the specification and the golden outputs are the answer key;
an agent that edits either can make any migration "pass". Reads are always allowed.
Golden capture is allowed only through the configured parity.goldenCommand.
The runner's state file records gate results and human approvals. Agents record gate
results only through `modernize.mjs run <phase> --runtime ide` and `modernize.mjs gate <phase>`;
`modernize.mjs approve` without an explicit delegate key (--key/--key-env), `modernize.mjs approver init`, the kit's
test signing helper, direct edits of .runner-state.json (including inline interpreter code) and writes to the
approver registry (approvers.json) are denied; `approver revoke` only removes trust and is allowed. A runner path
held in a shell variable counts as the runner. The hook is a convenience layer: approvals count only when they
are signed with a registered approver key, which the runner and tools/approvals.py verify on every read.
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
APPROVE_MSG = ("Phase approvals are recorded only by the named human approver, with their own key. Agents never run "
               "`modernize.mjs approve` with a personal key and never create keys (`approver init`). Record the gate with "
               "`modernize.mjs gate <phase>` and tell the user who needs to approve. Only when that human has delegated the approval "
               "and handed you a delegate key, approve with `approve <phase> --key <that key>` (or `--key-env <VAR>`); "
               "`approver revoke` retires a key you were given.")
REGISTRY = os.path.basename((cfg.get("approval") or {}).get("registry") or "approvers.json")
REGISTRY_MSG = (f"{REGISTRY} lists the approvers' public keys. Each approver adds their own key in their own terminal with "
                "`modernize.mjs approver init`, and the change goes through a reviewed pull request. Agents never edit it.")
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


WRAPPERS = ("sudo", "env", "command", "exec", "time", "nohup", "nice", "setsid", "doas")
TAKES_VALUE = ("-u", "--unset", "-C", "--chdir", "-S", "--split-string", "-n", "--adjustment", "-g", "--group")


def program(words):
    """Drop leading VAR=value assignments and wrappers such as sudo or env, with their options (env -u NAME ...)."""
    while words and (re.match(r"^\w+=", words[0]) or os.path.basename(words[0]) in WRAPPERS):
        words = words[1:]
        while words and words[0].startswith("-"):
            words = words[2:] if words[0] in TAKES_VALUE else words[1:]
    return words


def is_state(word):
    return os.path.basename(word) in (STATE, REGISTRY)


def deny_state(word=STATE):
    name = os.path.basename(word)
    emit({"permission": "deny", "user_message": f"Blocked a shell write to {name}", "agent_message": REGISTRY_MSG if name == REGISTRY else STATE_MSG})


INTERPRETERS = ("python", "python3", "node", "perl", "ruby", "bash", "sh", "zsh", "deno", "bun")
SIGN_HELPERS = ("sign_state.mjs",)


def substitute(words, env):
    """Expand $NAME and ${NAME} from assignments made earlier in the same command line (M=.../modernize.mjs; node $M ...)."""
    return [re.sub(r"\$\{?(\w+)\}?", lambda m: env.get(m.group(1), m.group(0)), w) for w in words]


if "--shell" in sys.argv:
    cmd = data.get("command", "")
    if re.search(r"(^|[\s;&|(/])(%s)[\d.]*\b" % "|".join(INTERPRETERS), cmd) and (STATE in cmd or REGISTRY in cmd) \
            and re.search(r"write|dump|truncate|unlink|rename|replace|open\([^)]*['\"][wax+]", cmd):
        deny_state(STATE if STATE in cmd else REGISTRY)
    env = {}
    for words in segments(cmd):
        for w in words:
            m = re.match(r"^(\w+)=(.*)$", w)
            if m:
                env[m.group(1)] = m.group(2)
        words = substitute(words, env)
        for t, nxt in zip(words, words[1:]):
            if set(t) <= set("<>") and ">" in t and is_state(nxt):
                deny_state(nxt)
        words = program(words)
        if not words:
            continue
        prog, args = os.path.basename(words[0]), [w for w in words[1:] if not w.startswith("-")]
        if any(os.path.basename(w) in SIGN_HELPERS for w in words):
            emit({"permission": "deny", "user_message": "Blocked the kit's test signing helper",
                  "agent_message": "tests/sign_state.mjs mints approver keys for the kit's own test fixtures. It never runs in a project. " + APPROVE_MSG})
        if prog in ("node", "npx", "bun") and args:
            prog, args = os.path.basename(args[0]), args[1:]
        runner = prog in ("modernize", "modernize.mjs") or "$" in prog or "`" in prog
        if runner and args[:2] == ["approver", "revoke"]:
            continue
        if runner and args[:1] == ["approve"] and any(w in ("--key", "--key-env") or w.startswith(("--key=", "--key-env=")) for w in words):
            continue
        if runner and args[:1] in (["approve"], ["approver"]):
            emit({"permission": "deny", "user_message": "Blocked an agent from recording a phase approval or creating an approver key",
                  "agent_message": APPROVE_MSG})
        hit = next((a for a in args if is_state(a)), None)
        if prog in ("rm", "mv", "tee", "truncate", "unlink", "shred", "chmod", "ln") and hit \
                or prog in ("cp", "install", "rsync") and args and is_state(args[-1]) \
                or prog == "sed" and any(w.startswith("-i") or w == "--in-place" for w in words) and hit \
                or prog == "git" and args[:1] in (["checkout"], ["restore"], ["rm"]) and hit:
            deny_state(hit or args[-1])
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
if path and os.path.basename(path) == REGISTRY:
    emit({"permission": "deny", "user_message": f"Blocked {data.get('tool_name', 'write')} to {REGISTRY}", "agent_message": REGISTRY_MSG})
if inside(path) or (data.get("tool_name") == "Delete" and contains_protected(path)):
    emit({"permission": "deny", "user_message": f"Blocked {data.get('tool_name', 'write')} to {os.path.relpath(path, root) if os.path.isabs(path) else path}",
          "agent_message": MSG.format(what=path)})
emit({"permission": "allow"})
