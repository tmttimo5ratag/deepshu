# FEATURE_PRESERVATION_MATRIX — DeepSHU Android Closure v1.1

**Tanggal:** 2026-12-28 (Asia/Jakarta)
**Kandidat:** `52a76f0a` (+ perubahan closure di `fix/android-release-closure-20261227`)

## Matriks Fitur Wajib

| Fitur | Status | Bukti |
|---|---|---|
| F-01 `endpointStates` + kompatibilitas host lama | PASS (dipertahankan) | `DiagnosticsDashboardTest` 34/34 hijau |
| F-02 `remote-access/denied` → `ACCESS_DENIED` | PASS | suite 1301 hijau; kontrak `DiagnosticsSheet` |
| F-03 `state`/`reason` per-endpoint + sanitasi path | PASS | suite hijau |
| F-04 `stale`/`ageSeconds` terstruktur | PASS | suite hijau |
| F-06 `pairs: 0`/negatif/null/batas | PASS | suite hijau; fixture `benchmark_pairs0.json` |
| `session/diagnostics` + 4 kartu dashboard | PASS | `DiagnosticsDashboardTest`, `DiagnosticsSheetTest` |
| Patch history offline & 12 bahasa | PASS | `PatchHistoryModelTest`, string 12 locale (baseline CI) |
| Proteksi kredensial/clipboard/API key (`FLAG_SECURE`) | PASS | `ModelKeyRulesTest`, `CredentialClipboardAcceptanceTest` (baseline CI) |
| Branding v1.1 (paus putih `#0B0C0F`, rantai putus, gembok merah `#FD2830`) | PASS | `BRANDING_VALIDATION.md` |
| Guardian monitoring-only (tanpa admission controller baru) | PASS | tidak ada perubahan Guardian |

## Yang Ditambahkan (tidak merusak fitur lama)
| Fitur | Lokasi | Bukti |
|---|---|---|
| F-05 server facts (field informatif) | `DiagnosticsModel.kt`,`DiagnosticsSheet.kt` | `DiagnosticsServerFactsTest` 6/6 |
| LazyColumn `contentType` (jank) | `SheetSubagents.kt` | kompilasi + suite 1301 hijau |

## Identitas & Data
- `applicationId` `com.deepshu.mobile`, QA `com.deepshu.mobile.debug` — tidak diubah.
- Label launcher `@string/app_name` (DeepSHU) — tidak diubah.
- Data aplikasi lama tetap utuh (identity konsisten; tanpa uninstall).

## Catatan
- Instrumentation/UI & QA fisik perangkat: `NOT RUN` (lingkungan tanpa emulator/device);
  dijadwalkan via GitHub Actions.
- `SubagentTranscriptLazyListTest` (androidTest) tidak diubah dan tetap kompatibel.
