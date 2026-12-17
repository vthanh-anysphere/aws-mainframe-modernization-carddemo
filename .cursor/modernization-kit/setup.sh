#!/usr/bin/env bash
# Per-machine setup for the mainframe modernization kit in this repository.
#
# Run it after cloning, on every new machine or cloud agent, and whenever tools/ or
# templates/ are missing or broken:
#
#   bash .cursor/modernization-kit/setup.sh [bootstrap options, e.g. --copy or --skip-smoke]
#
# It finds the kit and runs the kit's bin/bootstrap.sh against this repository, which
# creates or repairs the tools/ and templates/ symlinks to the kit (they are git-ignored:
# each machine makes its own), refreshes the kit's files and runs the offline preflight.
#
# Kit location: $MODERNIZATION_KIT when set, otherwise kit_location in
# .cursor/modernization-kit-manifest.json (relative to the repository root).
# Installed and replaced by the kit; do not edit.
set -euo pipefail

REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
MANIFEST="$REPO/.cursor/modernization-kit-manifest.json"

if [ -f "$REPO/bin/bootstrap.sh" ] && [ -f "$REPO/bin/install_kit.py" ] && [ ! -f "$MANIFEST" ]; then
  exec bash "$REPO/bin/bootstrap.sh" "$@"
fi

KIT="${MODERNIZATION_KIT:-}"
FROM="the MODERNIZATION_KIT environment variable"
if [ -z "$KIT" ]; then
  FROM="kit_location in .cursor/modernization-kit-manifest.json"
  LOC=""
  if [ -f "$MANIFEST" ] && command -v python3 >/dev/null 2>&1; then
    LOC="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get("kit_location") or "")' "$MANIFEST" 2>/dev/null || true)"
  fi
  case "$LOC" in
    "") KIT="" ;;
    /*) KIT="$LOC" ;;
    *) KIT="$REPO/$LOC" ;;
  esac
fi

if [ -z "$KIT" ] || [ ! -f "$KIT/bin/bootstrap.sh" ]; then
  [ -n "$KIT" ] && KIT="$(cd "$(dirname "$KIT")" 2>/dev/null && pwd)/$(basename "$KIT")" || true
  cat <<EOF
## [NEEDS YOUR INPUT] Modernization kit not found
  Expected the kit folder at: ${KIT:-(no location recorded)}
  (from $FROM)
  tools/ and templates/ in this repository are per-machine symlinks into the kit, so they
  cannot be created until the kit is there. Either:
    1. Put the kit at that path (clone or unzip it there), then rerun:
         bash .cursor/modernization-kit/setup.sh
    2. Or point at the kit wherever it is:
         MODERNIZATION_KIT=/path/to/cobol-modernization-package bash .cursor/modernization-kit/setup.sh
EOF
  command -v python3 >/dev/null 2>&1 || echo "  python3 is also required (the kit's tools and installer use it)."
  exit 1
fi

exec bash "$KIT/bin/bootstrap.sh" --target "$REPO" "$@"
