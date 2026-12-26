# Identitas Fork DeepSHU

[Beranda](../../README.md) · [English](../../README.en.md) · [Riwayat pengembangan](STATE.md) · [Kompatibilitas backend](COMPATIBILITY.md)

**DeepSHU** adalah kepanjangan dari **Seek Harness Uncensored**. Nama ini mengikuti keluarga proyek SHU. SHUTrace memakai kepanjangan tersendiri, *Seek. Harness. Uncover.* Di DeepSHU pengguna berinteraksi dengan agen lewat ponsel; server tetap menentukan alat, model, izin, dan batas sesi.

Dokumen ini mencatat asal-usul kode, apa yang diubah fork ini, dan apa yang **belum** diverifikasi. Angka pengujian dan status di sini adalah hasil nyata, bukan target.

## Jejak kode

| Komponen | Sumber dan tanggung jawab |
| --- | --- |
| Fork Android | [tmttimo5ratag/deepshu](https://github.com/tmttimo5ratag/deepshu) · cabang kerja [fork/dev](https://github.com/tmttimo5ratag/deepshu/tree/fork/dev) (branch default GitHub) |
| Basis mobile (upstream) | [sorsama/deepseek-harness-mobile pada 9f90da4](https://github.com/sorsama/deepseek-harness-mobile/commit/9f90da4214f0446aaab3486eb310c41d226337af) |
| Backend acuan (DSH-U) | [deepseek-harness-uncensored-id pada 29ec5f3](https://github.com/tmttimo5ratag/deepseek-harness-uncensored-id/commit/29ec5f30b18beb6350cc1fe69034ac6c53d91e8c) · `0.2.3-alpha.4` · diperiksa di [audit protokol](COMPATIBILITY.md) |
| Identitas instalasi | [build Gradle aplikasi](../../app/build.gradle.kts) menetapkan `applicationId` rilis dan akhiran debug; namespace/paket Kotlin sengaja tidak diubah (lihat [audit identitas](AUDIT_IDENTITY.md)) |
| Bahasa | [Sumber daya Indonesia](../../app/src/main/res/values-in) · sebagian teks lanjutan masih berbahasa Inggris |
| Lisensi | [MIT](../../LICENSE) · hak cipta DSH Mobile contributors · [komponen pihak ketiga](../../THIRD_PARTY_NOTICES.md) |

## Yang diubah fork ini

| Area | Kondisi di fork |
| --- | --- |
| Identitas aplikasi | `applicationId` rilis `com.deepshu.mobile`, debug `com.deepshu.mobile.debug`; `namespace` dan paket Kotlin tetap `com.labteto.dshmobile` — sengaja dipertahankan agar tidak ada refactor rename paket global |
| Branding | Label launcher `DeepSHU`; teks "DSH Mobile" dihapus dari sumber aktif (resource 11 locale, Compose resources, file `.kt`, iosApp, harness, docs, template issue) |
| Proguard | Keep-rules mengikuti namespace Kotlin nyata `com.labteto.dshmobile.core.wire.dto`; salah edisi akan merusak serialisasi build release |
| CI | `.github/workflows/fork-build.yml` untuk build fork; run terakhir SUCCESS (`49685742161`) |
| Perilaku protokol | Tidak ada perubahan wire format; aplikasi tetap klien `/api` DSH-U |

Atribusi ke `sorsama` dipertahankan karena kewajiban lisensi dan jejak asal kode. Bukan sisa branding.

## Status distribusi

Belum ada rilis APK yang diunggah (`gh release list` kosong, kondisi per verifikasi terakhir). Halaman [rilis DeepSHU](https://github.com/tmttimo5ratag/deepshu/releases) disiapkan sebagai tempat rilis; selama kosong, unduhan hanya tersedia sebagai artefak GitHub Actions dan harus diberi label **"build uji sementara (bukan rilis stabil)"**.

Tautan unduhan Android DeepSHU sengaja dipisah dari rilis backend DSH-U. Rilis backend berisi server/CLI, bukan APK.

Konfigurasi pemeriksa pembaruan di dalam aplikasi masih merujuk repositori backend. Mengubah tautan dokumentasi tidak mengubah tujuan pemeriksaan di kode. Lihat [audit runtime](AUDIT_RUNTIME.md).

Kode iOS dan shared UI berasal dari proyek awal. Fork ini tidak mengklaim rilis iOS.

## Bukti pengujian

| Uji | Hasil |
| --- | --- |
| `:core:jvmTest` | 1373 test, 0 gagal |
| `:app:testGithubDebugUnitTest` | 1208 test |
| `:app:testPlayDebugUnitTest` | 939 test |
| Conformance protokol | 24/24 |
| Build APK lokal | 3 APK, EXIT=0 |
| CI `.github/workflows/fork-build.yml` | SUCCESS (`49685742161`) |

Rincian perintah dan log ada di [VERIFY_BUILD.md](VERIFY_BUILD.md). Tiga hal yang **belum** terverifikasi dan tidak boleh diklaim lulus:

- Percakapan baru yang dijalankan di perangkat fisik — `UNTESTED`.
- UI konfirmasi untuk security-entry preset — belum ada.
- Unggah rilis APK — belum ada rilis.

## Saat memperbarui fork

1. Catat revisi upstream dan versi backend yang dipakai untuk pengujian.
2. Cocokkan `applicationId`, label, bahasa, dan sumber pembaruan dengan kode yang akan dirilis (namespace Kotlin tetap `com.labteto.dshmobile`).
3. Jalankan [pengujian dan build](BUILD.md), lalu catat hasil aktual — termasuk bagian yang belum diuji.
4. Perbarui README Indonesia dan Inggris; tandai gambar dari proyek asal sampai tersedia tangkapan layar fork yang sudah disamarkan.
5. Jangan hapus atribusi `sorsama` dan [THIRD_PARTY_NOTICES.md](../../THIRD_PARTY_NOTICES.md).
6. Setiap patch yang mengubah kode produk wajib memperbarui `app/src/main/assets/patch_history.json` dan `CHANGELOG.md` mengikuti [Kontrak Catatan Perubahan SHU v1.0](../patch-history/CONTRACT.md), lalu lulus `python3 tools/patch-history/validate_patch_history.py --check-gradle --check-changelog`.
