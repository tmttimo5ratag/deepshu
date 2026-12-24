import glob, sys, xml.etree.ElementTree as ET

files = sorted(glob.glob(
    'app/build/outputs/androidTest-results/connected/**/*.xml', recursive=True))
files += sorted(glob.glob('_evidence/priority-results/**/*.xml', recursive=True))
if not files:
    print('NO instrumentation XML produced -> FAIL'); sys.exit(1)

# The Gradle exit codes are evidence, not decoration: they are printed here and a non-zero
# one fails the job even if every XML testcase reads as passed.
exits = {}
for name, path in (('priority', '_evidence/priority-exit.txt'),
                   ('full', '_evidence/full-exit.txt')):
    try:
        raw = open(path).read().strip().split('=')[-1]
        exits[name] = int(raw)
    except (OSError, ValueError):
        exits[name] = None
print(f'gradle_exit priority={exits["priority"]} full={exits["full"]}')

total = fail = skip = 0
failed_ids, skipped_ids, classes = [], [], set()
seen = set()
for f in files:
    root = ET.parse(f).getroot()
    for suite in ([root] if root.tag == 'testsuite' else root.iter('testsuite')):
        if suite.get('name'):
            classes.add(suite.get('name'))
    for tc in root.iter('testcase'):
        cls = tc.get('classname') or ''
        name = tc.get('name') or ''
        # The priority run is copied to _evidence/ and the full suite reuses the same
        # classes, so count each test id once instead of inflating the total.
        tid = f'{cls}#{name}'
        if tid in seen:
            continue
        seen.add(tid)
        total += 1
        if cls:
            classes.add(cls)
        if tc.find('failure') is not None or tc.find('error') is not None:
            fail += 1
            failed_ids.append(f'{cls}#{name}')
        if tc.find('skipped') is not None:
            skip += 1
            skipped_ids.append(f'{cls}#{name}')

print(f'xml_files={len(files)} tests={total} failures={fail} skipped={skip} classes={len(classes)}')
for c in sorted(classes):
    print(f'  class {c}')
for i in failed_ids:
    print(f'  FAILED {i}')
for i in skipped_ids:
    print(f'  SKIPPED {i}')

if total == 0:
    print('ZERO TESTS EXECUTED -> FAIL'); sys.exit(1)
if fail:
    print('FAILURES PRESENT -> FAIL'); sys.exit(1)
missing_exit = [k for k, v in exits.items() if v is None]
if missing_exit:
    print(f'GRADLE EXIT CODE NOT RECORDED -> FAIL {missing_exit}'); sys.exit(1)
bad_exit = {k: v for k, v in exits.items() if v != 0}
if bad_exit:
    print(f'GRADLE EXIT NON-ZERO -> FAIL {bad_exit}'); sys.exit(1)

# QWF-01 repeat gate: the class that failed on a wait-mechanism mismatch is run five
# times in isolated instrumentation processes. A missing iteration, a non-zero rc or a
# failure in any of them is a failed gate, not a detail of the log.
repeat_exits = {}
try:
    for line in open('_evidence/repeat-exit.txt'):
        k, _, v = line.strip().partition('=')
        if k.startswith('REPEAT_'):
            repeat_exits[k] = int(v)
except (OSError, ValueError):
    repeat_exits = {}
repeat_runs = {}
for f in sorted(glob.glob('_evidence/repeat-results/**/*.xml', recursive=True)):
    run = f.split('repeat-results/')[1].split('/')[0]
    d = repeat_runs.setdefault(run, {'tests': 0, 'fail': 0, 'classes': set()})
    for tc in ET.parse(f).getroot().iter('testcase'):
        d['tests'] += 1
        d['classes'].add((tc.get('classname') or '').split('.')[-1])
        if tc.find('failure') is not None or tc.find('error') is not None:
            d['fail'] += 1
print('repeat_exits=' + repr(repeat_exits))
for run in sorted(repeat_runs):
    d = repeat_runs[run]
    print(f'  repeat {run} tests={d["tests"]} failures={d["fail"]} classes={sorted(d["classes"])}')
if len(repeat_exits) < 5:
    print(f'QWF REPEAT NOT EXECUTED 5 TIMES -> FAIL {sorted(repeat_exits)}'); sys.exit(1)
if any(v != 0 for v in repeat_exits.values()):
    print(f'QWF REPEAT EXIT NON-ZERO -> FAIL {repeat_exits}'); sys.exit(1)
bad_runs = {k: v for k, v in repeat_runs.items() if v['tests'] == 0 or v['fail']}
if len(repeat_runs) < 5 or bad_runs:
    print(f'QWF REPEAT RUNS INCOMPLETE -> FAIL {sorted(bad_runs)}'); sys.exit(1)
print('PASS: QWF-01 repeated 5x with zero failures')

# A required class is a contract, not decoration: if it did not execute, the job fails.
# CredentialClipboardAcceptanceTest is the P0 security acceptance for this branch — a
# green run that silently skipped it would be exactly the false PASS EDBV forbids.
required = {
    'com.labteto.dshmobile.ui.screens.main.CredentialClipboardAcceptanceTest',
    'com.labteto.dshmobile.ui.screens.main.SheetScreenshotTest',
    'com.labteto.dshmobile.ui.screens.main.HoldGestureTest',
}
missing = required - classes
if missing:
    print(f'REQUIRED CLASSES NOT EXECUTED -> FAIL {sorted(missing)}'); sys.exit(1)
print('PASS: tests executed, required classes present, zero failures')