"""Shared helpers for the modernization hooks. Stdlib only."""
import json
import os
import sys


def read_input():
    try:
        raw = sys.stdin.read()
        return json.loads(raw) if raw.strip() else {}
    except Exception:
        return {}


def emit(obj):
    sys.stdout.write(json.dumps(obj))
    sys.stdout.flush()
    sys.exit(0)


def project_root():
    # Hooks run with the project root as cwd; fall back to the env Cursor sets.
    return os.environ.get("CURSOR_PROJECT_DIR") or os.getcwd()


def load_config():
    p = os.path.join(project_root(), "modernize.config.json")
    if not os.path.exists(p):
        return {"paths": {"legacy": "legacy", "artifacts": "modernization", "migrated": "migrated"},
                "parity": {"goldenPath": "golden", "thresholdPct": 95}}
    try:
        return json.load(open(p))
    except Exception:
        return {"paths": {"legacy": "legacy", "artifacts": "modernization", "migrated": "migrated"},
                "parity": {"goldenPath": "golden", "thresholdPct": 95}}


def protected_dirs(cfg):
    root = project_root()
    dirs = [cfg["paths"]["legacy"], cfg.get("parity", {}).get("goldenPath", "golden")]
    return [os.path.normpath(os.path.join(root, d)) for d in dirs if d]
