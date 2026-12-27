# Kontrak Catatan Perubahan & Release Notes SHU v1.0

Dokumen ini mendefinisikan format bersama, aturan penulisan, sumber kebenaran tunggal (*Single Source of Truth*), dan alur siklus hidup catatan perubahan untuk ekosistem SHU (DeepSHU APK, DSHU backend/runtime, SHU-Trace, dan SHU-Server-Guardian).

## Prinsip Utama

1. **Berbasis bukti**: setiap catatan wajib merujuk commit, diff, issue, log uji, atau artifact yang benar-benar ada. Dilarang mengarang fitur, penyebab, atau hasil tes.
2. **Bahasa Indonesia sebagai utama**: terjemahan yang sudah ada pada repositori (misalnya 12 locale di DeepSHU APK, `README.md` Inggris, atau `docs/*.zh.md` pada DSHU backend) dipertahankan dan tidak dihapus.
3. **Satu fakta, satu sumber**:
   - **DeepSHU APK**: `app/src/main/assets/patch_history.json` adalah sumber data terstruktur lokal/offline yang dibaca aplikasi; `CHANGELOG.md` tetap menjadi ringkasan historis repo dan disinkronkan melalui pemeriksaan `tools/patch-history/validate_patch_history.py --check-gradle --check-changelog`. Koordinat versi (`VERSION_NAME`, `VERSION_CODE`), flavor (`DISTRIBUTION`), serta identitas kandidat (`BUILD_CANDIDATE_ID`, `GIT_COMMIT`, `GIT_WORKTREE_STATE`) berasal dari `app/build.gradle.kts` / `BuildConfig` saat kompilasi.
   - **Runtime SHU (`deepseek-harness-uncensored-id`, `SHU-Trace`, `SHU-Server-Guardian`)**: `CHANGELOG.md` di root repo adalah sumber tunggal catatan perubahan. Tidak boleh membuat dua file changelog yang saling bertentangan.
4. **Bedakan tahap siklus hidup dan status secara eksplisit**:
   - `WIP` + `committed`: pekerjaan masih berlangsung di branch lokal/kerja dan belum siap QA;
   - `QA` + `pushed`: kandidat sudah di-push untuk diuji pada SHA tertentu (belum selesai uji atau menunggu audit);
   - `QA` / `PARTIAL` / `BLOCKED` / `FAIL` + `tested`: sudah diuji pada SHA kandidat tertentu; status mencerminkan hasil uji aktual;
   - `STABLE` + `released`: **hanya** boleh dipakai setelah tag/release benar-benar diterbitkan atas otorisasi Timo, audit independen Luna & cross-audit ChatGPT selesai, dan `tests.failed` kosong. Dilarang memberi label `STABLE` hanya karena build sukses.
5. **Identitas build tanpa menebak & anti self-reference**:
   - Entri `deepshu-apk` wajib memiliki `buildId` unik dan `distributions` (`["github"]`, `["play"]`, atau `["github", "play"]`) agar kandidat dengan `versionName` dan `versionCode` sama tetap dibedakan.
   - Jika `BUILD_CANDIDATE_ID` kosong/tidak tersedia (`UNAVAILABLE`), terjadi duplikasi/konflik commit (`AMBIGUOUS`), atau build berasal dari working tree lokal berubah (`MODIFIED_WORKTREE`), layar "Yang Baru" wajib menampilkan status tersebut secara jujur dan tidak mengklaim catatan kandidat lain sebagai APK terpasang.
   - Jangan menaruh hash SHA-256 sebuah arsip/APK atau `commitSha` milik commit yang memodifikasi `patch_history.json` itu sendiri di dalam `patch_history.json` (anti self-reference). `commitSha` hanya diisi untuk entri historis yang SHA-nya sudah final sebelumnya. Catat checksum artifact final di luar arsip (`SHA256SUMS.txt` / body GitHub Release).
6. **Privasi dan keamanan**: dilarang memasukkan token, API key, kredensial, alamat sensitif, path pribadi mesin operator, data sesi, atau prompt pribadi ke changelog, asset APK, screenshot, atau release notes.
7. **Tidak menghapus sejarah lama**: entri lama tidak dihapus. Bila bukti historis tidak lengkap, tandai `UNKNOWN` atau `NOT VERIFIED` dan jangan merekonstruksi fakta.
8. **Guardian tetap monitoring-only**: catatan perubahan dan pemeriksaan pipeline tidak boleh menambahkan blocking guard atau admission controller berbasis Guardian.

## Field Wajib per Entri

| Field | Tipe | Deskripsi |
| --- | --- | --- |
| `component` | string | Nama komponen (`deepshu-apk`, `dshu-backend`, `shu-trace`, `shu-server-guardian`). |
| `version` | string | Versi produk/kandidat (contoh: `0.25.0`, `0.2.3-alpha.4`, `0.1.0`). |
| `versionCode` | int / null | Wajib untuk `deepshu-apk` (sesuai `app/build.gradle.kts`), `null` atau diabaikan di runtime lain. |
| `buildId` | string | Wajib dan unik untuk `deepshu-apk` (cocok dengan `BuildConfig.BUILD_CANDIDATE_ID`). |
| `distributions` | string[] | Wajib untuk `deepshu-apk` (`["github"]`, `["play"]`, atau `["github", "play"]`). |
| `commitSha` | string | Opsional untuk entri historis (40 hex lowercase); kosong pada kandidat yang sedang dibangun agar bebas self-reference. |
| `candidateLabel` | string | Label kandidat / tag / branch (contoh: `feat/integrate-f01-f04-patch-history-build-id`). |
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
