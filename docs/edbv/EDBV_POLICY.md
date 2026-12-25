# EDBV — Evidence-Driven Batch Validation v1.0

Canonical engineering policy for the SHU ecosystem. Owner directive, effective 2026-12-24.
This is an **engineering method**, not a runtime guard: it adds no refusal, no admission
enforcement, no execution limiter.

Companion skill (loaded by the agent runtime): `edbv-evidence-driven-validation`.

## Core rule

Success is measured by evidence, not by the number of commits or the amount of agent activity.
A claim of PASS requires a command, its output and its raw exit code. Plausible narration is not
evidence.

## Pipeline

### E0 — State Recovery
Repository, branch, HEAD, working tree, last checkpoint, active/pending CI runs, unvalidated
patches, acceptance criteria, host resources, open blockers. Do not redo work that already has
valid evidence.

### E1 — Evidence Collection
Raw logs, exit codes, test XML, stack traces, dependency versions, source code, git history,
baseline comparison, CI artifacts, runtime metrics. Label every item FACT / HYPOTHESIS /
ASSUMPTION. Never declare a root cause from symptom similarity.

### E2 — Failure Classification
One unique ID per failure, one class:

`PRODUCT_DEFECT`, `PRODUCT_SECURITY_REGRESSION`, `PRE_EXISTING_FAILURE`, `HARNESS_DEFECT`,
`TEST_FLAKINESS`, `DEPENDENCY_INCOMPATIBILITY`, `INFRA_FAILURE`, `RESOURCE_PRESSURE`,
`PROVIDER_FAILURE`, `TRANSPORT_FAILURE`, `WORKFLOW_DEFECT`, `DEVICE_REQUIRED`, `UNCLASSIFIED`.

Classification may change when new evidence arrives. An identical failing baseline does **not**
by itself prove a harness defect. Maintain `FAILURE_MATRIX.md`.

### E3 — Controlled Experiment
Minimal reproducer, positive control, negative control where relevant, one primary hypothesis per
experiment, isolated variables, baseline vs candidate comparison. Synthetic credentials only —
never real credentials in logs or artifacts. Diagnostic probes are labelled separately from
acceptance tests and never counted as acceptance.

### E4 — Batch Planning
Group fixes by shared root cause, component, dependency, file ownership, regression risk,
acceptance contract. A batch may hold several related patches. Never mix: branding with security
fix, large refactor with small bugfix, new feature with recovery, unnecessary dependency change,
cross-domain change without technical reason. P0 security may be its own batch.

### E5 — Batch Implementation
Minimal patch that resolves the root cause. Every batch declares: scope, affected files, expected
behavior, regression tests, rollback reference, acceptance criteria. No TODO or stub in place of a
required implementation. No assertion weakened to make a test green.

### E6 — Lightweight Preflight
`git diff --check`, syntax/import review, API compatibility review, dependency consistency,
workflow YAML validation, test discovery, duplicate-test detection, static checks, scope review.
No heavy Android build on the PC. Anything that cannot run is recorded `UNVERIFIED`, never PASS.

### E7 — Targeted Validation
Run the previously failing tests, the new regression tests, and both controls. If targeted
validation fails: collect evidence, update the matrix, re-evaluate the hypothesis, fix in the next
batch. No repeated pushes without new evidence.

### E8 — Full Regression
Reconcile the actual test count against the final commit (never a historical number). Record raw
exit codes. Check: no zero-test false PASS, no weakened assertion, no silently missing test, no
hidden skip, no diagnostic probe mistaken for acceptance. If a valid full suite already ran on the
same candidate, reuse that evidence instead of spending another CI run.

### E9 — Evidence & Checkpoint
Commit SHA, CI run ID, evidence paths, artifact URL, test counts, exit codes, root cause, files
changed, remaining blockers, next action, rollback reference.

## Status vocabulary

`PASS` | `PARTIAL` | `FAIL` | `INFRA_BLOCKED` | `DEVICE_PENDING` | `UNVERIFIED`

Never `PASS` when acceptance criteria are unmet.

## CI efficiency policy

- Avoid pushes that cancel in-flight CI.
- Do not run the full suite repeatedly for changes that have not passed preflight, except where
  the governing workflow requires the full suite.
- Targeted validation before full regression where possible.
- Merge related changes into one batch.
- No identical re-run without reason.
- Automatic retry only for transient infrastructure failure, never to hide an assertion failure.
- Preserve raw exit codes; distinguish compile failure, infrastructure failure, test failure.
- After three failed cycles on the same root cause, perform a diagnostic review. That is not a
  hard stop and not an admission controller — continue autonomously when a new evidence-based
  approach exists.

## Adaptive multi-agent policy

Max four subagents per session. Prefer three or four when work splits safely, two for small work,
one when the work cannot be parallelised. Non-overlapping scope and file ownership. No global
admission controller. Guardian monitoring-only. Do not spawn subagents to hit a worker count.

## Persistent state

Committed in this repo so a new session recovers it: `EDBV_POLICY.md`, `EDBV_STATE.md`,
`FAILURE_MATRIX.md`, `BATCH_PLAN.md`, `EVIDENCE_INDEX.md`, `DECISION_LOG.md`.
Policy must never live only in chat history.

## Metrics

CI runs per accepted batch, failed runs, infrastructure failures, repeated failures, canceled
runs, time to root cause, time to accepted patch, test execution coverage, token consumption,
resource pressure, checkpoint recovery success. Real data only; missing data is `UNAVAILABLE`.
Never invent a percentage improvement.
