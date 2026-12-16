# Keamanan / Security

Dokumen ini berlaku untuk fork Android **DeepSHU** ([tmttimo5ratag/deepshu](https://github.com/tmttimo5ratag/deepshu), cabang `fork/dev`). Model kepercayaan lengkap ada di [docs/SECURITY.md](docs/SECURITY.md) — baca sebelum mengekspos harness ke jaringan.

## Melaporkan kerentanan

Gunakan kanal privat fork:

- **[Report a vulnerability](https://github.com/tmttimo5ratag/deepshu/security/advisories/new)** di tab Security. Laporan dan diskusi tetap privat di GitHub.

Jangan buka issue publik untuk kerentanan. Jangan kirim laporan ke email pribadi pengelola upstream — kanal itu bukan tanggung jawab fork ini dan tidak menjamin penanganan.

Sertakan: dampak (apa yang bisa dilakukan penyerang), langkah reproduksi, versi aplikasi, versi server/harness, dan jenis koneksi (LAN, `adb reverse`, atau satu perangkat). Bersihkan token, cookie, tautan masuk, dan data pribadi dari log sebelum dikirim.

## Already known, and not a vulnerability in this app

DeepSeek Harness tidak punya autentikasi. Satu-satunya gerbang adalah trust fence `Host`-header, dan saat bind `0.0.0.0` ia memercayai IP literal LAN-nya sendiri — sehingga perangkat apa pun di jaringan itu bisa menggerakkan agen, termasuk menjalankan perintah di komputer host. Ini properti terdokumentasi harness (lihat [docs/SECURITY.md](docs/SECURITY.md)), sebab itu mode LAN butuh patch yang disengaja dan aplikasi memberi peringatan saat terhubung ke host non-loopback.

Laporan atas perilaku itu sendiri tidak diperlukan. Cara melewati trust fence, atau perilaku aplikasi ini di luar yang sudah diizinkan model tersebut, sangat diperlukan.

## Private reports (English)

Use [GitHub private reporting](https://github.com/tmttimo5ratag/deepshu/security/advisories/new). Do not open a public issue for a vulnerability and do not send reports to the upstream maintainer's personal email. Include the app and server versions, connection type, impact, and sanitized reproduction steps. Keep credentials and sensitive details out of public issues.
