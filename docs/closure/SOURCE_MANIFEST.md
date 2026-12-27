# SOURCE_MANIFEST — DEEPSHU ANDROID PARALLEL CLOSURE v1.1

**Tanggal:** 2026-12-28 (Asia/Jakarta)
**Worktree:** `/home/timo/deepshu-android-closure-20261227`
**Branch:** `fix/android-release-closure-20261227`
**Baseline:** `52a76f0ae1c55af25b5ce6a78da5dad84c41ca03`

## Repositori
- Remote `origin`: `https://github.com/tmttimo5ratag/deepshu.git`
- Remote `upstream`: `https://github.com/sorsama/deepseek-harness-mobile`
- Checkout sumber (tidak disentuh): `/home/timo/Project AI/deepshu`

## File Diubah (di worktree closure)
| File | Perubahan | Batch |
|---|---|---|
| `app/src/main/java/com/labteto/dshmobile/ui/screens/main/DiagnosticsModel.kt` | F-05: `SERVER_FACT_LABELS`, `informativeServerFacts()`, `TelemetrySnapshotResult.serverFacts` | A02 |
| `app/src/main/java/com/labteto/dshmobile/ui/screens/main/DiagnosticsSheet.kt` | F-05: render "Fakta server" di `DiagnosticsServer` | A02 |
| `app/src/main/java/com/labteto/dshmobile/ui/screens/main/SheetSubagents.kt` | Regresi: `contentType` pada LazyColumn subagent transcript | A03 |

## File Baru
| File | Isi | Batch |
|---|---|---|
| `app/src/test/java/com/labteto/dshmobile/ui/screens/main/DiagnosticsServerFactsTest.kt` | 6 unit test F-05 (`SYNTHETIC-FIXTURE`) | A02 |
| `conformance/fixtures/host-*.json`, `conformance/fixtures/session-*.json` (6 file kanonik) | Fixture sintetis integrasi `SYNTHETIC-FIXTURE-A06` (capabilities, health, benchmark, orchestration, trace, diagnostics) | A06 |
| `docs/closure/**` | Dokumen paket & evidence (exc. yang tercantum di checklist) | A07 |
| `.tmp_batch1.md` | Brief batch worker | A01 |

## File Tidak Disentuh
- `brand/**`, `app/src/main/res/**` (ikon/splash/string), `app/src/main/assets/patch_history.json` — dipertahankan (branding PASS).
- `app/src/main/AndroidManifest.xml`, `app/build.gradle.kts` — identitas paket tidak diubah.
- Backend, service, runtime aktif, `/home/timo/f04-r3-work` — tidak disentuh.

## Peta Bukti
- `docs/closure/evidence/a02a03/WORKER_A_REPORT.md`
- `docs/closure/evidence/a04a06/BRANDING_VALIDATION.md`
- `docs/closure/evidence/a04a06/E2E_READINESS_MATRIX.md`
- `docs/closure/evidence/a04a06/WORKER_B_REPORT.md`

## Hasil Test Aktual
- `./gradlew :app:testGithubDebugUnitTest --offline -q` → EXIT 0; **1301 tests, 0 failures, 0 errors, 4 skipped**.
