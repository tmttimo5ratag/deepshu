# ROOT_CAUSE_REPORT — DeepSHU Android Closure v1.1

**Tanggal:** 2026-12-28 (Asia/Jakarta)

## 1. F-05 [LOW] — Field informatif server tidak ditampilkan
- **Gejala:** Kartu Server ("Server" tab pada sheet diagnostik) hanya menampilkan
  nama host, koneksi, mode, dan status per endpoint; tidak menampilkan role,
  mode worker, status monitoring, dan hitungan span/event.
- **Akar masalah:** `DiagnosticsModel.kt` hanya memetakan status per-endpoint
  (`endpointStates`) dan hasil telemetri ke `TelemetrySnapshotResult(endpoints)`;
  tidak ada jalur yang membaca field informatif dari body `host/diagnosticCapabilities`.
- **Perbaikan:** tambah whitelist key informatif + helper `informativeServerFacts()`,
  field `serverFacts`, dan render di `DiagnosticsServer`. Whitelist mencegah bocornya
  secret; sanitasi `sanitizeSingleLine(..., 80)`.
- **Bukti:** `DiagnosticsServerFactsTest` 6/6 PASS.

## 2. Regresi — Scroll jank pada daftar subagent
- **Gejala:** Laporan pengguna lama mencatat lag/scroll pada daftar subagent saat
  anak mengirim respons streaming.
- **Akar masalah:** `SheetSubagents.kt` memakai `LazyColumn.items(nodes, key=...)`
  tanpa `contentType`. Key sudah stabil (identitas attempt baris provisional), tetapi
  tanpa contentType LazyColumn tidak memiliki petunjuk layout kasar sehingga baris
  streaming dapat di-recycle dengan ukuran kartu yang berbeda-beda → jank.
- **Perbaikan:** tambah `contentType = ::subagentTranscriptContentType` yang memberi
  kelas layout `stream/user/tool/event` sesuai bentuk key. Perilaku streaming placeholder
  terjaga; test androidTest `SubagentTranscriptLazyListTest` tetap kompatibel (tidak diubah).
- **Bukti:** kompilasi seluruh `:app` lolos (suite 1301 tests hijau); blokir jank
  visual nyata `NOT VERIFIED` tanpa device (perlu QA fisik).

## 3. F-07 [MEDIUM] — Divergensi origin/fork/dev (pencatatan)
- **Gejala:** commit `0d96a4e`, `a99666b`, `61092f4` ada di `origin/fork/dev` tetapi
  tidak digabung ke kandidat.
- **Akar masalah:** keputusan alur branch (fork/dev vs kandidat release).
- **Keputusan closure:** TIDAK melakukan merge otomatis; didokumentasikan sebagai
  temuan terbuka dan keputusan pemilik. Bukan bagian perubahan source kandidat ini.
