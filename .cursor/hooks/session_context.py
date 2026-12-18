#!/usr/bin/env python3
"""sessionStart: inject the modernization context and pipeline state into every new conversation."""
import json
import os
from _common import emit, load_config, project_root, read_input

read_input()
cfg = load_config()
root = project_root()
state_path = os.path.join(root, cfg["paths"]["artifacts"], ".runner-state.json")
state, scopes = {}, {}
if os.path.exists(state_path):
    try:
        raw = json.load(open(state_path))
        state, scopes = raw.get("phases", {}), raw.get("scopes", {}) if raw.get("schema") == "runner-state/v2" else {}
    except Exception:
        state, scopes = {}, {}
t = cfg.get("target", {})


def appr(r):
    if not r.get("approved_by"):
        return ""
    return f" (approved by {r['approved_by']}" + (f", delegate key, delegated by {r['delegated_by']}" if r.get("delegated_by") else "") + ")"


lines = [
    "Mainframe modernization workspace. Entry skill: mainframe-modernization.",
    f"Legacy (read-only): {cfg['paths']['legacy']}/  Golden outputs (read-only): {cfg.get('parity', {}).get('goldenPath', 'golden')}  "
    f"Artifacts: {cfg['paths']['artifacts']}/  Java: {cfg['paths']['migrated']}/",
    f"Target: {t.get('language', 'Java 21')}, {t.get('framework', 'Spring Boot 3')} (configurable), {t.get('database', 'PostgreSQL')}, "
    f"parity gate {cfg.get('parity', {}).get('thresholdPct', 95)}% of cases byte-for-byte.",
    "Decimals: platform.cobol Money/PicNumber and NUMERIC(p,s); the build and hooks block floating point and warning suppressions. "
    "Copy a reference slice. Preserve legacy behaviour; flag defects, don't fix them.",
    "Every approved business rule (BR-<PROGRAM>-<NNN>) must appear in main code and in a test.",
]
manifest_path = os.path.join(root, ".cursor", "modernization-kit-manifest.json")
if os.path.exists(manifest_path):
    try:
        links = [e["path"] for e in json.load(open(manifest_path)).get("entries", []) if e.get("type") == "symlink"]
    except Exception:
        links = []
    broken = [p for p in links if not os.path.isdir(os.path.join(root, p))]
    if broken:
        lines.append(f"Kit setup needed on this machine: {', '.join(p + '/' for p in broken)} missing or broken (per-machine "
                     "symlinks to the kit). Run `bash .cursor/modernization-kit/setup.sh` before using the kit's tools; "
                     "if it reports the kit is not found, follow its NEEDS YOUR INPUT steps.")
runner = "runner/modernize.mjs"
if not os.path.exists(os.path.join(root, runner)):
    kit = os.environ.get("MODERNIZATION_KIT")
    if not kit:
        try:
            kit = json.load(open(manifest_path)).get("kit_location")
        except Exception:
            kit = None
    runner = os.path.join(kit, "runner", "modernize.mjs") if kit else "<kit>/runner/modernize.mjs"
lines.append(f"Phases go through the runner even in the IDE: `node {runner} run <phase> --runtime ide` (tools + phase prompt), "
             f"do the work, then `node {runner} gate <phase>` records pass/fail. Never run `approve`: a named human does.")
if state:
    lines.append("Pipeline state: " + "; ".join(f"{k}={v.get('status')}" + appr(v)
                                              for k, v in sorted(state.items())))
else:
    lines.append(f"Pipeline state: no phases run yet. Start with phase 0 (node {runner} plan).")
if scopes:
    lines.append(f"Phases 3-8 run per scope: add --scope <id> to run, gate and approve (node {runner} status shows every scope).")
for sid, s in sorted(scopes.items()):
    d = s.get("definition", {})
    parts = ([f"definition={d.get('status')}" + appr(d)] if d else []) + \
        [f"{k}={v.get('status')}" + appr(v) for k, v in sorted(s.get("phases", {}).items())]
    lines.append(f"Scope {sid}: " + ("; ".join(parts) or "not started"))
emit({"additional_context": "\n".join(lines)})
