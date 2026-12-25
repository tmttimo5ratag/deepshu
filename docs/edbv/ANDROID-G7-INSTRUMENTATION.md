# ANDROID-G7-INSTRUMENTATION — how the androidTest suite is built, gated and measured

This document describes the harness that produces the evidence in `EVIDENCE_INDEX.md`. It is written
so an independent auditor can re-run it and get the same numbers, without reading the agent's chat.

---

## 1. Where it runs

GitHub-hosted `ubuntu-latest` with KVM. **Nothing is built on the developer PC.** Workflow:
`.github/workflows/instrumentation.yml`.

- Emulator: `37.3.10.0`, `-port 5554 -avd test -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim`
- System image: `system-images;android-35;default;x86_64`
- App id under test: `com.deepshu.mobile.debug` (`APP_ID` in workflow env)
- Timeout: 90 minutes per job

The workflow is **separate from the APK build** on purpose: `fork-build.yml` compiles androidTest
sources but never executes them, so an instrumentation test could rot silently. Equally, an emulator
failure must not mask a build failure.

## 2. Branches and what each is allowed to carry

| Branch | Trigger | Content | Purpose |
|---|---|---|---|
`ci/g7-probe-*` | push | may contain **diagnostic probe** classes | measure the platform; never treated as acceptance |
`ci/android-regression-r5-*` | push | **zero probe classes**, acceptance only | produce the acceptance verdict |

A green run on a probe branch is **not** an acceptance pass. A probe failure is **not** an acceptance
failure. The two are reported separately in every table.

## 3. Concurrency — and why it is not `cancel-in-progress`

```yaml
concurrency:
  group: instrumentation-${{ github.ref }}
  cancel-in-progress: false
```

The 274-test full suite takes longer than a diagnostic commit takes to push. Run `51614031880` was
killed by `##[error]The operation was canceled.` at 15:30:37 in the middle of the suite, which meant
`full-exit.txt` was never written and looked like a script bug. Runs of a given **ref** are now
serialised, so every push still produces complete evidence. Different branches still run in
parallel — the group is keyed by `github.ref`.

## 4. `PRIORITY_CLASSES` — one line, on purpose

```
PRIORITY_CLASSES: <class A>,<class B>,<class C>,<class D>
```

A single comma-separated line in `env:`. A folded block scalar (`>-`) joins continuation lines with
a space, so a trailing comma became `"A, B"` and the runner was handed the class name `" B"`. Run
`51614031880`'s log shows `Failed loading specified test class ' com.labteto...'` with a leading
space — for exactly those classes. Comma-separated on one line keeps the list byte-exact.

The list holds the R5 surfaces first (the window/dialog/clipboard behaviour R5 touches) so the
expensive full suite is not the first thing to run.

## 5. The driver script and its two exit files

`.github/scripts/android-instrumented-tests.sh` runs two manifests in order — priority classes,
then the full suite — and records each exit code to a file so the verdict survives log truncation:

- `_evidence/priority-exit.txt`
- `_evidence/full-exit.txt`

Confirmed working on run `51632111516`: `PRIORITY_EXIT=1`, `FULL_EXIT=1` present in the artifact.
An earlier run `51614031880` lacked `full-exit.txt` because the job was cancelled mid-suite, **not**
because the script failed to write it — the distinction was established before touching the script.

## 6. The gate — what makes a run FAIL

The gate refuses to call anything a pass unless every one of these holds. Verbatim failure strings:

| Condition | Gate verdict |
|---|---|
| gradle exit code not captured | `GRADLE EXIT CODE NOT RECORDED -> FAIL` |
| gradle exit non-zero | `GRADLE EXIT NON-ZERO -> FAIL` |
| zero tests executed | `ZERO TESTS EXECUTED -> FAIL` |
| any failure in the XML | `FAILURES PRESENT -> FAIL` |
| no instrumentation XML produced | `NO instrumentation XML produced -> FAIL` |

`Zero tests executed` is not a pass. Neither is a green job with an uncaptured exit code. The gate
also requires `CredentialClipboardAcceptanceTest` to be present, so the security acceptance cannot
silently vanish from the run.

Forbidden escape hatches, all enforced by policy rather than by the gate: `continue-on-error`,
exit-code manipulation, `@Ignore`, `assumeTrue`, assertion weakening, raising a timeout without a
measurement that justifies it.

## 7. Reading the artifacts

A run artifact contains three XML copies of interest:

```
app/build/outputs/androidTest-results/connected/debug/flavors/github/TEST-*.xml   ← connected run
_evidence/priority-results/debug/flavors/github/TEST-*.xml                        ← priority manifest
_evidence/full-results/debug/flavors/github/TEST-*.xml                            ← full suite
```

Suite size is read from **`full-results` only**. Adding the three files double-counts the same
tests. `tests` / `failures` / `errors` / `skipped` attributes are authoritative; the log text is
not.

## 8. Count history (each number tied to a commit)

| Head | androidTest `@Test` | Note |
|---|---|---|
| `f158ef09` | 268 | before batch B/C port |
| `74caaf91` | 274 | acceptance baseline |
| `1be3b1c8` | 277 | + probe classes |
| `78f6c2d4` | 279 | + QWF probe |
| `62c62e83` | 285 | + selection probes |
| `30199181` | 286 | current probe head |
| `42ee8f87` | **274** | acceptance + port, **0 probe** |

The number 305 appearing in earlier material was wrong and is not used anywhere. The acceptance
figure is `274 @Test` across 44 files, verified by `grep -rn "@Test"` over `app/src/androidTest` and
`app/src/github`.

## 9. What a green run here does NOT prove

A green emulator run is not a phone acceptance pass. Behaviour that depends on real hardware, the
real clipboard, real screen capture and real rotation stays **DEVICE_REQUIRED** — see
`DEVICE_ACCEPTANCE_CHECKLIST.md`. The emulator's clipboard is the emulator's, not the OS's; the
credential-clipboard fix is proven against the Compose API surface, which is the correct scope, but
the physical-device check is still outstanding.

## 10. Reproducing a single verdict

```bash
gh run view <RUN_ID> -R tmttimo5ratag/deepshu --json status,conclusion,jobs
gh run download <RUN_ID> -R tmttimo5ratag/deepshu -D <fresh-dir>
python3 - <<'PY'
import glob, xml.etree.ElementTree as ET
for f in glob.glob("<fresh-dir>/**/full-results/**/TEST-*.xml", recursive=True):
    r = ET.parse(f).getroot()
    print(f.split('/')[-1], "tests=%s failures=%s errors=%s skipped=%s"
          % (r.get('tests'), r.get('failures'), r.get('errors'), r.get('skipped')))
    for tc in r.iter('testcase'):
        for bad in list(tc.findall('failure')) + list(tc.findall('error')):
            print("  FAIL", tc.get('classname','').split('.')[-1] + "#" + tc.get('name'))
PY
```

`gh` in a dshu checkout defaults to the upstream `sorsama/deepseek-harness-mobile`; every query
must pass `-R tmttimo5ratag/deepshu` or the run looks missing.
