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

## Paket siap instal (Putaran H)

Paket ada di `~/DEEPSHU-DEVICE-QA/` — di luar repository, tidak ikut ter-commit:

| Berkas | Isi |
|---|---|
| `DeepSHU-debug.apk` | artefak CI apa adanya, SHA256 dicatat di `SHA256SUMS` |
| `DeepSHU-debug-localcert.apk` | byte yang sama, ditandatangani ulang dengan debug keystore PC ini |
| `SHA256SUMS` | checksum kedua APK |
| `BUILD-INFO.md` | applicationId, versi, SDK, ukuran, SHA256, sertifikat, commit, URL run CI |
| `INSTALL-ID.md` | cara memasang, konflik signature, rollback |
| `DEVICE-QA-ID.md` | kartu identitas sesi pengujian |
| `KNOWN-ISSUES.md` | temuan terverifikasi sebelum pengujian perangkat |

**Konflik signature (terukur, bukan dugaan).** APK debug dari runner CI ditandatangani dengan
kunci debug milik runner itu (`8ebcd17d…` untuk run `49884630143`), sedangkan build debug lokal
memakai `~/.android/debug.keystore` (`13021c8c…`). Kunci runner berputar setiap run:
`49857338376` → `24eda341…`, `49880731994` → `e1be29f5…`, `49884630143` → `8ebcd17d…`. Jadi APK
debug dari dua run CI yang berbeda pun tidak bisa saling memperbarui. Kalau di HP sudah ada build debug lokal, `adb install` APK CI akan gagal
`INSTALL_FAILED_UPDATE_INCOMPATIBLE`. Pakai `DeepSHU-debug-localcert.apk` untuk memperbarui tanpa
menghapus data, atau lakukan instalasi bersih bila data lama memang tidak dibutuhkan. Detail di
`INSTALL-ID.md` §2B.

**Baris sponsor.** Sejak Putaran H, Settings → About tidak lagi menampilkan baris "Sponsor on
GitHub": halaman `github.com/sponsors/deepseek-harness-uncensored-id` menjawab 404 dan
`openUri` gagal senyap. Ini perilaku yang benar, jangan dicatat sebagai FAIL.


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

## Skenario Putaran I

Sebelas skenario baru untuk kemampuan yang ditambahkan pada Putaran I. Semua **UNTESTED**.

| # | Skenario | Langkah | Harapan | Hasil | Bukti |
|---|---|---|---|---|---|
| 19 | Nama mode khusus | Buka sheet preset | `Reverse Engineering mode`, `Security mode`, `Writing mode` tampil bernama, bukan id mentah (`reverse`) | UNTESTED | — |
| 20 | Mode aktif sepanjang sesi | Mulai sesi, kirim satu pesan, lihat chip mode | Chip tetap menampilkan nama mode; sheet yang dibuka menyatakan mode terkunci dan alasannya | UNTESTED | — |
| 21 | Default sesi baru | Di sheet preset, ubah "Mode untuk sesi baru" | Pilihan tersimpan; tidak hilang setelah aplikasi ditutup; host yang tidak mendukung tidak menampilkan bagian itu | UNTESTED | — |
| 22 | Empat subagent aktif | Jalankan empat subagent pada sesi yang sama | Subjudul "Bekerja: 4 dari 8"; empat baris terbaca tanpa overflow di layar 360 dp | UNTESTED | — |
| 23 | Subagent tanpa timing | Buka sheet subagent pada host yang tidak menerbitkan `subagentTiming` | Baris tanpa durasi, tanpa "1970", tanpa persentase karangan | UNTESTED | — |
| 24 | Reconnect memuat ulang mode dan batas | Putuskan jaringan saat sesi aktif, sambungkan kembali | Roster mode dan batas subagent dimuat ulang; nilai basi dari host sebelumnya tidak tertinggal | UNTESTED | — |
| 25 | Resume sesi lama | Buka sesi lama dari drawer | Mode yang dipakai benar; subjudul subagent dari data baru | UNTESTED | — |
| 26 | Token limit | Capai batas token pada host | Pesan batas tercapai tampil; tidak ada persentase palsu | UNTESTED | — |
| 27 | Timeout | Biarkan permintaan melewati batas waktu | Pesan timeout jelas, ada tawaran coba lagi, tidak ada retry tanpa batas | UNTESTED | — |
| 28 | Updater tanpa rilis | Menu update, "Periksa sekarang" | "Belum ada rilis yang diterbitkan" — bukan "GitHub tidak bisa dijangkau" | UNTESTED | — |
| 29 | Pemeriksaan otomatis tidak berulang | Buka-tutup aplikasi beberapa kali | Pemeriksaan otomatis tidak berjalan setiap kembali ke foreground | UNTESTED | — |

## Riwayat pengujian perangkat

| Tanggal | SHA build | Perangkat | Android | Hasil | Catatan |
|---|---|---|---|---|---|
| — | — | — | — | UNTESTED | Belum ada pengujian perangkat sejak Putaran F |
