# VERIFY — Fase 10: Jalur Verifikasi Perangkat + CI

Repo: `fork/dev` @ `<repo-root>`, basis `9f90da4`.
Audit statis worker (agent-2, batch 1): jalur verifikasi README + validasi CI, tanpa eksekusi build (build berjalan di thread utama, lihat BUILD.md catatan).

## 1. Jalur verifikasi perangkat (README, bagian "Building from source", L255–268)

| Perintah (README) | Validitas task | Status | Bukti |
|---|---|---|---|
| `./gradlew :app:assembleGithubDebug` | Valid — flavor `github` ada (app/build.gradle.kts:60) | PASS | APK lokal ada: `app/build/outputs/apk/github/debug/app-github-debug.apk` |
| `./gradlew :app:assembleGithubRelease` | Valid — build type release + signing opsional env `DSH_KEYSTORE` (build.gradle.kts:80–97) | PASS (unsigned tanpa keystore, sesuai deskripsi README) | BUILD.md:26–29 |
| `./gradlew :app:assemblePlayDebug` | Valid — flavor `play` ada (build.gradle.kts:64) | Valid task | ci.yml:35 juga memakainya |
| `./gradlew :core:jvmTest :app:testGithubDebugUnitTest :app:testPlayDebugUnitTest` | Valid — ketiga task verifikasi terdaftar (STATE.md fase 4) | Baseline PASS | STATE.md: :core 1373 test, :app github 1208 test, 0 failures |
| `DSH_HARNESS_SRC=… :conformance:test` | Valid — modul `:conformance` ada (settings, STATE.md fase 4) | Tidak dieksekusi lokal (butuh checkout harness) | README:264–267 |

Keterangan BUILD.md (jumlah test 1373 / 1208) cocok dengan baseline STATE.md — dokumentasi konsisten.

## 2. Hasil uji (baseline STATE.md; re-eksekusi penuh oleh thread utama)

| Uji | Perintah | Exit code (baseline) | Hasil |
|---|---|---|---|
| :core:jvmTest | `./gradlew :core:jvmTest --no-daemon` | 0 | 1373 test, 0 failures |
| :app:testGithubDebugUnitTest | `./gradlew :app:testGithubDebugUnitTest --no-daemon` | 0 | 1208 test, 0 failures |
| :app:assembleGithubDebug | `./gradlew :app:assembleGithubDebug --no-daemon` | 0 | APK 32.676.194 B, SHA256 `2fd57fe948b0a05a…e6` |

Bukti eksekusi langsung (exit code + SHA256 final) ditulis di `docs/dshu/VERIFY_BUILD.md` oleh thread utama.

## 3. Audit CI fork-build.yml (`.github/workflows/fork-build.yml`)

| Item | Temuan | Status |
|---|---|---|
| Trigger | push ke `fork/dev` + `main`, plus `workflow_dispatch` | Valid |
| JDK | actions/setup-java v4, temurin 17 — cocok AGP 8.7.3 | Valid |
| SDK / Gradle | android-actions/setup-android v3 + gradle/actions/setup-gradle v4 (sama dengan ci.yml) | Valid |
| Build steps | `:app:assembleGithubDebug` lalu `:app:assembleGithubRelease`, keduanya task valid | Valid |
| Upload debug | path `app/build/outputs/apk/github/debug/app-github-debug.apk` — cocok dengan artefak lokal | Valid |
| Upload release | path `…/app-github-release-unsigned.apk` — benar selama runner tanpa secret `DSH_KEYSTORE` | Valid (dengan catatan) |
| Unit test / lint | Tidak ada di workflow ini — by design; ci.yml tetap menjangkau test+lint di main/PR | OK (fork-build = build-only) |
| `permissions:` | Tidak ada blok `permissions: contents: read` seperti ci.yml:8–9 | Minor, opsional |

Catatan temuan: bila nanti secret `DSH_KEYSTORE` di-set di runner, AGP menghasilkan APK bernama
`app-github-release.apk` (tanpa sufiks `-unsigned`), sehingga step "Upload release APK" akan kehilangan
path dan artefak release gagal ter-upload. Saran non-blokir: ubah path menjadi
`app/build/outputs/apk/github/release/*.apk`, atau tetap tanpa secret saat ini.

## Catatan

- Worker subagent fase 10 gagal 2x (PI_AI_ERROR, TRANSPORT); recovery dijalankan thread utama (solo, .tmp_batch1.md).
- Worker audit ini tidak menjalankan Gradle: bash worker dibatasi hanya-write, dan build 6+ menit memang slot thread utama (BUILD.md catatan).
- Semua angka uji di tabel 2 adalah baseline dari STATE.md, bukan hasil eksekusi worker; label tetap "baseline" sampai VERIFY_BUILD.md diisi thread utama.
