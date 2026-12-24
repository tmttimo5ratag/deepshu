#!/usr/bin/env bash
# Assemble the G7 evidence package. Run ONLY after the acceptance run has a verdict.
#
# Usage: ./build-g7-evidence.sh <acceptance-run-id> <probe-run-id> [expected-head-sha] [build-run-id]
#
# Refuses to build a package that would misrepresent the run:
#   - acceptance head sha differs from the expected one   -> abort
#   - missing gate pass marker / non-zero gradle exit     -> abort
#   - probe classes inside acceptance                     -> abort
#   - zero tests / any failure / any skip                 -> abort
#   - QWF-01 repeat not executed five times clean         -> abort
#   - required class absent from the XML                  -> abort
#   - no APK from the build run                           -> package marked INCOMPLETE, not PASS
set -uo pipefail

ACC_RUN="${1:?acceptance run id required}"
PROBE_RUN="${2:?probe run id required}"
EXPECT_HEAD="${3:-}"
BUILD_RUN="${4:-}"
REPO="tmttimo5ratag/deepshu"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
STAGE="$ROOT/.evidence-stage"
PKG="$STAGE/package"
OUT="$ROOT/DSHU-R5-G7-COMPOSE-SECURITY-EVIDENCE.zip"
MANIFEST="$ROOT/docs/edbv/CI_RUN_MANIFEST.json"

say() { printf '%s\n' "$*"; }
die() { printf 'ABORT: %s\n' "$*" >&2; exit 1; }

command -v gh >/dev/null || die "gh not on PATH"
[[ -f "$MANIFEST" ]] || die "CI_RUN_MANIFEST.json missing"

say "== fetching artifacts for acceptance $ACC_RUN and probe $PROBE_RUN"
rm -rf "$STAGE"; mkdir -p "$STAGE/acceptance" "$STAGE/probe"
gh run download "$ACC_RUN" -R "$REPO" -D "$STAGE/acceptance" || die "acceptance artifact download failed"
gh run download "$PROBE_RUN" -R "$REPO" -D "$STAGE/probe"   || die "probe artifact download failed"

ACC_HEAD=$(gh run view "$ACC_RUN" -R "$REPO" --json headSha -q .headSha 2>/dev/null || true)
[[ -n "$ACC_HEAD" ]] || die "cannot read acceptance head sha from the run"
say "   acceptance head=$ACC_HEAD"
if [[ -n "$EXPECT_HEAD" && "$ACC_HEAD" != "$EXPECT_HEAD" ]]; then
  die "acceptance run head $ACC_HEAD != expected $EXPECT_HEAD -> stale artifact"
fi

say "== gate: acceptance XML (all classes, deduped by test id)"
# gh run download nests the artifact under its artifact name (android-instrumentation-evidence/).
ACC_DIR="$(find "$STAGE/acceptance" -maxdepth 2 -type d -name 'android-instrumentation-evidence' | head -1)"
[[ -n "$ACC_DIR" ]] || ACC_DIR="$STAGE/acceptance"
PROBE_DIR="$(find "$STAGE/probe" -maxdepth 2 -type d -name 'android-instrumentation-evidence' | head -1)"
[[ -n "$PROBE_DIR" ]] || PROBE_DIR="$STAGE/probe"
[[ -d "$ACC_DIR" ]] || die "no acceptance artifact directory"
read -r T F E S SKIP_IDS FAIL_IDS CLASSES GATE <<<"$(python3 - "$ACC_DIR" <<'PY'
import glob, sys, xml.etree.ElementTree as ET
root_dir = sys.argv[1]
files = sorted(glob.glob(root_dir + '/**/full-results/**/*.xml', recursive=True))
if not files:
    print("0 0 0 0 - - - NO_XML")
    raise SystemExit(0)
seen, total, fail, err, skip = set(), 0, 0, 0, 0
failed, skipped, classes = [], [], set()
for f in files:
    r = ET.parse(f).getroot()
    for suite in ([r] if r.tag == 'testsuite' else r.iter('testsuite')):
        if suite.get('name'):
            classes.add(suite.get('name'))
    for tc in r.iter('testcase'):
        cls = tc.get('classname') or ''
        name = tc.get('name') or ''
        tid = cls + '#' + name
        if tid in seen:
            continue
        seen.add(tid)
        total += 1
        if cls:
            classes.add(cls)
        if tc.find('failure') is not None or tc.find('error') is not None:
            fail += 1
            failed.append(tid)
        if tc.find('skipped') is not None:
            skip += 1
            skipped.append(tid)
gate = 'OK'
if total == 0:
    gate = 'ZERO_TESTS'
elif fail:
    gate = 'FAILURES_PRESENT'
elif skip:
    gate = 'SKIPPED_PRESENT'
print(total, fail, err, skip,
      ','.join(skipped) or '-',
      ','.join(failed) or '-',
      len(classes),
      gate)
PY
)"
say "   xml: tests=$T failures=$F skipped=$S classes=$CLASSES gate=$GATE"
[[ "$GATE" == "OK" ]] || die "acceptance XML gate failed: $GATE (failures=$F skipped=$S)"
[[ "$FAIL_IDS" == "-" ]] || say "   FAILED $FAIL_IDS"
[[ "$SKIP_IDS" == "-" ]] || say "   SKIPPED $SKIP_IDS"

say "== gate: gradle exit codes"
# full-exit.txt holds "FULL_EXIT=<n>"; comparing the whole line to "0" was the bug that made a
# PASS verdict unreachable, so the value is parsed after the '='.
ACC_EXIT=$(sed -n 's/^FULL_EXIT=//p' "$ACC_DIR"/_evidence/full-exit.txt 2>/dev/null | tr -d '[:space:]' | head -1)
PRI_EXIT=$(sed -n 's/^PRIORITY_EXIT=//p' "$ACC_DIR"/_evidence/priority-exit.txt 2>/dev/null | tr -d '[:space:]' | head -1)
[[ -n "$ACC_EXIT" ]] || die "FULL_EXIT not recorded -> GRADLE EXIT CODE NOT RECORDED"
[[ -n "$PRI_EXIT" ]] || die "PRIORITY_EXIT not recorded -> GRADLE EXIT CODE NOT RECORDED"
say "   FULL_EXIT=$ACC_EXIT PRIORITY_EXIT=$PRI_EXIT"
[[ "$ACC_EXIT" == "0" ]] || die "FULL_EXIT=$ACC_EXIT -> FAIL"
[[ "$PRI_EXIT" == "0" ]] || die "PRIORITY_EXIT=$PRI_EXIT -> FAIL"

say "== gate: priority suite (37/37)"
read -r PT PF <<<"$(python3 - "$ACC_DIR" <<'PY'
import glob, sys, xml.etree.ElementTree as ET
root_dir = sys.argv[1]
seen = set(); t = f = 0
for p in glob.glob(root_dir + '/**/priority-results/**/TEST-*.xml', recursive=True):
    for tc in ET.parse(p).getroot().iter('testcase'):
        tid = (tc.get('classname') or '') + '#' + (tc.get('name') or '')
        if tid in seen:
            continue
        seen.add(tid); t += 1
        if tc.find('failure') is not None or tc.find('error') is not None:
            f += 1
print(t, f)
PY
)"
say "   priority: tests=$PT failures=$PF"
[[ "$PT" -ge 37 && "$PF" == "0" ]] || die "priority suite gate failed: tests=$PT failures=$PF"

say "== gate: QWF-01 repeat (five isolated runs)"
REPEAT_EXITS=$(sed -n 's/^REPEAT_\([0-9]*\)_EXIT=//p' "$ACC_DIR"/_evidence/repeat-exit.txt 2>/dev/null | tr '\n' ' ')
say "   repeat exits: ${REPEAT_EXITS:-none}"
REPEAT_N=$(printf '%s' "$REPEAT_EXITS" | wc -w)
[[ "$REPEAT_N" -ge 5 ]] || die "QWF-01 repeat executed $REPEAT_N times, need 5"
for v in $REPEAT_EXITS; do
  [[ "$v" == "0" ]] || die "QWF-01 repeat exit non-zero: $REPEAT_EXITS"
done
read -r REPEAT_OK REPEAT_SUMMARY <<<"$(python3 - "$ACC_DIR" <<'PY'
import glob, sys, xml.etree.ElementTree as ET
root_dir = sys.argv[1]
runs = {}
for f in sorted(glob.glob(root_dir + '/**/repeat-results/**/TEST-*.xml', recursive=True)):
    run = f.split('repeat-results/')[1].split('/')[0]
    d = runs.setdefault(run, {'tests': 0, 'fail': 0, 'cls': set()})
    for tc in ET.parse(f).getroot().iter('testcase'):
        d['tests'] += 1
        d['cls'].add((tc.get('classname') or '').split('.')[-1])
        if tc.find('failure') is not None or tc.find('error') is not None:
            d['fail'] += 1
bad = {k: v for k, v in runs.items() if v['tests'] == 0 or v['fail']}
summary = '; '.join('%s:tests=%d,fail=%d,cls=%s' % (k, v['tests'], v['fail'], ','.join(sorted(v['cls'])))
                    for k, v in sorted(runs.items()))
print('OK' if (len(runs) >= 5 and not bad) else 'INCOMPLETE', summary or 'none')
PY
)"
say "   repeat runs: $REPEAT_SUMMARY"
[[ "$REPEAT_OK" == "OK" ]] || die "QWF-01 repeat runs incomplete: $REPEAT_SUMMARY"

say "== gate: contamination (probe classes must not exist in acceptance)"
PROBE_HITS=$(grep -rlE 'SelectionMechanismProbeTest|SelectionToolbarControlProbeTest|QuestionWindowFocusProbeTest|QuestionWindowFocusNegativeControlTest|CredentialClipboardProbeTest|HoldSummaryTextProbeTest' "$ACC_DIR" 2>/dev/null | wc -l)
say "   probe-class references in acceptance artifact: $PROBE_HITS"
[[ "$PROBE_HITS" -eq 0 ]] || die "diagnostic probe leaked into acceptance artifact -> branch contaminated"

say "== gate: required classes executed"
MISSING=""
for c in CredentialClipboardAcceptanceTest SheetScreenshotTest HoldGestureTest QuestionWindowFocusTest; do
  if python3 - "$ACC_DIR" "$c" <<'PY'
import glob, sys, xml.etree.ElementTree as ET
root_dir, want = sys.argv[1], sys.argv[2]
hit = False
for p in glob.glob(root_dir + '/**/full-results/**/TEST-*.xml', recursive=True):
    for tc in ET.parse(p).getroot().iter('testcase'):
        if want in (tc.get('classname') or ''):
            hit = True
            break
    if hit:
        break
raise SystemExit(0 if hit else 1)
PY
  then
    say "   ok $c"
  else
    MISSING="$MISSING $c"
  fi
done
[[ -z "$MISSING" ]] || die "required classes not executed:$MISSING"

say "== gate: credential security acceptance (SEC-01..07)"
SEC_LINE=$(python3 - "$ACC_DIR" <<'PY'
import glob, sys, xml.etree.ElementTree as ET
root_dir = sys.argv[1]
n = f = 0
for p in glob.glob(root_dir + '/**/full-results/**/TEST-*.xml', recursive=True):
    for tc in ET.parse(p).getroot().iter('testcase'):
        if 'CredentialClipboardAcceptanceTest' in (tc.get('classname') or ''):
            n += 1
            if tc.find('failure') is not None or tc.find('error') is not None:
                f += 1
print(n, f)
PY
)
read -r SEC_TESTS SEC_FAIL <<<"$SEC_LINE"
say "   CredentialClipboardAcceptanceTest: tests=$SEC_TESTS failures=$SEC_FAIL"
[[ "$SEC_TESTS" -gt 0 && "$SEC_FAIL" == "0" ]] || die "credential security acceptance did not pass"

say "== gate: APK"
APK_SHA="ABSENT"
APK_NAME="none"
APK_META="none"
APK_URL="none"
if [[ -n "$BUILD_RUN" ]]; then
  mkdir -p "$STAGE/build"
  gh run download "$BUILD_RUN" -R "$REPO" -D "$STAGE/build" || die "build artifact download failed"
  APK=$(find "$STAGE/build" -name 'app-github-debug.apk' | head -1)
  if [[ -n "$APK" ]]; then
    APK_SHA=$(sha256sum "$APK" | awk '{print $1}')
    APK_NAME=$(basename "$APK")
    BUILD_HEAD=$(gh run view "$BUILD_RUN" -R "$REPO" --json headSha -q .headSha 2>/dev/null || true)
    say "   apk=$APK_NAME sha256=$APK_SHA build_head=$BUILD_HEAD"
    if [[ "$BUILD_HEAD" != "$ACC_HEAD" ]]; then
      die "build run head $BUILD_HEAD != acceptance head $ACC_HEAD -> stale APK"
    fi
    APK_META="build_run=$BUILD_RUN head=$BUILD_HEAD sha256=$APK_SHA"
    APK_URL=$(gh release view g7-acceptance-${ACC_HEAD:0:8} -R "$REPO" \
      --json assets --jq '.assets[] | select(.name=="app-github-debug.apk") | .url' 2>/dev/null || true)
    [[ -n "$APK_URL" ]] || APK_URL="none"
  fi
fi
if [[ "$APK_SHA" == "ABSENT" ]]; then
  say "   NOTE: no APK from a build run -> package marked INCOMPLETE"
fi

say "== staged copy (whitelist only, no build dirs, no secrets)"
mkdir -p "$PKG/docs"
cp "$ROOT"/docs/edbv/*.md "$ROOT"/docs/edbv/*.json "$PKG/docs/" 2>/dev/null
for extra in PATCH.diff CHECKPOINT.md FINAL_REPORT.md SECURITY_AUDIT.md; do
  [[ -f "$ROOT/$extra" ]] && cp "$ROOT/$extra" "$PKG/" || say "   MISSING $extra"
done
cp -r "$ACC_DIR" "$PKG/acceptance"
cp -r "$STAGE/probe" "$PKG/probe"
if [[ -n "$BUILD_RUN" && "$APK_SHA" != "ABSENT" ]]; then
  mkdir -p "$PKG/apk"
  cp "$APK" "$PKG/apk/$APK_NAME"
  cp "$STAGE/build"/*/_temp/SHA256SUMS.txt "$PKG/apk/build-SHA256SUMS.txt" 2>/dev/null || true
  {
    echo "apk=$APK_NAME"
    echo "sha256=$APK_SHA"
    echo "build_run=$BUILD_RUN"
    echo "build_head=$BUILD_HEAD"
    echo "release_tag=g7-acceptance-${ACC_HEAD:0:8}"
    echo "release_url=https://github.com/$REPO/releases/tag/g7-acceptance-${ACC_HEAD:0:8}"
    echo "direct_download=$APK_URL"
  } > "$PKG/APK_METADATA.txt"
fi
find "$PKG" -type d \( -name node_modules -o -name .gradle -o -name build -o -name dist \
  -o -name .venv -o -name __pycache__ \) -prune -exec rm -rf {} + 2>/dev/null
grep -rlE 'sk-[A-Za-z0-9]{20,}|ghp_[A-Za-z0-9]{30,}|BEGIN [A-Z ]*PRIVATE KEY' "$PKG" 2>/dev/null \
  | while read -r f; do say "   DROP possible-secret: $f"; rm -f "$f"; done

say "== write verdict"
VERDICT="NOT PASS"
if [[ "$T" -gt 0 && "$F" == "0" && "$S" == "0" && "$ACC_EXIT" == "0" && "$PRI_EXIT" == "0" \
      && "$PROBE_HITS" -eq 0 && "$REPEAT_OK" == "OK" && -z "$MISSING" \
      && "$SEC_TESTS" -gt 0 && "$SEC_FAIL" == "0" && "$APK_SHA" != "ABSENT" ]]; then
  VERDICT="PASS"
fi
cat > "$PKG/VERDICT.txt" <<EOF
G7 acceptance verdict: $VERDICT
acceptance_run=$ACC_RUN head=$ACC_HEAD
tests=$T failures=$F skipped=$S gradle_full_exit=$ACC_EXIT gradle_priority_exit=$PRI_EXIT
probe_classes_in_acceptance=$PROBE_HITS
qwf01_repeat=$REPEAT_OK ($REPEAT_SUMMARY)
credential_security_tests=$SEC_TESTS failures=$SEC_FAIL
apk=$APK_NAME sha256=$APK_SHA $APK_META
apk_direct_download=$APK_URL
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

say "== verify zip integrity"
unzip -tq "$OUT" >/dev/null || die "zip integrity check failed"
unzip -p "$OUT" package/SHA256SUMS > "$STAGE/SHA256SUMS.check" || die "cannot read SHA256SUMS from zip"
( cd "$PKG" && sha256sum -c "$STAGE/SHA256SUMS.check" --quiet ) || die "SHA256SUMS mismatch"
say "   zip ok, $(wc -l < "$STAGE/SHA256SUMS.check") checksums verified"

say "== done. verdict=$VERDICT"
