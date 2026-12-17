# GUARDIAN COMPATIBILITY — SHU-Server-Guardian dan DeepSHU

## 0. Koreksi untuk laporan Putaran H

Putaran H menyimpulkan bahwa SHU-Server-Guardian **tidak ada** di host ini. Kesimpulan itu salah.
Pencariannya hanya di dalam repo DSHU dan di `~/hermes-guard`.

Guardian ada di `/home/timo/Project AI/SHU-Server-Guardian`, HEAD
`1ac4e4a13f2b141dc8cd5d401887259a309fb5e2`, yaitu commit historis yang diharapkan (`1ac4e4a`).

## 1. Guardian bukan Hermes Memory Guard

| Aspek | SHU-Server-Guardian | Hermes Memory Guard |
|---|---|---|
| Path | `/home/timo/Project AI/SHU-Server-Guardian` | `~/hermes-guard` |
| Fungsi | kontrol kapasitas host: memori, PSI, kapasitas worker, izin heavy build | health gate plugin `memory-guard` Hermes: presisi blokir perintah shell, ledger blok |
| State | `.guardian/adaptive-state.json` (schema `shu-adaptive-control/v1`) | `~/.hermes/guard/health.json`, `ledger.db` |
| Pemicu | timer systemd user | dipanggil oleh plugin Hermes |
| Interface status | `shu-guardian-status` (tidak terpasang) | `~/hermes-guard/bin/mg-status` |

Keduanya tidak berbagi state, konfigurasi, log, atau timer. Memperlakukan keduanya sebagai satu
sistem akan salah simpul.

## 2. Komponen Guardian (terverifikasi di disk)

| Komponen | Bukti |
|---|---|
| Source repo | `/home/timo/Project AI/SHU-Server-Guardian` @ `1ac4e4a1` |
| Runtime | `~/.local/bin/shu-guardian` → `scripts/shu-guardian` |
| Service | `~/.config/systemd/user/shu-guardian.service` + drop-in `95-adaptive-persist.conf:15` |
| Timer | `~/.config/systemd/user/shu-guardian.timer`, `OnUnitActiveSec=30` |
| Slice | `~/.config/systemd/user/shu-{ai,build,critical}.slice` |
| Status | `.guardian/adaptive-state.json` |
| Monitoring | `scripts/shu-guardian-adaptive:88-103` — MemAvailable, SwapFree, PSI some/full, oom_kill, load15 |
| Threshold | `config/shu-guardian-adaptive.conf:20-32` — mem 4/2 GiB, PSI some 10/40, full 2/5 |
| Kapasitas | `scripts/shu-guardian-adaptive:276-289` — NORMAL 4, WARNING 2, CRITICAL 0, RECOVERY 1→2→4 |
| Izin build | `scripts/shu-build:153-185` (exit 75); penanda `.guardian/build-blocked` |
| Integrasi DSHU | `docs/DSHU_BACKEND_INTEGRATION.md:3` — **rancangan saja** |

Dua hal yang tidak identik antara repo dan runtime:

1. Unit yang terpasang **tidak** memuat `ExecStartPost --evaluate` yang ada di
   `systemd/shu-guardian.service:17`; fungsi itu dipasok drop-in `95-adaptive-persist.conf:15`.
   Membandingkan hanya direktori `systemd/` akan salah simpul.
2. `shu-build` **tidak terpasang** di `~/.local/bin`. Gerbang heavy-build ada di repo tetapi
   tidak punya entry point yang bisa dipanggil. Ini yang membuatnya tidak bisa diintegrasikan
   ke aplikasi.

## 3. State saat Putaran I

Dua pembacaan, keduanya dengan kesimpulan sama:

| Waktu | state | heavy_build | slots | PSI full | MemAvailable |
|---|---|---|---|---|---|
| 13:24 | CRITICAL | false | 0 | 43.61 | 3.95 GB |
| 14:24 | CRITICAL | false | 0 | 44.3 | — |
| 16:56 | **NORMAL** | **true** | **4** | **0.0** | 5.76 GB |

Pemicu CRITICAL adalah **PSI full > 5.0**, bukan OOM: `oom_kill_total=2` sama dengan baseline
sejak Putaran F dan `oom_new=false`. Jadi host tidak membunuh proses; ia menahan tekanan memori.

## 4. Apa artinya untuk pengembangan

- Selama CRITICAL: `allow_heavy_build=false`, `heavy_build_limit=0`, `max_parallel_subagents=0`.
  Build Gradle lokal tidak diizinkan; kompilasi dan uji harus lewat CI.
- Saat NORMAL: build lokal boleh, maksimum 4 worker.
- Satu percobaan build lokal pada `16:5x` tetap mati dengan `Gradle build daemon disappeared`
  meskipun state NORMAL — MemAvailable 5.2 GB tidak cukup untuk daemon Kotlin + KSP + D8 pada
  proyek ini. Karena itu CI tetap menjadi jalur verifikasi utama.

Guardian **tidak diubah** pada Putaran I: tidak ada restart layanan, tidak ada perubahan
konfigurasi, tidak ada perubahan unit.

## 5. Integrasi yang belum ada (dan mengapa)

Backend DSHU tidak tahu Guardian ada. Guardian tidak tahu aplikasi Android ada. Satu-satunya
titik temu yang masuk akal adalah admission pada sisi host: bila state CRITICAL, host menolak
pekerjaan berat lebih awal dengan kode error yang bisa dipetakan klien.

Syarat agar itu bisa diimplementasikan:

1. `shu-build` terpasang, atau state dibaca langsung oleh service DSHU.
2. Kontrak RPC yang menyatakan kapasitas, misalnya `server/capacity` →
   `{state, maxParallelSubagents, allowHeavyBuild}`.
3. Kode error yang dipetakan klien ketika permintaan ditolak karena kapasitas.

Ketiganya belum ada, jadi **TIDAK DIINTEGRASIKAN** adalah status yang benar. Detail usulan ada di
`BACKEND_PATCH_REQUIREMENTS.md` §3.
