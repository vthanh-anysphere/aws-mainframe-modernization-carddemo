#!/usr/bin/env python3
"""sessionStart: inject the modernization context and pipeline state into every new conversation."""
import json
import os
from _common import emit, load_config, project_root, read_input

read_input()
cfg = load_config()
root = project_root()
state_path = os.path.join(root, cfg["paths"]["artifacts"], ".runner-state.json")
state = {}
if os.path.exists(state_path):
    try:
        state = json.load(open(state_path)).get("phases", {})
    except Exception:
        state = {}
t = cfg.get("target", {})
lines = [
    "Mainframe modernization workspace. Entry skill: mainframe-modernization.",
    f"Legacy (read-only): {cfg['paths']['legacy']}/  Golden outputs (read-only): {cfg.get('parity', {}).get('goldenPath', 'golden')}  "
    f"Artifacts: {cfg['paths']['artifacts']}/  Java: {cfg['paths']['migrated']}/",
    f"Target: {t.get('language', 'Java 21')}, {t.get('framework', 'Spring Boot 3')} (configurable), {t.get('database', 'PostgreSQL')}, "
    f"parity gate {cfg.get('parity', {}).get('thresholdPct', 95)}% of cases byte-for-byte.",
    "Money/decimals: BigDecimal and NUMERIC(p,s) only. Preserve legacy behaviour; flag defects, don't fix them.",
    "Every approved business rule (BR-<PROGRAM>-<NNN>) must appear in main code and in a test.",
]
if state:
    lines.append("Pipeline state: " + "; ".join(f"{k}={v.get('status')}" + (f" (approved by {v['approved_by']})" if v.get("approved_by") else "")
                                              for k, v in sorted(state.items())))
else:
    lines.append("Pipeline state: no phases run yet. Start with phase 0 (node runner/modernize.mjs plan).")
emit({"additional_context": "\n".join(lines)})
