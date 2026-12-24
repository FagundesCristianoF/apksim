#!/bin/bash
# `key BACK` (a key event, as an adb keyevent 4 sends it) closes a place's page in the test app, which takes Back
# through predictive back (BackHandler). Before the fix the key bypassed the app's callback and did nothing.
#   scripts/key-back-check.sh APK [PORT]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APK="$1" PORT="${2:-7490}"
drive() { python3 "$ROOT/scripts/drive.py" "$PORT" "$@"; }
cleanup() { drive quit >/dev/null 2>&1 || true; }
trap cleanup EXIT

LOG="$(mktemp -d)/apksim.log"
"$ROOT/apksim" --headless --control "$PORT" "$APK" >"$LOG" 2>&1 &
for _ in $(seq 1 120); do drive nodes 2>/dev/null | grep -q 'Where to next' && break; sleep 0.5; done
drive nodes | grep -q 'Where to next' || { echo "the home screen did not come up" >&2; exit 1; }

drive 'tap-text Open Item 1' 'wait 1200' >/dev/null
drive nodes | grep -q 'text="Lisbon"' || { echo "Open Item 1 did not open the place's page" >&2; exit 1; }
drive 'key BACK' 'wait 1200' >/dev/null
if drive nodes | grep -q 'text="Lisbon"'; then
  echo "key BACK did not close the place's page (the app's predictive-back callback did not see it)" >&2
  exit 1
fi
drive nodes | grep -q 'Where to next' || { echo "key BACK left neither the page nor the home screen" >&2; exit 1; }
echo "key BACK closes the place's page: ok"
