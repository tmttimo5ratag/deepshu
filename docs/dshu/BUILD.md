# BUILD — DeepSHU Mobile

Repo: fork/dev. Build lokal di PC Ubuntu, tanpa sudo.

## Prasyarat

| Tool | Lokasi | Catatan |
|---|---|---|
| JDK 17 (Temurin) | `~/tools/jdk-17` (`JAVA_HOME`) | sudah terpasang, versi 17.0.21 |
| Android SDK 35 | `~/tools/android-sdk` (`ANDROID_HOME`) | platform 35 + build-tools siap |
| Gradle | wrapper `./gradlew` 8.11.1 | unduh otomatis saat pertama |

## Build debug

```bash
export JAVA_HOME=<jdk-17>
export ANDROID_HOME=<sdk>
cd "<repo-root>"
./gradlew --no-daemon :app:assembleGithubDebug
```

Output: `app/build/outputs/apk/github/debug/app-github-debug.apk` (~32.7 MB)

## Build release (unsigned)

```bash
./gradlew --no-daemon :app:assembleGithubRelease
# output: app/build/outputs/apk/github/release/app-github-release-unsigned.apk
```

## Release bertanda tangan (lokal)

```bash
# 1. keystore
keytool -genkeypair -v -keystore deepshu.jstore -alias deepshu \
  -keyalg RSA -keysize 2048 -validity 10000

# 2. sign dengan apksigner (build-tools)
$ANDROID_HOME/build-tools/35.0.0/apksigner sign \
  --ks deepshu.jstore --ks-key-alias deepshu \
  --out app-github-release.apk \
  app/build/outputs/apk/github/release/app-github-release-unsigned.apk

# 3. checksum
sha256sum app-github-release.apk
```

## Varian build

| Flavor | Build type | Kegunaan |
|---|---|---|
| github | debug | tes harian, install langsung |
| github | release | distribusi via GitHub release |
| play | release | Play Store (bundle) |

## Verifikasi

```bash
./gradlew --no-daemon :core:jvmTest                 # 1373 test
./gradlew --no-daemon :app:testGithubDebugUnitTest  # 1208 test (1 flake upstream RuntimeEngineTest:191 diketahui — jalankan ulang terisolasi bila kena)
./gradlew --no-daemon :app:lintGithubDebug          # lint
```

## Conformance (lokal, bukan CI)

Butuh checkout harness backend ter-build:

```bash
# 1. checkout backend (bukan repo ini), lalu:
cd <harness-checkout>
pnpm install --frozen-lockfile
pnpm run build:lib
pnpm run build:native-system

# 2. dari repo mobile:
cd <repo-root>
export JAVA_HOME=<jdk-17> ANDROID_HOME=<sdk>
DSH_HARNESS_SRC=<harness-checkout> ./gradlew --no-daemon :conformance:test
```

Output: `conformance/build/reports/tests/test/index.html`. Harusnya 24/24 PASS. Jangan set `DSH_LEGACY_CONFORMANCE=true` kecuali memang mengejar jalur lama.

Catatan Putaran C: **perintah conformance tetap sama** (tidak ada perubahan flag/argumen);
hanya hasilnya yang diperbarui di `VERIFY_BUILD.md` — `:conformance:test --rerun-tasks`
EXIT=0 dengan `DSH_HARNESS_SRC` menunjuk checkout harness ter-build.

## Catatan

- Jangan jalankan build di sandbox worker — butuh akses SDK penuh dan waktu 6+ menit.
- `JAVA_HOME`/`ANDROID_HOME` wajib di-export tiap shell; lupa = `Failed to find target with hash string android-35` atau `no Java compiler`.
- Flake `RuntimeEngineTest:191` upstream: paralel kadang merah, isolasi selalu hijau. Jangan dimatikan.
- APK debug sudah terverifikasi: 32.729.462 B, SHA256 `b2136b5159cd5a6a6ff8a4f18f0c98beb259b4935eb956a5d3e81d3f5043b3df`.
- CI: `.github/workflows/fork-build.yml` (JDK 17, unit test + 2 APK unsigned + SHA256SUMS, `uses:` dipatok SHA commit). Status: **PASS (run hijau di repo fork, 12m20s, 2026-12-16)** — conformance sengaja tidak di-CI: butuh harness checkout ter-build yang tidak bisa direproduksi dari repo ini. Catatan: run pertama gagal di "Set up Android SDK" karena action meminta package `tools` yang sudah dihapus dari repo cmdline-tools; diperbaiki dengan mem-pin package `platform-tools platforms;android-35 build-tools;35.0.0` secara eksplisit (commit `44bbfe22`).

## Membatalkan perubahan agen secara selektive

Semua kerja agen di-commit per topik (lihat `git log --oneline`). Batalkan tanpa kehilangan kerja sendiri:

```bash
# satu commit
git revert <sha>            # aman: bikin commit pembalik

# satu file saja
git checkout <sha-baik> -- path/ke/file.kt

# kembalikan ke basis upstream (HATI-HATI, kerja lokal setelahnya hilang dari tree)
git reset --hard 9f90da4    # hanya bila yakin
```

Jangan pakai `git checkout .` mentah-mentah — bisa menghapus suntingan sendiri yang belum di-commit.
