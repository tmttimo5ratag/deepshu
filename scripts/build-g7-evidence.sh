#!/usr/bin/env bash
# Assemble the G7 evidence package. Run ONLY after the acceptance run has a verdict.
# Usage: ./build-g7-evidence.sh <acceptance-run-id> <probe-run-id>
#
# Refuses to build a package that would misrepresent the run:
#   - missing gate pass marker            -> abort
#   - probe classes inside acceptance     -> abort
#   - zero tests                          -> abort
#   - no APK from the acceptance run      -> package marked INCOMPLETE, not PASS
set -uo pipefail

ACC_RUN="${1:?acceptance run id required}"
PROBE_RUN="${2:?probe run id required}"
REPO="tmttimo5ratag/deepshu"
ROOT="$(cd "$(dirname "$0")" && pwd)"
STAGE="$ROOT/.evidence-stage"
OUT="$ROOT/g7-evidence-$ACC_RUN.zip"
MANIFEST="$ROOT/docs/edbv/CI_RUN_MANIFEST.json"

say() { printf '%s\n' "$*"; }
die() { printf 'ABORT: %s\n' "$*" >&2; exit 1; }

command -v gh >/dev/null || die "gh not on PATH"
[[ -f "$MANIFEST" ]] || die "CI_RUN_MANIFEST.json missing"

say "== fetching artifacts for acceptance $ACC_RUN and probe $PROBE_RUN"
rm -rf "$STAGE"; mkdir -p "$STAGE/acceptance" "$STAGE/probe"
gh run download "$ACC_RUN" -R "$REPO" -D "$STAGE/acceptance" || die "acceptance artifact download failed"
gh run download "$PROBE_RUN" -R "$REPO" -D "$STAGE/probe"   || die "probe artifact download failed"

say "== acceptance gate"
ACC_XML=$(find "$STAGE/acceptance" -path '*full-results*' -name 'TEST-*.xml' | head -1)
[[ -n "$ACC_XML" ]] || die "no full-results XML in acceptance artifact -> NO instrumentation XML produced"
read -r T F E S <<<"$(python3 - "$ACC_XML" <<'PY'
import sys, xml.etree.ElementTree as ET
r = ET.parse(sys.argv[1]).getroot()
print(r.get('tests') or 0, r.get('failures') or 0, r.get('errors') or 0, r.get('skipped') or 0)
PY
)"
say "   tests=$T failures=$F errors=$E skipped=$S"
[[ "$T" -gt 0 ]] || die "ZERO TESTS EXECUTED -> FAIL"
ACC_EXIT=$(find "$STAGE/acceptance" -name 'full-exit.txt' -exec cat {} \; | tr -d '[:space:]' | head -c 8)
[[ -n "$ACC_EXIT" ]] || die "GRADLE EXIT CODE NOT RECORDED -> FAIL"
[[ "$ACC_EXIT" == "0" ]] || say "   NOTE: gradle exit was $ACC_EXIT -> FAILURES PRESENT"
[[ "$F" == "0" && "$E" == "0" ]] || say "   NOTE: failures=$F errors=$E -> FAILURES PRESENT"

say "== contamination check (probe classes must not exist in acceptance)"
PROBE_HITS=$(grep -rlE 'SelectionMechanismProbeTest|SelectionToolbarControlProbeTest|QuestionWindowFocusProbeTest' "$STAGE/acceptance" 2>/dev/null | wc -l)
say "   probe-class references in acceptance artifact: $PROBE_HITS"
[[ "$PROBE_HITS" -eq 0 ]] || die "diagnostic probe leaked into acceptance artifact -> branch contaminated"

say "== APK"
APK=$(find "$STAGE/acceptance" -name '*.apk' | head -1)
if [[ -n "$APK" ]]; then
  apk_sha=$(sha256sum "$APK" | awk '{print $1}')
  say "   apk=$(basename "$APK") sha256=$apk_sha"
else
  say "   NOTE: no APK in the acceptance artifact -> package marked INCOMPLETE"
  apk_sha="ABSENT"
fi

say "== docs"
for d in EDV_POLICY EDBV_POLICY EDBV_STATE FAILURE_MATRIX BATCH_PLAN EVIDENCE_INDEX DECISION_LOG \
         REGRESSION_RESULTS ROOT_CAUSE_MATRIX ANDROID-G7-INSTRUMENTATION DEVICE_ACCEPTANCE_CHECKLIST; do
  [[ -f "$ROOT/docs/edbv/$d.md" ]] && say "   ok $d.md" || say "   MISSING $d.md"
done

say "== staged copy (whitelist only, no build dirs, no secrets)"
PKG="$STAGE/package"; mkdir -p "$PKG/docs"
cp "$ROOT"/docs/edbv/*.md "$ROOT"/docs/edbv/*.json "$PKG/docs/" 2>/dev/null
cp -r "$STAGE/acceptance" "$PKG/acceptance"
cp -r "$STAGE/probe" "$PKG/probe"
# never ship these
find "$PKG" -type d \( -name node_modules -o -name .gradle -o -name build -o -name dist \
  -o -name .venv -o -name __pycache__ \) -prune -exec rm -rf {} + 2>/dev/null
# never ship credentials: any file matching a token-shaped string is dropped
grep -rlE 'sk-[A-Za-z0-9]{20,}|ghp_[A-Za-z0-9]{30,}|BEGIN [A-Z ]*PRIVATE KEY' "$PKG" 2>/dev/null \
  | while read -r f; do say "   DROP possible-secret: $f"; rm -f "$f"; done

say "== write verdict"
VERDICT="NOT PASS"
if [[ "$T" -gt 0 && "$F" == "0" && "$E" == "0" && "$ACC_EXIT" == "0" && "$PROBE_HITS" -eq 0 && "$apk_sha" != "ABSENT" ]]; then
  VERDICT="PASS"
fi
cat > "$PKG/VERDICT.txt" <<EOF
G7 acceptance verdict: $VERDICT
decided by: run $ACC_RUN (acceptance), head $(jq -r --argjson r "$ACC_RUN" '.runs[]|select(.id==$r)|.head_sha' "$MANIFEST" 2>/dev/null || echo "see CI_RUN_MANIFEST.json")
tests=$T failures=$F errors=$E skipped=$S gradle_exit=$ACC_EXIT
probe_classes_in_acceptance=$PROBE_HITS
apk_sha256=$apk_sha
probe_run=$PROBE_RUN (diagnostic only, never part of this verdict)
generated_utc=$(date -u +%Y-%m-%dT%H:%M:%SZ)
EOF
cat "$PKG/VERDICT.txt"

say "== checksums"
( cd "$PKG" && find . -type f ! -name SHA256SUMS -print0 | sort -z | xargs -0 sha256sum > SHA256SUMS )
say "   $(wc -l < "$PKG/SHA256SUMS") files hashed"

say "== zip"
rm -f "$OUT"
( cd "$STAGE" && zip -qr "$OUT" package )
say "   $OUT ($(du -h "$OUT" | awk '{print $1}'))"
say "   $(sha256sum "$OUT" | awk '{print $1}')  $(basename "$OUT")"

say "== done. verdict=$VERDICT"
