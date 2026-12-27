# WORKER_A_REPORT — F-05 + Regresi LazyColumn

- **Worker**: A (subagent `agent-3`)
- **Branch**: `fix/android-release-closure-20261227` (baseline `52a76f0a`)
- **Dir tanggal**: 2026-12-28 (Asia/Jakarta)
- **Lingkungan**: worktree `/home/timo/deepshu-android-closure-20261227`; repo sumber tidak disentuh; tanpa push/merge.

---

## Ringkasan

Tugas 1 (F-05, field informatif server) **PASS** — model, UI, dan test baru selesai dan terverifikasi.
Tugas 2 (regresi, pilihan a — `SheetSubagents.kt`) **PASS** — `LazyColumn` kini memakai `key` stabil + `contentType`; test androidTest yang sudah ada tetap kompatibel (tidak dimodifikasi karena di luar scope file yang diizinkan, lihat bagian catatan).

## File yang diubah

| File | Perubahan |
|---|---|
| `app/src/main/java/com/labteto/dshmobile/ui/screens/main/DiagnosticsModel.kt` | **F-05** — tambah `SERVER_FACT_LABELS` (whitelist 6 key), `MAX_SERVER_FACT_LENGTH`, helper `JsonObject.informativeServerFacts()`, field baru `TelemetrySnapshotResult.serverFacts: List<Pair<String,String>>`; isi di `snapshot()` dari body `host/diagnosticCapabilities`. |
| `app/src/main/java/com/labteto/dshmobile/ui/screens/main/DiagnosticsSheet.kt` | **F-05** — `DiagnosticsServer` render `serverFacts` sebagai daftar `key · value` di bagian atas item pertama, hanya bila `serverFacts` tidak kosong. |
| `app/src/main/java/com/labteto/dshmobile/ui/screens/main/SheetSubagents.kt` | **Regresi a** — tambah `contentType = ::subagentTranscriptContentType` pada `items(...)` (key stabil `subagentTranscriptItemKey` sudah ada), helper baru `subagentTranscriptContentType`, komentar alasan. Import subtipe `ChatNode` ditambah. |
| `app/src/test/java/com/labteto/dshmobile/ui/screens/main/DiagnosticsServerFactsTest.kt` | **Baru** — 6 test fixture sintetis berlabel `SYNTHETIC-FIXTURE`. |
| `docs/closure/evidence/a02a03/WORKER_A_REPORT.md` | Ini. |

## Ringkasan diff (inti)

- **DiagnosticsModel.kt**
  - `SERVER_FACT_LABELS = { role→Peran, isWorker→Mode worker, monitoringOnly→Hanya pemantauan, spanCount→Span, eventCount→Event, status→Status }`.
  - `informativeServerFacts()`: baca dari objek `fields` (helper `facts()`), fallback ke root body; pakai `JsonObject.field()` (contentOrNull serialization 1.7.3 mengembalikan string untuk angka/boolean, hanya `JsonNull` → null); sanitasi via `sanitizeSingleLine(..., 80)`. Hanya key whitelist yang dibaca → tidak ada kebocoran secret.
  - `snapshot()`: `val serverFacts = capsBody.informativeServerFacts()` dihitung setelah validasi body, dipasang pada jalur `capabilitiesConfirmedEmpty` dan jalur akhir. Default `emptyList()` → tidak mengubah perilaku F-01..F-04/F-06.
- **DiagnosticsSheet.kt**: `snapshot?.serverFacts?.takeIf { isNotEmpty() }` → `Column` berisi header "Fakta server" lalu baris `"$key · $value"`, diletakkan di item pertama sebelum tombol "Periksa dukungan host".
- **SheetSubagents.kt**: `items(nodes, key = ::subagentTranscriptItemKey, contentType = ::subagentTranscriptContentType)`; helper menghasilkan kelas layout kasar `stream`/`user`/`tool`/`event` yang mencerminkan bentuk key (baris streaming provisional tidak berbagi ukuran dengan baris event, sehingga recycling item stabil → scroll jank berkurang).

## Verifikasi aktual

Dijalankan (offline, JDK 17.0.21.1+2, ANDROID_HOME `/home/timo/tools/android-sdk`):

```
./gradlew :app:testGithubDebugUnitTest --tests "*DiagnosticsServerFactsTest*" --offline -q
```
- **EXIT_CODE=0**
- Report: `app/build/test-results/testGithubDebugUnitTest/TEST-...DiagnosticsServerFactsTest.xml`
- **tests=6 skipped=0 failures=0 errors=0** — PASS

```
./gradlew :app:testGithubDebugUnitTest --tests "*DiagnosticsDashboardTest*" --offline -q
```
- **EXIT_CODE=0**
- Report: `...DiagnosticsDashboardTest.xml`
- **tests=34 skipped=0 failures=0 errors=0** — PASS (regresi F-01..F-04 tetap hijau)

Kompilasi seluruh source `:app` (debug/githubDebug) + test source ikut diverifikasi oleh kedua proses gradle di atas (filter `--tests` tetap meng-compile seluruh source set), jadi perubahan `SheetSubagents.kt` ikut lolos kompilasi.

## Catatan & langkah berikut

- `SubagentTranscriptLazyListTest` ada di `app/src/androidTest/...` dan **tidak dimodifikasi** (di luar daftar file yang diizinkan Worker A). Test itu memvalidasi virtualisasi list (`visibleItemsInfo.size < count`), yang tidak terpengaruh oleh penambahan `contentType` (semua node fixture berjenis `user`). Bila tim ingin, jalankan sebagai instrumented/androidTest pada API level CI yang ada (butuh device/emulator, bukan jalur unit-test lokal).
- Tidak ada perubahan di luar file scope; `git status` perlu dicek oleh thread utama sebelum lanjut batch berikutnya.

## Status per tugas

- **Tugas 1 (F-05)** — PASS (implementasi + UI + 6 unit test hijau)
- **Tugas 2 (regresi a, SheetSubagents)** — PASS (contentType + comment; key stabil sudah ada; kompatibel dengan androidTest)
- **Verifikasi build** — PASS (exit 0, 0 failure/error)
