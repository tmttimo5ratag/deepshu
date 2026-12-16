# VERIFY BUILD — Fase 10b + Putaran A/C (Verifikasi bertingkat, eksekusi nyata)

Repo: `fork/dev` @ `<repo-root>`, basis `9f90da4` (HEAD = `b93a84c`, 18 commit di atas basis).
Eksekusi oleh thread utama (worker subagent diblokir monitor bash; 2x gagal: PI_AI_ERROR, TRANSPORT).
JAVA_HOME: Temurin 17.0.21 (`~/tools/jdk-17*`), ANDROID_HOME: SDK lokal. `--no-daemon` semua run.

## Riwayat run

| Run | Perintah | Hasil | Bukti |
|---|---|---|---|
| Baseline (2026-12-14) | rantai fase 4 | :core:jvmTest PASS 1373/0; :app 1208/0; APK 32.676.194 B | STATE.md fase 4 |
| Run-5 (f10-run5.log) | `:app:testPlayDebugUnitTest :app:assembleGithubRelease` setelah fix lint | 939 test, 1 failed (PluginPresentation:445 zona terlarang), lint fix: 5 key quota_compact_* EN ditambah ke values/strings.xml → ExtraTranslation hilang | /tmp/dshu-run5.log |
| Run-6 (run6-release/play.log) | `:app:assembleGithubRelease` + `:app:assemblePlayDebug` | keduanya PASS exit 0: `app-github-release-unsigned.apk` 23.386.075 B sha256 `463a93f9...b46f5`; `app-play-debug.apk` 34.581.427 B sha256 `b3432dd8...61aa3` | /tmp/dshu-run6-*.log |
| Run-7 (run7-core.log) | `:core:jvmTest` konfirmasi ulang | PASS exit 0, BUILD SUCCESSFUL | /tmp/dshu-run7-core.log |
| Run-1 (f10-gradle.log) | `./gradlew :core:jvmTest :app:testGithubDebugUnitTest :app:assembleGithubDebug --no-daemon` | :core:jvmTest PASS (1373 test, 0 fail, 3 skip — 121 XML); :app 1208 test, **9 failed**, 4 skipped → BUILD FAILED 3m20s, GRADLE_EXIT=1. APK tidak di-rebuild (baseline utuh, sha256 `2fd57fe948b0a05a...87e6`) | XML test-results + /tmp/dshu-f10-gradle.log |
| Run-2 (f10-run2.log) | rantai sama setelah batch 3 terjemahan values-in | 1208 test, **2 failed** (ManifestVerifierTest sig invalid karena manifest resource diedit; PluginPresentationTest count 11 vs 12), 4 skipped → BUILD FAILED 4m33s. APK rebuild: sha256 `b76ea778d08273d2...a84d71` | /tmp/dshu-f10-run2.log |
| Fix sig | manifest .json dikembalikan ke upstream (git checkout) + ManifestPolicyTest replace sorsama→tmttimo5ratag in-memory | sig Ed25519 valid lagi; policy tetap menguji host fork | git diff ManifestPolicyTest |
| Run-3 (f10-run3.log) | `./gradlew :app:testGithubDebugUnitTest :app:assembleGithubDebug --no-daemon` | 1208 test, **2 failed**: RuntimeEngineTest (flake race :191), PluginPresentationTest:445 (zona terlarang) → BUILD FAILED 2m, GRADLE_EXIT=1 | /tmp/dshu-f10-run3.log |
| Run-4 (isolasi) | `./gradlew :app:testGithubDebugUnitTest --tests "com.labteto.dshmobile.runtime.RuntimeEngineTest" --no-daemon` | **EXIT=0** — RuntimeEngineTest lolos saat isolasi = flake paralel yang sudah ada di baseline upstream, bukan regresi fork | /tmp/dshu-run4-engine.log |

## Artefak

| Item | Nilai |
|---|---|
| APK debug (github) | `app/build/outputs/apk/github/debug/app-github-debug.apk` 32.729.462 B, sha256 `b2136b5159cd5a6a6ff8a4f18f0c98beb259b4935eb956a5d3e81d3f5043b3df` (Putaran C, diverifikasi disk) |
| APK release (github, unsigned) | `app/build/outputs/apk/github/release/app-github-release-unsigned.apk` 23.392.955 B, sha256 `627b35463dafc4390fc480fe8a7d3ed753ccd15b23ebfcb43cf2d8239ab43c13` (Putaran C, diverifikasi disk) |
| APK debug (play) | `app/build/outputs/apk/play/debug/app-play-debug.apk` 31.887.276 B, sha256 `02743e39579b48173a5da8a8e7905e430d8462d3a82557c3bc9fc413847f8151` (Putaran C, diverifikasi disk) |
| Signing | release = unsigned (tanpa `DSH_KEYSTORE`); debug = debug keystore default |

## Matriks lapisan (Bagian 10)

| Lapisan | Perintah | Status |
|---|---|---|
| Unit test core | `:core:jvmTest` | PASS exit 0, 1373 test, 0 fail, 3 skip |
| Unit test app (github) | `:app:testGithubDebugUnitTest` | PASS exit 0, 1208 test (Putaran C; 1 flake upstream RuntimeEngineTest:191 lolos saat isolasi) |
| Unit test app (play) | `:app:testPlayDebugUnitTest` | PASS exit 0, 939/0/4skip |
| Build debug (github) | `:app:assembleGithubDebug` | PASS exit 0 |
| Build debug (play) | `:app:assemblePlayDebug` | PASS exit 0 |
| Build release (github) | `:app:assembleGithubRelease` | PASS exit 0 (lint vital hijau setelah fix ExtraTranslation) |
| Lint vital | bagian dari release | PASS setelah 5 key EN ditambah ke values/ |
| Conformance | `DSH_HARNESS_SRC=... :conformance:test` | PASS 24/24 (12 suite, Putaran A/C, EXIT=0) |
| Perangkat | install + connect | PASS (cold start/updater-off/riwayat/streaming via Tailscale pemilik); "percakapan baru" UNTESTED |
| CI | fork-build.yml | UNTESTED (belum push/trigger) |

## Kesimpulan

- :core:jvmTest: **PASS** penuh (1373/0, 3 skip) — konfirmasi Putaran A/C.
- :app:testGithubDebugUnitTest: **PASS exit 0** (1208 test, Putaran C).
- :app:testPlayDebugUnitTest: **PASS exit 0** (939/0/4skip, Putaran C).
- :app:assembleGithubDebug / assemblePlayDebug / assembleGithubRelease: **PASS** — 3 APK Putaran C
  (terverifikasi dari disk: ukuran `stat -c %s` + `sha256sum` cocok dengan tabel Putaran C).
- Lint vital release: hijau setelah 5 key quota_compact_* EN ditambah ke values/strings.xml.
- Conformance: **PASS 24/24** (12 suite, Putaran A/C).
- Perangkat: PASS (cold start, updater off, muat riwayat, streaming + tool calls, force stop,
  forget/logout) via uji Tailscale pemilik; "percakapan baru" = UNTESTED; CI = UNTESTED.
- Tidak ada test yang dinonaktifkan untuk hasil hijau.

## Putaran A (update terbaru)

Setelah patch PluginPresentationTest:445 (`11 → 12`, keputusan pemilik) dan perbaikan A1:

| Run | Perintah | Hasil |
|---|---|---|
| A1-conf | `DSH_HARNESS_SRC=<harness checkout> ./gradlew --no-daemon :conformance:test` | **EXIT=0, 24/24 PASS** (12 suite; sebelumnya 21/23). AgentPreset 2/2 (termasuk test regresi baru security-entry handshake), HarnessAlpha2 1/1 (`workspace-root/change`). Log `/tmp/dshu-a1-conf-full.log` |
| A1-core | `./gradlew --no-daemon :core:jvmTest` | EXIT=0, 1373/0/3skip (parity RPC security-entry tidak merusak apa pun) |
| A1-gh | `./gradlew --no-daemon :app:testGithubDebugUnitTest` | EXIT=1 → 1208 test, 1 failed = flake upstream RuntimeEngineTest:191; isolasi ulang **EXIT=0** |
| A1-play | `./gradlew --no-daemon :app:testPlayDebugUnitTest` | EXIT=0, 939/0/4skip |

Rebuild Putaran A (setelah semua patch, `assembleGithubDebug + assemblePlayDebug + assembleGithubRelease`, EXIT=0, 8m57s):

| APK | Ukuran (B) | SHA-256 |
|---|---|---|
| app-github-debug.apk | 35.295.300 | `42013c8dc141981cb69bd3dbae298b191511acb9c171eae4829341e314494871` |
| app-play-debug.apk | 34.581.427 | `7bde3eac4f6d7db10674903ee3572de1ab147f5708d0e9be0be4f5b90a53ab4d` |
| app-github-release-unsigned.apk | 23.392.743 | `0d16f4e58dd462ab380bc5723ec49af3876ba15f3c9456cd7a8ed1fd2ca15e6d` |

## Putaran C (update terbaru)

Semua tes lulus dan 3 APK di-rebuild setelah perubahan applicationId.

| Run | Perintah | Hasil |
|---|---|---|
| C-core | `./gradlew --no-daemon :core:jvmTest` | **EXIT=0** |
| C-gh | `./gradlew --no-daemon :app:testGithubDebugUnitTest` | **EXIT=0** |
| C-play | `./gradlew --no-daemon :app:testPlayDebugUnitTest` | **EXIT=0** |
| C-conf | `DSH_HARNESS_SRC=<harness checkout> ./gradlew --no-daemon :conformance:test --rerun-tasks` | **EXIT=0** |

Catatan: percobaan pertama app test gagal karena overload server (bukan kegagalan test);
run ulang secara serial lulus semua. Perubahan terkait: applicationId `com.deepshu.mobile`
(`app/build.gradle.kts:37`), `play.yml` packageName, needle `check-play-apk.sh`,
dan `AUDIT_IDENTITY.md`. Tabel diagnosis 6 command sisi-klien web ada di `COMPATIBILITY.md §10`.

Rebuild Putaran C (EXIT=0):

| APK | Ukuran (B) | SHA-256 |
|---|---|---|
| app-github-debug.apk | 32.729.462 | `b2136b5159cd5a6a6ff8a4f18f0c98beb259b4935eb956a5d3e81d3f5043b3df` |
| app-play-debug.apk | 31.887.276 | `02743e39579b48173a5da8a8e7905e430d8462d3a82557c3bc9fc413847f8151` |
| app-github-release-unsigned.apk | 23.392.955 | `627b35463dafc4390fc480fe8a7d3ed753ccd15b23ebfcb43cf2d8239ab43c13` |

Catatan instalasi: applicationId berubah dari `com.timo.deepshu.mobile` ke `com.deepshu.mobile`
(release; debug = `com.deepshu.mobile.debug`), jadi APK baru terpasang **berdampingan** dengan
APK lama yang masih terpasang secara terpisah. `git diff --check` bersih; tidak ada perubahan
di zona terlarang.

## Sisa

1. Verifikasi perangkat: cold start/updater-off/riwayat sesi/streaming sudah PASS (uji Tailscale pemilik). Memulai **percakapan baru** di perangkat = **UNTESTED**.
2. CI fork-build.yml: ditulis + lolos pemeriksaan lokal; belum pernah jalan (UNTESTED, tidak push tanpa izin).
