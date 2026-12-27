# REGRESSION_REPORT — DeepSHU Android Closure v1.1

**Tanggal:** 2026-12-28 (Asia/Jakarta)
**Perintah aktual:** `./gradlew :app:testGithubDebugUnitTest --offline -q` (JDK 17, ANDROID_HOME `/home/timo/tools/android-sdk`)

## Hasil Unit Test (GitHubDebug)
**EXIT CODE = 0**

| Metrik | Nilai |
|---|---|
| File test | 129 |
| Tests | 1301 |
| Skipped | 4 |
| Failures | 0 |
| Errors | 0 |

## Kelas Relevan (aktual, dijalankan ulang oleh lead)
| Kelas | Tests | Failures | Status |
|---|---|---|---|
| `DiagnosticsDashboardTest` | 34 | 0 | PASS |
| `DiagnosticsServerFactsTest` | 6 | 0 | PASS |

## Perbandingan Baseline Kandidat `52a76f0a`
- Baseline kandidat (handoff Luna): `testGithubDebugUnitTest` = 1295 tests, 0 failures, 4 ignored.
- Closure: 1301 tests, 0 failures, 4 skipped → **+6 test baru (F-05)**, tidak ada regresi.

## Instrumentation (androidTest)
- `SubagentTranscriptLazyListTest`, `DiagnosticsSheetTest`, `DiagnosticsScreenshotPrivacyTest`,
  `BrandVisualEvidenceTest`, dsb → **NOT RUN lokal** (perlu emulator/device).
- Dijadwalkan: GitHub Actions workflow instrumentation (baseline kandidat sudah lulus
  298/298 pada SHA `52a76f0a`); jalankan ulang pada SHA final closure.

## PlayDebug
- Belum dijalankan lokal dalam sesi ini (fokus GitHub flavor). Baseline kandidat:
  995 tests, 0 failures.

## Status Keseluruhan
- Unit (GithubDebug): PASS.
- Instrumentation/UI: NOT RUN lokal → via GHA.
- Live E2E Android↔backend R3: BLOCKED (backend R3 belum tersedia).
