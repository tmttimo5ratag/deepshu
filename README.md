<p align="center">
  <img src="docs/images/banner.jpg" alt="DeepSHU: harness pemrograman AI di ponsel Anda" width="100%">
</p>

<h1 align="center">DeepSHU</h1>

<p align="center"><strong>Seek · Harness · Uncensored</strong><br>
Pantau sesi, periksa perubahan, dan setujui perintah agen dari ponsel.</p>

<p align="center">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-JVM-7F52FF?style=flat-square">
  <img alt="MIT" src="https://img.shields.io/badge/license-MIT-blue?style=flat-square">
  <a href="https://github.com/tmttimo5ratag/deepshu/actions/workflows/fork-build.yml"><img alt="CI fork" src="https://img.shields.io/github/actions/workflow/status/tmttimo5ratag/deepshu/fork-build.yml?branch=fork%2Fdev&style=flat-square"></a>
  <a href="https://github.com/tmttimo5ratag/deepshu/releases"><img alt="Halaman rilis" src="https://img.shields.io/badge/rilis-unduh%20APK-2F81F7?style=flat-square"></a>
</p>

<p align="center">
  <b>Bahasa Indonesia</b> ·
  <a href="README.en.md">English</a> ·
  <a href="README.zh-CN.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a> ·
  <a href="README.es.md">Español</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.th.md">ไทย</a> ·
  <a href="docs/dshu/FORK.md">Identitas fork</a> ·
  <a href="https://github.com/tmttimo5ratag/deepshu/issues">Laporkan bug</a>
</p>

## Tentang DeepSHU

**DeepSHU** adalah klien Android untuk mengendalikan agen pemrograman yang berjalan di komputer Anda. Mulai tugas di meja kerja, lalu buka sesi yang sama di ponsel. Saat agen meminta persetujuan, Anda membaca perintahnya lebih dulu sebelum memutuskan apakah agen boleh melanjutkan.

Ini fork komunitas independen: identitas aplikasi, paket, kanal rilis, dan dokumentasinya dikelola sendiri di `tmttimo5ratag/deepshu`. Atribusi ke proyek asal tetap utuh dan tidak dihapus.

## Identitas

| Komponen | Repositori | Keterangan |
| --- | --- | --- |
| Aplikasi Android DeepSHU | [tmttimo5ratag/deepshu](https://github.com/tmttimo5ratag/deepshu) | Branch kerja `fork/dev` (default di GitHub). applicationId `com.deepshu.mobile`, debug `com.deepshu.mobile.debug`. |
| Server pendamping DSH-U | [tmttimo5ratag/deepseek-harness-uncensored-id](https://github.com/tmttimo5ratag/deepseek-harness-uncensored-id) | Harness yang dijalankan di komputer. Basis yang diperiksa: versi `0.2.3-alpha.4`, SHA `29ec5f30b18beb6350cc1fe69034ac6c53d91e8c`. |
| Proyek asal (upstream) | [sorsama/deepseek-harness-mobile](https://github.com/sorsama/deepseek-harness-mobile) | Basis fork, SHA `9f90da4214f0446aaab3486eb310c41d226337af`. Lisensi MIT. |
| Namespace kode Kotlin | — | Tetap `com.labteto.dshmobile`. Namespace internal tidak diubah walau applicationId baru. |

Aplikasi dan server adalah dua artefak terpisah: memasang APK baru tidak mengubah versi harness, dan memperbarui harness tidak memerlukan APK baru.

## Keunggulan dan perbedaan fork

Kemampuan inti tetap sama seperti klien asal: percakapan yang mengalir dengan alasan dan blok kode, persetujuan perintah, pertanyaan agen, tinjauan rencana, daftar sesi dan subagen, tab Trajectory, terminal di komputer harness, pratinjau berkas, notifikasi saat giliran selesai, serta tema terang/gelap dengan warna aksen pilihan.

Yang membedakan fork ini:

- **Identitas Android sendiri.** Cari nama **DeepSHU** di ponsel. Paket rilis memakai `com.deepshu.mobile`, paket debug memakai `com.deepshu.mobile.debug`, sehingga bisa berdampingan dengan aplikasi asal.
- **Dokumentasi berbahasa Indonesia sebagai halaman utama.** README ini adalah acuan utama; [README.en.md](README.en.md) menyediakan versi Inggris dengan fakta yang sama.
- **Rilis dipisah dari backend.** Unduhan Android DeepSHU hanya dari [rilis repositori fork](https://github.com/tmttimo5ratag/deepshu/releases). Rilis backend DSH-U diambil dari repositori backend, bukan dari halaman ini.
- **Koneksi ke DSH-U.** Aplikasi menangani tautan masuk yang dicetak server dan memulihkan sesi yang sudah ada. Lihat [catatan kompatibilitas](docs/dshu/COMPATIBILITY.md) untuk versi yang diperiksa.
- **Runtime lokal nonaktif secara bawaan.** Unduhan otomatis harness di dalam aplikasi dimatikan pada konfigurasi ini; panduan "sekali ketuk" dari proyek asal tidak berlaku di sini.
- **CI fork sendiri.** Workflow [`.github/workflows/fork-build.yml`](https://github.com/tmttimo5ratag/deepshu/actions/workflows/fork-build.yml) membangun APK di repositori fork.

## Arsitektur

```mermaid
flowchart LR
  subgraph P["Ponsel Android"]
    A["DeepSHU<br/>com.deepshu.mobile"]
  end
  subgraph K["Komputer"]
    B["DSH-U<br/>dsh web (harness)"]
    C["Sesi dan subagen"]
    D["Terminal dan berkas proyek"]
  end
  E["Penyedia model"]

  A <-->|"USB: adb reverse"| B
  A <-->|"Jaringan privat: Tailscale / LAN"| B
  B --> C
  B --> D
  C --> E
```

Batas subagen, pilihan model, dan anggaran token ditentukan oleh konfigurasi server. Mengganti APK hanya mengubah klien, bukan batas tersebut.

## Tangkapan layar

<table>
  <tr>
    <td align="center"><img src="docs/images/home.png" width="200" alt="Layar koneksi dengan alamat harness terisi"></td>
    <td align="center"><img src="docs/images/chat.png" width="200" alt="Balasan yang mengalir saat bilah atas menampilkan Working"></td>
    <td align="center"><img src="docs/images/trajectory.png" width="200" alt="Tab Trajectory berisi seluruh pemanggilan alat"></td>
    <td align="center"><img src="docs/images/sessions.png" width="200" alt="Daftar sesi diurutkan menurut pembaruan terakhir"></td>
  </tr>
  <tr>
    <td align="center">Tempel tautan dari server, lalu tersambung.</td>
    <td align="center">Balasan mengalir, pemanggilan alat dilipat.</td>
    <td align="center">Setiap pemanggilan alat, per giliran.</td>
    <td align="center">Lihat apa yang berjalan dan menunggu Anda.</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/subagent.png" width="200" alt="Transkrip subagen beserta temuannya"></td>
    <td align="center"><img src="docs/images/terminal.png" width="200" alt="Terminal di komputer harness"></td>
    <td align="center"><img src="docs/images/session-info.png" width="200" alt="Panel rincian sesi, model, dan konteks"></td>
    <td align="center"><img src="docs/images/preview.png" width="200" alt="Pratinjau README layar penuh"></td>
  </tr>
  <tr>
    <td align="center">Baca hasil subagen, kirim lanjutan.</td>
    <td align="center">Shell nyata di komputer harness.</td>
    <td align="center">Model, konteks, tujuan, dan tugas latar.</td>
    <td align="center">Berkas proyek tampil seperti di GitHub.</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/appearance.png" width="200" alt="Pengaturan tampilan dan warna aksen"></td>
    <td align="center"><img src="docs/images/accent-picker.png" width="200" alt="Pemilih warna dengan kolom hue dan area kecerahan"></td>
    <td align="center"><img src="docs/images/light.png" width="200" alt="Tema terang"></td>
    <td align="center"><img src="docs/images/dark.png" width="200" alt="Tema gelap"></td>
  </tr>
  <tr>
    <td align="center">Tujuh warna aksen atau warna bebas.</td>
    <td align="center">Pilih warna atau ketik kode hex.</td>
    <td align="center">Terang, bergaya kertas hangat.</td>
    <td align="center">Gelap, atau mengikuti sistem.</td>
  </tr>
</table>

*Contoh tampilan dari proyek asal. Nama aplikasi, bahasa, dan detail layar pada DeepSHU dapat berbeda.*

## Instalasi

Android DeepSHU dan backend DSH-U punya jalur unduhan berbeda. Jangan tertukar.

### Aplikasi Android DeepSHU

1. Buka [halaman rilis repositori fork](https://github.com/tmttimo5ratag/deepshu/releases). APK stabil untuk `com.deepshu.mobile` disediakan di sana.
2. Jika belum ada APK yang cocok, ambil artefak dari [Actions fork-build](https://github.com/tmttimo5ratag/deepshu/actions/workflows/fork-build.yml). Artefak itu **build uji sementara, bukan rilis stabil**.
3. Alternatif paling pasti: bangun sendiri dari kode sumber, lalu pasang APK debug.

```bash
./gradlew --no-daemon :app:assembleGithubDebug
adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk
```

Syarat perangkat: Android 8.0 atau lebih baru, 64-bit. Aktifkan USB debugging dan izinkan koneksi komputer di ponsel sebelum `adb install` dijalankan.

### Backend DSH-U (server di komputer)

Server diambil dari repositori backend, bukan dari halaman ini:

- Rilis: [deepseek-harness-uncensored-id/releases](https://github.com/tmttimo5ratag/deepseek-harness-uncensored-id/releases)
- Versi yang diperiksa: `0.2.3-alpha.4`, SHA `29ec5f30b18beb6350cc1fe69034ac6c53d91e8c`
- Perintah web: `dsh web --host 192.168.1.20` (ganti dengan alamat nyata komputer). Server mencetak satu baris berisi URL dan `?token=…`; salin baris itu apa adanya.

Tautan yang dicetak server memuat token masuk. Perlakukan seperti kata sandi: jangan ditempel di issue, tangkapan layar, atau log publik.

## Koneksi lewat USB

Jalur paling stabil saat ponsel dan komputer berada di meja yang sama.

```bash
adb devices                       # pastikan ponsel terdeteksi
adb reverse tcp:3080 tcp:3080     # teruskan port server ke ponsel
adb reverse --list                # verifikasi pemetaan aktif
```

Ganti `3080` dengan port server Anda. Di aplikasi, pilih **Ponsel ini**, tempel tautan masuk server dengan alamat lokal dan port yang sama, lalu sambungkan. Ulangi `adb reverse` setelah kabel disambung kembali.

## Koneksi lewat Tailscale

Untuk akses dari luar jaringan rumah tanpa membuka port ke internet.

1. Pasang Tailscale di komputer dan ponsel, masuk dengan akun yang sama.
2. Jalankan server agar mendengarkan alamat Tailscale, bukan hanya `127.0.0.1`.
3. Ambil tautan masuk yang dicetak server untuk alamat Tailscale tersebut.
4. Tempel tautan itu di aplikasi, lalu sambungkan.

Simpan tautan masuk seperti kata sandi. Jika alamat Tailscale berubah, ambil tautan baru dari server alih-alih mengedit tautan lama.

## Panduan build

Syarat: JDK 17, Android SDK 35, dan `gradlew` dijalankan dari akar repositori.

```bash
./gradlew --no-daemon :app:assembleGithubDebug    # APK debug varian GitHub
./gradlew --no-daemon :app:assemblePlayDebug      # APK debug varian Play
./gradlew --no-daemon :core:jvmTest :app:testGithubDebugUnitTest :app:testPlayDebugUnitTest
```

Hasil build ada di `app/build/outputs/apk/<varian>/debug/`. Detail varian dan penandatanganan ada di [panduan build](docs/dshu/BUILD.md) serta [verifikasi build](docs/dshu/VERIFY_BUILD.md).

## Troubleshooting

| Gejala | Pemeriksaan pertama |
| --- | --- |
| Ponsel tidak terdeteksi | `adb devices`, lalu periksa permintaan izin USB di ponsel. |
| USB tersambung tetapi server tidak ditemukan | `adb reverse --list`; cocokkan port dengan server yang benar-benar berjalan. |
| Alamat LAN tidak menjawab | Pastikan server dijalankan dengan `--host` alamat LAN, bukan `127.0.0.1`. |
| Tailscale tersambung tetapi sesi gagal | Periksa alamat privat di komputer dan pastikan server mendengarkan alamat itu. |
| Diminta masuk lagi | Ambil tautan masuk terbaru dari server yang sama; jangan kirim tautan ke laporan bug. |
| Sesi terbuka, subagen berhenti | Periksa log server untuk batas token, waktu tunggu, atau kesalahan model. Catat waktu dan pesan. |
| APK tidak terpasang | Periksa Application ID yang bentrok dan Android 8.0+; hapus versi lama bila perlu. |
| Build gagal di `core` | Pastikan JDK 17 aktif (`java -version`) dan SDK 35 terpasang. |

## Kompatibilitas backend

Basis yang diperiksa untuk fork ini adalah DSH-U `0.2.3-alpha.4`. Versi lebih baru umumnya kompatibel untuk alur sesi, tetapi detail kecil pada tautan masuk, penyedia model, atau tata letak respons bisa berubah. Rincian per versi ada di [catatan kompatibilitas](docs/dshu/COMPATIBILITY.md) dan [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md).

Yang tidak berubah oleh APK: batas subagen, anggaran token, kebijakan persetujuan perintah, dan pilihan model. Semuanya dibaca dari konfigurasi server.

## Status pengujian

Angka berikut berasal dari eksekusi nyata pada mesin pengembangan fork ini.

| Pemeriksaan | Hasil |
| --- | --- |
| `:core:jvmTest` | 1373 tes, 0 gagal |
| `:app:testGithubDebugUnitTest` | 1208 tes |
| `:app:testPlayDebugUnitTest` | 939 tes |
| Uji kesesuaian protokol | 24/24 lulus |
| Build APK lokal (3 varian) | `EXIT=0` |
| CI `fork-build.yml` | Run terakhir SUCCESS (id `49685742161`) |

`NOT VERIFIED` — belum diverifikasi pada perangkat nyata dan tidak diklaim lulus:

- Percakapan baru di perangkat fisik: **UNTESTED**.
- UI konfirmasi untuk preset security-entry: belum tersedia.
- Unggah APK ke halaman rilis: belum ada; `gh release list` masih kosong.

## Kontribusi

Kontribusi diterima melalui repositori fork. Baca [CONTRIBUTING.md](CONTRIBUTING.md) untuk alur kerja, gaya kode, dan cara menjalankan tes sebelum mengirim perubahan.

- Bug dan usulan fitur: [issue tracker fork](https://github.com/tmttimo5ratag/deepshu/issues). Sertakan versi aplikasi, versi harness, langkah reproduksi, dan log tanpa token.
- Perubahan kode: buat branch dari `fork/dev`, jalankan tes yang tercantum di bagian build, lalu kirim pull request ke `fork/dev`.
- Dokumentasi: perbaikan terjemahan dan koreksi fakta diterima, termasuk untuk lima README terjemahan lain.

## Keamanan

Laporkan masalah keamanan secara privat, jangan lewat issue publik: [security advisories fork](https://github.com/tmttimo5ratag/deepshu/security/advisories/new). Jangan mengirim laporan ke alamat pribadi pengelola upstream.

Ringkasan: token masuk server bersifat rahasia, jangan disertakan dalam laporan; aplikasi tidak memakai runtime lokal secara bawaan; perintah yang dijalankan agen tetap melewati persetujuan server. Detail lengkap ada di [SECURITY.md](SECURITY.md) dan [docs/SECURITY.md](docs/SECURITY.md).

## Credits & lisensi

DeepSHU adalah fork komunitas independen dari [sorsama/deepseek-harness-mobile](https://github.com/sorsama/deepseek-harness-mobile), basis SHA `9f90da4214f0446aaab3486eb310c41d226337af`. Terima kasih kepada kontributor DSH Mobile atas klien, dokumentasi, dan desain awal; atribusi ini tidak dihapus pada fork.

- Lisensi: [MIT](LICENSE), hak cipta asli dipertahankan di dalam berkas lisensi.
- Komponen pihak ketiga: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
- Backend pendamping: [DSH-U Indonesia](https://github.com/tmttimo5ratag/deepseek-harness-uncensored-id).
- Panduan lain: [arsitektur](docs/ARCHITECTURE.md) · [protokol](docs/PROTOCOL.md) · [identitas fork](docs/dshu/FORK.md) · [changelog](CHANGELOG.md).

<!-- sponsors:start -->
<!-- sponsors:end -->
