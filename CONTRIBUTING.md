# Contributing

Terima kasih atas minat pada **DeepSHU** — fork Android *Seek Harness Uncensored* dari [sorsama/deepseek-harness-mobile](https://github.com/sorsama/deepseek-harness-mobile) (basis `9f90da4`). Kerja fork berjalan di cabang [`fork/dev`](https://github.com/tmttimo5ratag/deepshu/tree/fork/dev), yang juga branch default di GitHub. Untuk laporan bug atau usulan fitur, buka [Issues DeepSHU](https://github.com/tmttimo5ratag/deepshu/issues). Cantumkan versi aplikasi, versi server, jenis koneksi, dan langkah reproduksi; hapus data pribadi dari log. Laporan sensitif lewat [SECURITY.md](SECURITY.md), bukan issue publik.

Atribusi upstream wajib dipertahankan di README, [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), dan [docs/dshu/FORK.md](docs/dshu/FORK.md).

## Setup

- Android Studio (Koala atau lebih baru) dengan JDK 17+ dan Android SDK 35.
- `./gradlew :app:assembleGithubDebug` membangun APK debug distribusi GitHub (lengkap, termasuk
  in-app updater dan harness bawaan). `./gradlew :app:assemblePlayDebug` membangun distribusi Google Play.
  Tes unit: `:app:testGithubDebugUnitTest` dan `:app:testPlayDebugUnitTest`; tes inti:
  `:core:jvmTest`; lint: `:app:lintGithubDebug` dan `:app:lintPlayDebug`. APK debug ada di
  `app/build/outputs/apk/<github|play>/debug/`.
- Konformansi protokol: fixture dari `tools/capture/` dijalankan terhadap `mock-harness/`;
  perintah dan hasil terakhir ada di [docs/dshu/BUILD.md](docs/dshu/BUILD.md) dan
  [docs/dshu/VERIFY_BUILD.md](docs/dshu/VERIFY_BUILD.md).

## Dua distribusi

`:app` punya dimensi flavor produk `distribution` dengan dua flavor, `applicationId` sama
(`com.deepshu.mobile`; debug `com.deepshu.mobile.debug`):

- `github`: yang dikirim lewat GitHub Releases. Lengkap, termasuk in-app updater dan runtime harness
  bawaan (proot dan bundel Debian serta Node yang diunduh).
- `play`: build Google Play. Kebijakan Device and Network Abuse Google Play tidak mengizinkan aplikasi
  memperbarui dirinya sendiri di luar Google Play, atau mengunduh kode yang dapat dieksekusi dari
  tempat lain, jadi flavor ini tidak punya updater maupun harness bawaan. Ia terhubung ke harness di
  komputer (LAN atau relay) atau ke harness yang dijalankan lewat Termux.

Kode kedua fitur itu ada di `app/src/github` (beserta entri manifest, `jniLibs`, tes di
`app/src/testGithub`, helper khusus debug di `app/src/githubDebug`) dan tidak dikompilasi ke `play`.
`main` hanya mencapainya lewat file paket `distribution`, yang ada dua kali dengan nama dan signature
sama: yang asli di `src/github`, dan pengganti di `src/play`. Tempat baru di mana aplikasi menyentuh
updater atau harness bawaan harus lewat seam di sana, bukan `if`.
`tools/play/check-play-apk.sh` (dijalankan CI) gagal bila APK Play membawa salah satu fitur itu.
`.github/workflows/play.yml` membangun bundel Play pada tag `v*` dan mengunggahnya ke Google Play;
[docs/PLAY-RELEASE.md](docs/PLAY-RELEASE.md) adalah panduan setup dan rilis pemiliknya.

## Pengembangan terhadap harness nyata

1. Jalankan DeepSeek Harness: `dsh web` di komputer (port default 3080).
2. Perangkat/emulator lewat USB: `adb reverse tcp:3080 tcp:3080`, lalu pilih **This phone** di
   aplikasi (aplikasi memeriksa `127.0.0.1:3080`). Atau jalankan harness di Termux pada perangkat
   itu sendiri — lihat `harness/TERMUX.md`.
3. Mode Wi-Fi LAN: terapkan `harness/cordis.patch.lan.yml` seperti dijelaskan di `harness/README.md`.

## Repository layout

- `core/` - Kotlin Multiplatform: protokol wire (DTO, klien RPC, downlink WebSocket, loop reconnect),
  session event folding dan classifier notifikasi dibangun dari `commonMain` untuk Android dan iOS;
  transport OkHttp dan renderer commonmark tetap di `jvmMain`. Target iOS dikompilasi di CI, bukan di
  desktop Windows.
- `app/` — UI Android: layar Compose, koneksi/discovery, foreground service, notifikasi, i18n.
  `applicationId` `com.deepshu.mobile` (debug `com.deepshu.mobile.debug`); namespace dan paket Kotlin
  tetap `com.labteto.dshmobile` dan sengaja tidak diubah.
- `mock-harness/` — mock Ktor server `/api` harness untuk tes.
- `tools/capture/` — skrip Node yang merekam lalu lintas harness nyata menjadi fixture JSON untuk tes
  konformansi.
- `docs/dshu/` — dokumentasi khusus fork: [FORK.md](docs/dshu/FORK.md), [STATE.md](docs/dshu/STATE.md),
  [BUILD.md](docs/dshu/BUILD.md), [COMPATIBILITY.md](docs/dshu/COMPATIBILITY.md),
  [VERIFY_BUILD.md](docs/dshu/VERIFY_BUILD.md).

## Conventions

- Gaya kode resmi Kotlin; satu file per layar/komponen bila masuk akal.
- Lapisan wire mem-parse secara lenient (key/event/tool card tak dikenal harus fallback, jangan crash).
- String UI hanya di `values*/strings.xml` — jangan hardcode. Layar yang sudah pindah ke `:sharedUi`
  (sejauh ini layar Connect) membaca string dari
  `sharedUi/src/commonMain/composeResources/values*/strings.xml`, dalam 11 bahasa yang sama;
  `docs/IOS.md` ("Strings") memuat aturannya, dan `tools/shared-strings/sync.mjs` menyinkronkannya.
- Pull request harus CI hijau (tes unit + lint + assemble).
- Jangan mencampur perubahan identitas (`applicationId`) dengan refactor namespace/paket Kotlin
  `com.labteto.dshmobile`; refactor rename paket global di luar batas modul dan berisiko merusak
  serialisasi release (lihat keep-rules proguard).

## Windows dan system bar

Aplikasi menggambar edge-to-edge, jadi setiap window harus memberi padding untuk status bar, gesture
atau navigation bar, dan keyboard-nya sendiri. Dua window salah pada 0.19.0 (footer Automations dan
key row Terminal berada di bawah gesture bar pada perangkat nyata), karena `Dialog` Compose biasa
di-layout *di dalam* system bar pada Android 15 ke atas sementara kontennya diukur pada tinggi
display penuh.

- Halaman full-screen atau viewer: **`DsFullScreenDialog`** (`ui/components/DsFullScreen.kt`).
- Konfirmasi terpusat, rename, form kecil: **`DsDialog`**.
- Picker atau daftar pilihan dari bawah: **`DsBottomSheet`**.
- Jangan panggil `Dialog(`, `DialogProperties(`, `AlertDialog(`, `Popup(` atau `ModalBottomSheet(`
  secara langsung, dan jangan tulis `decorFitsSystemWindows` di tempat lain. `WindowRulesTest`
  memindai `app/src/main/java` dan menggagalkan build dengan menyebut file, baris, dan komponen yang
  harus dipakai.
- Apa pun yang menempel di bawah layar (footer, key row, composer) harus berada di dalam inset, bukan
  di bawahnya. Periksa di emulator dengan **kedua** navigasi gesture
  (`adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural`) dan tiga tombol
  (`...navbar.threebutton`), pada image API 35 atau lebih baru. Tes unit dan lint tidak bisa melihat
  bug jenis ini.

## Release

Tag `v*` → workflow Release membangun dan menerbitkan APK bertanda tangan (bila secret signing
dikonfigurasi) atau APK tanpa tanda tangan. Status rilis fork saat ini belum ada; halaman
[rilis DeepSHU](https://github.com/tmttimo5ratag/deepshu/releases) disiapkan sebagai tempatnya, dan
artefak GitHub Actions harus diberi label "build uji sementara (bukan rilis stabil)". Rincian ada di
[docs/dshu/FORK.md](docs/dshu/FORK.md).
