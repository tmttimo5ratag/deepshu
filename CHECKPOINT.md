# CHECKPOINT — G7 final

Checkpoint: **INDEPENDENT_AUDIT_READY**

## State

| Item | Value |
|---|---|
| Acceptance branch | `ci/android-regression-r5-2933061d` |
| Acceptance head (immutable) | `cdbbb63a1efb3522a1854b06e104e43bcb955677` |
| Acceptance run | `51649204447` — success, 274/274, priority 37/37, repeat 5/5, exits 0 |
| Build run | `51649258466` — success, APK sha256 `641b78d3…b1da` |
| Pre-release | `g7-acceptance-cdbbb63a` |
| Docs branch | `ci/g7-probe-selection` (docs + packaging script only) |
| QWF-01 | HARNESS_DEFECT proven, fixed, PASS |
| Security | PASS (6/6 `CredentialClipboardAcceptanceTest`) |
| Branding | NOT INTEGRATED — separate gate |
| Physical device QA | NOT RUN |

## How to reproduce

```
bash scripts/build-g7-evidence.sh 51649204447 51644246080 \
  cdbbb63a1efb3522a1854b06e104e43bcb955677 51649258466
```

Output: `DSHU-R5-G7-COMPOSE-SECURITY-EVIDENCE.zip` at repo root.

## Next steps if work resumes

1. Branding gate: canonical logo set (white whale, black background, broken chain, red padlock),
   splash/loading screen, internal logo, NAME MIGRATION DSHU — needs its own authorization.
2. Physical device QA against the pre-release APK; fill `DEVICE_ACCEPTANCE_CHECKLIST.md`.
3. Public release only after 1 and 2.

## Invariants

- Acceptance head `cdbbb63a` must not move; docs/script commits go to the probe branch.
- All `gh` calls need `-R tmttimo5ratag/deepshu`.
- No merge, no force push, no production cutover, no heavy local build.
