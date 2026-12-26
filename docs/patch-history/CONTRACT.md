# Kontrak Catatan Perubahan & Release Notes SHU v1.0

Dokumen ini mendefinisikan format bersama, aturan penulisan, sumber kebenaran tunggal (*Single Source of Truth*), dan alur siklus hidup catatan perubahan untuk ekosistem SHU (DeepSHU APK, DSHU backend/runtime, SHU-Trace, dan SHU-Server-Guardian).

## Prinsip Utama

1. **Berbasis bukti**: setiap catatan wajib merujuk commit, diff, issue, log uji, atau artifact yang benar-benar ada. Dilarang mengarang fitur, penyebab, atau hasil tes.
2. **Bahasa Indonesia sebagai utama**: terjemahan yang sudah ada pada repositori (misalnya 12 locale di DeepSHU APK, `README.md` Inggris, atau `docs/*.zh.md` pada DSHU backend) dipertahankan dan tidak dihapus.
3. **Satu fakta, satu sumber**:
   - **DeepSHU APK**: `app/src/main/assets/patch_history.json` adalah sumber data terstruktur lokal/offline yang dibaca aplikasi; `CHANGELOG.md` tetap menjadi ringkasan historis repo dan disinkronkan melalui pemeriksaan `tools/patch-history/validate_patch_history.py`. Nilai versi rilis berasal dari `DSH_VERSION_NAME` / `app/build.gradle.kts` (`BuildConfig.VERSION_NAME` & `BuildConfig.VERSION_CODE`).
   - **Runtime SHU (`deepseek-harness-uncensored-id`, `SHU-Trace`, `SHU-Server-Guardian`)**: `CHANGELOG.md` di root repo adalah sumber tunggal catatan perubahan. Tidak boleh membuat dua file changelog yang saling bertentangan.
4. **Bedakan tahap siklus hidup secara eksplisit**:
   - `committed`: sudah di-commit di branch lokal/kerja;
   - `pushed`: kandidat sudah di-push ke branch remote;
   - `tested`: sudah diuji pada SHA kandidat tertentu;
   - `released`: benar-benar dirilis atau dipasang pada runtime setelah otorisasi Timo.
5. **Status jujur**: gunakan tepat salah satu label `WIP`, `QA`, `PARTIAL`, `BLOCKED`, `FAIL`, atau `STABLE`. Dilarang memberi label `STABLE` hanya karena build sukses.
6. **Tidak ada self-reference checksum**: jangan menaruh hash SHA-256 sebuah arsip/APK di dalam arsip/APK yang sama. Catat checksum artifact yang sudah ada sebelumnya atau di luar arsip (misalnya `SHA256SUMS` / body GitHub Release).
7. **Privasi dan keamanan**: dilarang memasukkan token, API key, kredensial, alamat sensitif, path pribadi mesin operator, data sesi, atau prompt pribadi ke changelog, asset APK, screenshot, atau release notes.
8. **Tidak menghapus sejarah lama**: entri lama tidak dihapus. Bila bukti historis tidak lengkap, tandai `UNKNOWN` atau `NOT VERIFIED` dan jangan merekonstruksi fakta.
9. **Guardian tetap monitoring-only**: catatan perubahan dan pemeriksaan pipeline tidak boleh menambahkan blocking guard atau admission controller berbasis Guardian.

## Field Wajib per Entri

| Field | Tipe | Deskripsi |
| --- | --- | --- |
| `component` | string | Nama komponen (`deepshu-apk`, `dshu-backend`, `shu-trace`, `shu-server-guardian`). |
| `version` | string | Versi produk/kandidat (contoh: `0.25.0`, `0.2.3-alpha.4`, `0.1.0`). |
| `versionCode` | int / null | Wajib untuk `deepshu-apk` (sesuai `app/build.gradle.kts`), `null` atau diabaikan di runtime lain. |
| `candidateLabel` | string | Label kandidat / tag / branch (contoh: `feat/patch-history-release-notes`). |
| `date` | string | Tanggal ISO-8601 `YYYY-MM-DD`. |
| `status` | enum | `WIP` \| `QA` \| `PARTIAL` \| `BLOCKED` \| `FAIL` \| `STABLE`. |
| `stage` | enum | `committed` \| `pushed` \| `tested` \| `released`. |
| `summary` | string | Ringkasan singkat ramah pengguna (Bahasa Indonesia). |
| `summaryEn` | string (opsional) | Ringkasan singkat Bahasa Inggris untuk fallback locale non-Indonesia. |
| `added` | string[] | Daftar perubahan yang ditambahkan. |
| `fixed` | string[] | Daftar perbaikan bug atau regresi. |
| `changed` | string[] | Daftar perubahan perilaku, UI, atau konfigurasi. |
| `impact` | string | Dampak bagi pengguna akhir atau operator. |
| `knownIssues` | string[] | Keterbatasan dan masalah yang masih terbuka. |
| `tests` | object | `{ "passed": [], "failed": [], "notRun": [], "blocked": [] }`. |
| `evidence` | object | `{ "branch": "", "baseCommit": "", "commits": [], "ciRuns": [], "issues": [], "note": "" }`. |
| `artifacts` | object[] | Daftar artifact yang benar-benar ada: `{ "name": "", "target": "", "sha256": "" }`. Kosong bila belum ada artifact final. |

## Alur Kerja Patch Belum Dirilis → Kandidat QA → Release

1. Saat patch terintegrasi di branch kerja, tambahkan entri baru pada status `WIP` dan stage `committed` (atau perbarui entri kandidat yang sedang aktif di bagian atas `Unreleased` / `entries`).
2. Saat kandidat di-push untuk pengujian, ubah `stage` menjadi `pushed` dan catat branch serta SHA dasar/rujukan.
3. Setelah pengujian pada SHA kandidat selesai, perbarui `tests` (`passed`, `failed`, `notRun`, `blocked`) dan `status` (`QA`, `PARTIAL`, `BLOCKED`, atau `FAIL` sesuai bukti). Jangan menggunakan hasil tes dari SHA lain.
4. Saat menyiapkan GitHub Release/pre-release (hanya atas otorisasi Timo), salin catatan terverifikasi ke `.github/release_notes_template.md`, lampirkan artifact beserta `SHA256SUMS` di luar arsip, lalu tandai `stage: "released"` setelah benar-benar terbit. Status `STABLE` hanya boleh diberikan setelah audit independen, cross-audit, dan persetujuan Timo.

## Aturan Pengecualian Otomasi

Pemeriksaan otomatis catatan perubahan bertujuan menjaga konsistensi format dan kelengkapan — bukan memblokir pekerjaan pengguna di runtime.

Perubahan yang **dikecualikan** dari kewajiban entri catatan perubahan produk:
- dokumentasi murni (`docs/**`, `*.md` kecuali bila mengubah kontrak perilaku);
- test-only (`tests/**`, `*Test.kt`, `*.spec.ts`);
- pemeliharaan komentar atau format tanpa mengubah perilaku pengguna.

Bila perubahan menyentuh kode produk (`app/src/main/**`, `sharedUi/src/**`, `core/src/**`), pengembang/agen harus memperbarui `app/src/main/assets/patch_history.json` dan `CHANGELOG.md` pada branch yang sama.
