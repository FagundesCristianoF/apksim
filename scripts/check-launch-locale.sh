#!/bin/bash
# Checks that --locale, and the app's own locale (LocaleManager, kept in its data slot), are in effect before the app's
# Application.onCreate (testapks/locale-fixture): the app logs its default locale, its configuration's locale and a
# string read there, as a device gives them at startup. Runs --locale with a tag that has a country, one without, and
# -Dapksim.locale; then an app locale set by one launch (-Dlocalefixture.setLocale) that the next launch keeps the slot
# for, and that wins over --locale. Each launch ends by itself (the activity finishes).
#   scripts/check-launch-locale.sh                                                  the Mac (a built checkout)
#   APKSIM="docker run ... -v DIR:/work IMAGE" OUTDIR=DIR scripts/check-launch-locale.sh  the Linux image
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/testapks/locale-fixture"
OUT="${OUTDIR:-$(mktemp -d)}"
[[ -n "${OUTDIR:-}" ]] || trap 'rm -rf "$OUT"' EXIT
mkdir -p "$OUT"
cp "$SRC/locale-fixture.apk" "$OUT/"
fail=0
# A launch takes the data slot "default" unless its lock is held. The previous launch's JVM can still hold it for a moment
# after the launcher returns, and then this launch takes another slot (its own locale is not there): wait for the lock.
settle() {
  local lock="$ROOT/work/cache/data/dev.apksim.localefixture/default/.lock"
  [[ -n "${APKSIM:-}" ]] && return 0
  [[ -e "$lock" ]] || return 0  # a fresh checkout has no slot yet, so no launch holds one
  python3 -I - "$lock" <<'PY'
import fcntl, sys, time
f = open(sys.argv[1], "a")
for _ in range(100):
    try:
        fcntl.lockf(f, fcntl.LOCK_EX | fcntl.LOCK_NB)
        fcntl.lockf(f, fcntl.LOCK_UN)
        sys.exit(0)
    except OSError:
        time.sleep(0.1)
sys.exit(1)
PY
}
check() {  # NAME WANT-LOCALE WANT-GREETING [launch options...]: the line the app logs in onCreate
  local name="$1" want_locale="$2" want_greeting="$3"; shift 3
  local code=0 log="$OUT/$name.log" seen want fresh=(--fresh)
  settle
  if [[ -n "${KEEP:-}" ]]; then fresh=(); fi  # KEEP: keep the slot the earlier launches left (no --fresh)
  if [[ -n "${APKSIM:-}" ]]; then APKSIM_LOGCAT=1 $APKSIM --timeout 60 "$@" locale-fixture.apk > "$log" 2>&1 || code=$?
  else APKSIM_LOGCAT=1 "$ROOT/apksim" --headless ${fresh[@]+"${fresh[@]}"} --timeout 60 "$@" "$OUT/locale-fixture.apk" > "$log" 2>&1 || code=$?; fi
  seen="$(sed -n 's/^I\/localefixture: //p' "$log")"
  want="default=$want_locale configuration=$want_locale greeting=$want_greeting"
  if [[ "$code" == 0 && "$seen" == "$want" ]]; then
    echo "ok   $name: Application.onCreate sees $want_locale and \"$want_greeting\""
  else
    echo "FAIL $name (exit $code): want: $want"; echo "     saw:  ${seen:-nothing}"
    grep -m 3 -A 12 "FATAL EXCEPTION" "$log" || true
    fail=1
  fi
}
check locale-country pt-BR Oi --locale pt-BR
check locale-no-country pt Oi --locale pt
check locale-property pt-BR Oi --jvm -Dapksim.locale=pt-BR
check locale-region-number es Hello --locale es-419   # a numeric region has no qualifier: the language only
check locale-empty-language en-US Hello --locale pt_BR  # no language: as without --locale (the host's en-US)
check locale-empty-tag en-US Hello --locale ""
# The app's own locale: set by a launch (a fresh slot, then kept), it is in effect before onCreate of the next launch
# that keeps the slot, and it wins over --locale, as a device's app locale wins over the system's. The last launch
# sets it to nothing, so the slot is left as it was: later runs of this script start from the device's locale.
set_own() {  # NAME TAG: a launch that sets the app's own locale (the fixture's Main), and must end cleanly
  local name="$1" tag="$2"
  local code=0 log="$OUT/$name.log" fresh=(--fresh)
  settle
  if [[ -n "${KEEP:-}" ]]; then fresh=(); fi
  if [[ -n "${APKSIM:-}" ]]; then $APKSIM --timeout 60 --jvm "-Dlocalefixture.setLocale=$tag" locale-fixture.apk > "$log" 2>&1 || code=$?
  else "$ROOT/apksim" --headless ${fresh[@]+"${fresh[@]}"} --timeout 60 --jvm "-Dlocalefixture.setLocale=$tag" "$OUT/locale-fixture.apk" > "$log" 2>&1 || code=$?; fi
  if [[ "$code" == 0 ]]; then echo "ok   $name: the app set its locale to \"$tag\""
  else echo "FAIL $name (exit $code): the app's locale was not set"; tail -n 5 "$log"; fail=1; fi
}
set_own own-set pt-BR
KEEP=1 check own-kept pt-BR Oi
KEEP=1 check own-over-device pt-BR Oi --locale en-US
KEEP=1 set_own own-clear ""  # KEEP: the slot stays, so own-cleared proves the clear (a --fresh slot would be empty anyway)
KEEP=1 check own-cleared en-US Hello
exit $fail
