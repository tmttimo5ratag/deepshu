# E2E READINESS MATRIX — A06 (Worker B)

- Tanggal: 2026-12-28
- Batch: A06 — Integration Preparation (fixture + matrix, TIDAK build Gradle)
- Worktree: `/home/timo/deepshu-android-closure-20261227`, baseline QA `52a76f0a`
- Basis kontrak: `conformance/src/test/kotlin/com/labteto/dshmobile/conformance/DiagnosticsConformanceTest.kt`,
  `app/src/main/java/com/labteto/dshmobile/ui/screens/main/DiagnosticsModel.kt`,
  `.../DiagnosticsSheet.kt`, `.../connection/ConnectionManager.kt`.
- Fixture: `conformance/fixtures/host-*.json`, `conformance/fixtures/session-*.json` (label `SYNTHETIC-FIXTURE-A06`)
- Status: `READY` = fixture + parser klien sudah siap (verifikasi statis), `BLOCKED` = menunggu
  backend live R3 / perangkat / host. Tidak ada klaim PASS tanpa eksekusi live.

---

## 1. Matriks Kasus Integrasi

| # | Kasus integrasi | Input fixture | Endpoint | Status siap (klien) | Blocker | Langkah uji live (setelah backend R3) |
|---|---|---|---|---|---|---|
| 1 | **Guardian** (F-01/F-04) — status SHU Guardian | `host-healthSnapshot.json` (`payload` + skenario `health-stale`, `health-unconfigured`, `health-disabled`) | `host/diagnosticCapabilities` + `host/healthSnapshot` | READY | Backend live R3 belum tersedia; QA fisik A17 belum dirun (NOT RUN) | Start harness R3 dengan `DSHU_GUARDIAN_STATE_FILE`; verifikasi `capabilities.endpointStates[host/healthSnapshot]=available`; kompakan baris (Waktu sampel, Guardian, RAM MiB, PSI, OOM, Interval); kasus stale dengan `DSHU_GUARDIAN_MAX_AGE_SEC=60` → label Kedaluwarsa + Umur data; kasus unconfigured → `guardian-not-configured` → Unavailable |
| 2 | **SHU Trace** (F-01..F-06) — trace summary | `session-traceSummary.json` (`payload`, `trace-empty`, `trace-disabled`, `trace-unverified-session`, `trace-subagent-event`) | `session/traceSummary` | READY | Sama seperti di atas (R3) | `session/create` dulu → dapat `sessionId` → panggil `session/traceSummary{sessionId}`; pastikan `state` ∈ {empty, disabled, unavailable, ok}; sesi tidak dikenal → `session-observation-failed`/`session-not-found` tanpa memalsukan trace |
| 3 | **Orkestrasi** — orchestration status | `session-orchestrationStatus.json` (`payload`, `orch-session-not-found`, `orch-disabled`, `orch-denied`) | `session/orchestrationStatus` | READY | Sama seperti di atas (R3) | Panggil dengan `sessionId` aktif → `state=ok`, `sessionId` cocok (forTarget); sesi dummy `00000000-…-0000` → `unavailable`/`session-not-found`; F-02 `remote-access/denied` → `DiagnosticErrorKind.ACCESS_DENIED` tanpa membocorkan `error.message` |
| 4 | **Performance reports** (F-03/F-06) — benchmarkSummary | `host-benchmarkSummary.json` (`payload`, `bench-error-zero-pairs`, `bench-negative-pairs`, `bench-unconfigured`, `bench-stale`) | `host/benchmarkSummary` | READY | Sama seperti di atas (R3) | Dengan `DSHU_BENCHMARK_SUMMARY_FILE`; verifikasi `pairs>=1` → Loaded; ubah `pairs=0/-2` → `error`/`benchmark-pairs-invalid` → Failed; konfirmasi secretPath & jalur absolut tidak pernah bocor (assert false terhadap `contains`) |
| 5 | **Session recovery / sesi tidak dikenal** | `session-orchestrationStatus.json` (`orch-session-not-found`), `session-traceSummary.json` (`trace-unverified-session`) | `session/orchestrationStatus`, `session/traceSummary` | READY | Backend live R3 | Buat sesi→tutup→query ulang; pastikan `unavailable`+`session-not-found` untuk sesi yang hilang; pastikan HP tidak menyimpan cache status sesi lama setelah gagal |
| 6 | **Subagent events** — snapshot transkrip subagent | `session-traceSummary.json` (`trace-subagent-event`) + alur `MainScreen.subagentRequest` | `session/traceSummary` + RN subagent | READY | Visual device / R3 | Setelah sesi orkestrasi, verifikasi event `phase: agent:work` muncul di baris Fase; buka panel Details (transkrip subagent) dan pastikan snapshot sesuai sesi aktif |
| 7 | **Reconnect** — host berubah / backoff | Fixture ulang `host-diagnosticCapabilities.json`; alur `ConnectionManager.reconnectIfNeeded`/`KeepAliveWorker` | semua endpoint telemetri | READY | Backend live R3 | Putus koneksi → `isCurrent()=false` → snapshot harus menolak `HOST_CHANGED`; setelah reconnect, `snapshot()` harus membaca ulang capabilities, bukan cache lama; verifikasi token relay tidak kedaluwarsa saat background reconnect |
| 8 | **Endpoint compatibility** — matrix status capabilities | `host-diagnosticCapabilities.json` (semua `_expect.alternates` + skenario `caps-disabled`, `caps-unavailable`, `caps-partial`) | `host/diagnosticCapabilities` | READY | Sama seperti di atas (R3) | Uji mapping: available→Loaded, disabled→Disabled, unavailable→Unavailable, error→Failed, unsupported/hilang→Unsupported; `endpoints:[]` tanpa state → `capabilitiesConfirmedEmpty`; pastikan walau `endpoints` kosong status per-endpoint tetap tampil |
| 9 | **Telemetry kill-switch** — disabled global | `host-diagnosticCapabilities.json` (`caps-disabled`) | semua endpoint telemetri | READY | Sama seperti di atas (R3) | Start harness dengan `DSHU_DIAGNOSTICS_TELEMETRY=0`; cek `endpoints:[]` + `endpointStates` semua `disabled` → tiap kartu "Dinonaktifkan pada host ini." |
| 10 | **Legacy `session/diagnostics` continuity** | `session-diagnostics.json` | `session/diagnostics` (bundle/detail) | READY | Sama seperti di atas (R3) | `call(session/diagnostics, {sessionId, operation:bundle, argument:""})` harus Ok; respons `mode: inspect` dirender; op `detail` tanpa mode tetap sah; op lain tanpa `mode` → MALFORMED_RESPONSE; mode di luar whitelist → ditolak; konfirmasi privasi screenshot (allowDiagnosticsScreenshots && !privacyMode; API key selalu terkunci) |

---

## 2. Jadwal / Urutan Live Test (setelah backend R3 tersedia)

1. **Prep harness**: checkout backend R3 di jalur terisolasi; pastikan `HarnessProcess.available()`
   (harness build tersedia, port bebas). Siapkan file env: `DSHU_GUARDIAN_STATE_FILE`,
   `DSHU_BENCHMARK_SUMMARY_FILE`, `DSHU_BENCHMARK_MAX_AGE_SEC`, `DSHU_DIAGNOSTICS_TELEMETRY`.
2. **Wire conformance (host + eksekusi lokal tanpa device)**:
   `./gradlew :conformance:test --tests 'com.labteto.dshmobile.conformance.DiagnosticsConformanceTest'`
   → cover kasus 1,3,4,5,8,9,10 (kontrak RPC langsung, 4 test method).
3. **Perangkat fisik (QA Samsung A17 5G)**: install `app-github-debug.apk`, pasangkan relay ke
   harness R3; jalankan kasus 1–7 dari UI (tab Server/Diagnostics), terutama reconnect (case 7)
   dan subagent events (case 6).
4. **Kontrol negatif**: ulang skenario F-06 (`pairs=0/-2`) dan stale; catat perbedaan dengan
   allowlist reasoning yang disanitasi.
5. **Close out**: isi kolom hasil tiap baris di atas + referensi bukti run (commit harness,
   run id, screenshot) lalu laporkan ke lead untuk update CHECKPOINT.

Catatan: semua pengujian live masih `BLOCKED` menunggu backend R3 — tidak ada klaim PASS di
matriks ini; seluruh status `READY` hanya berarti "sisi klien dan fixture siap".

---

## 3. Konsumsi Fixture (konvensi)

- Nama file: `host-*.json` / `session-*.json` di `conformance/fixtures/`.
- Tiap file `_meta.label = "SYNTHETIC-FIXTURE-A06"`; payload kanonik di `payload`; hasil
  ekspektasi di `_expect`; variasi negatif/nyata di `scenarios[]`.
- `session/*` membutuhkan substitusi `<SESSION_ID>` dengan id sesi aktif saat eksekusi
  (karena klien memvalidasi `sessionId` == sesi aktif via `forTarget`).
- Status ekspektasi memakai vocab `disabled/unavailable/loaded/stale` sesuai mapping
  `toTelemetryEndpointResult` (empty→Empty, error→Failed).
