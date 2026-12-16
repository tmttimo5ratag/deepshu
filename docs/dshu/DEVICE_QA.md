# DEVICE QA — DeepSHU Mobile

Checklist pengujian manual di perangkat Android untuk build `github` debug.

Status yang sah: **PASS** (sudah dijalankan di perangkat, ada bukti), **FAIL**, **BLOCKED**, **UNTESTED**.
Dokumen ini **tidak** boleh menyatakan PASS untuk sesuatu yang belum dijalankan di perangkat. Semua
baris di bawah saat ini **UNTESTED**: belum ada pengujian perangkat sejak Putaran F.

- Versi yang diuji: `0.25.0` (fallback `versionName`), `versionCode` 2500.
- applicationId: `com.deepshu.mobile` (release) / `com.deepshu.mobile.debug` (debug).
- Artefak: `app-github-debug.apk` dari artefak CI `deepshu-build` (run `fork-build.yml` terakhir).
- Backend acuan: `tmttimo5ratag/deepseek-harness-uncensored-id` @ `29ec5f30b18beb6350cc1fe69034ac6c53d91e8c`.
- Build yang dipakai untuk QA harus menyebut SHA commit yang diuji, bukan "build terakhir".

## Cara mengambil artefak

```bash
gh run list --repo tmttimo5ratag/deepshu --workflow fork-build.yml -L 5
gh run download <run-id> --repo tmttimo5ratag/deepshu -n deepshu-build -D /tmp/deepshu-qa
sha256sum -c /tmp/deepshu-qa/SHA256SUMS.txt   # dari dalam /tmp/deepshu-qa
adb install -r /tmp/deepshu-qa/app/build/outputs/apk/github/debug/app-github-debug.apk
```

Debug dan release memakai applicationId berbeda, jadi keduanya bisa terpasang berdampingan.

## Checklist

Isi kolom Hasil dengan PASS/FAIL/BLOCKED/UNTESTED, dan Bukti dengan hal yang benar-benar terlihat
(logcat, screenshot, kode error). Jangan mengisi PASS tanpa bukti.

| # | Skenario | Langkah | Harapan | Hasil | Bukti |
|---|---|---|---|---|---|
| 1 | Fresh install | Hapus aplikasi bila ada, `adb install` APK debug, buka | Aplikasi terbuka ke layar koneksi tanpa crash; tidak ada ANR | UNTESTED | — |
| 2 | Koneksi backend | Masukkan URL host DSHU (`https://<host>.ts.net:23333`) + token, sambung | Status CONNECTED; daftar sesi tampil; tidak ada error `capability-unavailable` | UNTESTED | — |
| 3 | Pemilihan preset biasa | Buka sheet preset pada sesi blank, pilih preset non-security | Preset langsung terpasang, sheet tertutup, chip preset berubah | UNTESTED | — |
| 4 | Security confirmation | Buka sheet preset, pilih preset `security` pada host web-profile | Dialog notice muncul, memuat deklarasi dari server; preset belum terpasang | UNTESTED | — |
| 5 | Konfirmasi berhasil | Di dialog notice, tekan "Saya mengerti dan setuju" | Teks "Menunggu waktu baca…" tampil; setelah interval server, preset terpasang dan sheet tertutup | UNTESTED | — |
| 6 | Cancel | Buka notice lagi, tekan "Batal" atau tap di luar dialog | Dialog hilang, preset tidak berubah, tidak ada error tersisa | UNTESTED | — |
| 7 | Retry setelah batal | Pilih preset `security` lagi setelah batal | Notice baru muncul (challenge baru), bukan challenge lama | UNTESTED | — |
| 8 | Double tap konfirmasi | Tekan tombol konfirmasi dua kali cepat | Hanya satu konfirmasi terkirim; tidak ada preset ganda atau error aneh | UNTESTED | — |
| 9 | Session switching | Dengan notice terbuka, ganti ke sesi lain | Notice hilang; konfirmasi tidak bisa menerapkan preset ke sesi baru | UNTESTED | — |
| 10 | Background dan resume | Buka notice, tekan Home, kembali setelah > 1 menit | Dialog masih konsisten; konfirmasi tetap menghormati interval server | UNTESTED | — |
| 11 | Bahasa Indonesia | Set bahasa perangkat ke Indonesia, buka notice | Judul/isi/tombol memakai string Indonesia (`Notice keamanan`, `Batal`, `Saya mengerti dan setuju`) | UNTESTED | — |
| 12 | Bahasa Inggris | Set bahasa perangkat ke Inggris, buka notice | String Inggris (`Security notice`, `Cancel`, `I understand and agree`) | UNTESTED | — |
| 13 | Update checker tanpa release | Buka bagian update aplikasi pada build github debug | Pemeriksaan berjalan ke `tmttimo5ratag/deepshu`; karena belum ada rilis, hasilnya "tidak ada pembaruan" yang informatif — bukan crash, bukan tawaran unduhan rusak | UNTESTED | — |
| 14 | Update checker dengan override debug | Tulis `files/update-feed-override.txt` berisi base feed lokal, buka update | Feed lokal dipakai; unduhan hanya dari host lokal | UNTESTED | — |
| 15 | Koneksi terputus | Putuskan jaringan saat sesi aktif | Status disconnect jelas; aplikasi tidak crash; tidak ada konfirmasi challenge yang di-replay | UNTESTED | — |
| 16 | Pemulihan koneksi | Sambungkan kembali | Baseline ulang; sesi kembali dapat dipakai; notice lama tidak muncul kembali | UNTESTED | — |
| 17 | Preset setelah acknowledged | Setelah konfirmasi sekali, pilih preset `security` lagi di sesi blank baru | Preset langsung terpasang tanpa dialog (acknowledgement berlaku per Host lifetime) | UNTESTED | — |
| 18 | Automation draft dengan preset bergerbang | Buat tugas otomasi yang memakai preset `security` | Draft tetap dibuat pada preset default; tidak gagal total | UNTESTED | — |

## Catatan pengujian

- Skenario 4–9 dan 17 memerlukan host **web-profile** yang benar-benar menuntut acknowledgement
  (`agentPresets/securityEntryState` → `required=true`). Pada host yang tidak menuntutnya, dialog
  tidak akan muncul dan itu perilaku yang benar — catat sebagai "tidak berlaku", jangan FAIL.
- Skenario 13 memerlukan repo tanpa rilis, yang saat ini kondisi sebenarnya (`gh release list`
  kosong).
- Skenario 18 memerlukan fitur automation aktif pada host.

## Riwayat pengujian perangkat

| Tanggal | SHA build | Perangkat | Android | Hasil | Catatan |
|---|---|---|---|---|---|
| — | — | — | — | UNTESTED | Belum ada pengujian perangkat sejak Putaran F |
