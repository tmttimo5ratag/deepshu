# A01 — Baseline & Kandidat QA Terbaru

**Tanggal:** 2026-12-27T23:40+07:00 (Asia/Jakarta)
**Pekerja:** Lead (workspace init + baseline), 2 subagent (batch implementasi)
**Status:** Selesai — baseline tercatat, worktree siap, batch A02–A06 dijalankan paralel.

## 1. Repositori & Remote

- Repositori DeepSHU Android: `tmttimo5ratag/deepshu`
- Checkout lokal sumber: `/home/timo/Project AI/deepshu`
- Remote (verified `git ls-remote origin`):
  - `feat/integrate-f01-f04-patch-history-build-id` → `ffa1295d4904601f8052ebc84006b174f96b9fbd` (base)
  - `fix/qa-physical-icon-privacy-buildid` → `52a76f0ae1c55af25b5ce6a78da5dad84c41ca03` (kandidat QA)
  - `fork/dev` → `61092f4ff957ce3ec6ed060bfd9fcafcaf9e01a7` (saluran utama)

## 2. Kandidat QA Terbaru (Baseline)

| Atribut | Nilai |
|---|---|
| SHA | `52a76f0ae1c55af25b5ce6a78da5dad84c41ca03` |
| Branch | `fix/qa-physical-icon-privacy-buildid` |
| Pesan | fix(qa): fix APK/launcher icon STRING_TOO_LARGE, diagnostics screenshot privacy, and conservative build identity |
| Parent | `ffa1295d4904601f8052ebc84006b174f96b9fbd` |

Sumber: `git ls-remote origin` (2026-12-27) + `HANDOFF_LUNA.md` (`dshu-qa-fixes-luna-handoff-20261227.zip`).

## 3. Worktree Baru

| Atribut | Nilai |
|---|---|
| Path | `/home/timo/deepshu-android-closure-20261227` |
| Branch | `fix/android-release-closure-20261227` |
| Baseline | `52a76f0a` (kandidat QA terbaru) |
| Status | clean, modified files 0 (verified `git status --short` = kosong) |

Seluruh perubahan source batch A01–A07 berada di worktree ini. Backend, service,
runtime aktif, dan workspace `/home/timo/f04-r3-work` TIDAK disentuh (dipertahankan).

## 4. Temuan Terbuka yang Jadi Input

Dari `CHANGELOG.md`, `patch_history.json`, laporan Luna `LUNA-AUDIT-INDEPENDEN-20261227` & `LUNA-QA-FIXES-AUDIT-20261227`:

| ID | Severity | Definisi | Status awal |
|---|---|---|---|
| F-05 | LOW | Field informatif `isWorker`/`role`, `spanCount`/`eventCount`/`status`, `monitoringOnly` belum ditampilkan pada kartu Server | OPEN |
| F-07 | MEDIUM | Divergensi `origin/fork/dev` — commit `0d96a4e`, `a99666b`, `61092f4` belum masuk kandidat | OPEN |

Catatan: F-07 adalah divergensi branch; untuk closure ini ditangani sebagai
pencatatan + keputusan (bukan merge otomatis tanpa persetujuan pemilik).

## 5. Fitur yang Harus Dipertahankan

- F-01 `endpointStates` + kompatibilitas host lama (HIGH, verified)
- F-02 `remote-access/denied` → `ACCESS_DENIED` (HIGH, verified)
- F-03 `state`/`reason` per-endpoint + sanitasi path (MEDIUM, verified)
- F-04 `stale`/`ageSeconds` terstruktur (MEDIUM, verified)
- F-06 `pairs: 0`, negatif, null, batas (verified)
- `session/diagnostics` + 4 kartu dashboard diagnostik
- Patch history offline & 12 bahasa
- Proteksi kredensial / clipboard / API key (`FLAG_SECURE`)
- Branding v1.1: paus putih latar `#0B0C0F`, rantai putus, gembok merah `#FD2830`
- Guardian monitoring-only (tanpa admission controller tambahan)

## 6. Keputusan Titik Masuk

- Mode: IMPLEMENTATION + EXECUTION + TESTING + DELIVERY
- Worktree dibuat dari baseline QA terbaru (`52a76f0a`)
- Batch berjalan: A02+A03 (Worker A — kode diagnostics & regresi), A04+A06 (Worker B — branding & integrasi prep)
- A05/A07 dijalankan lead setelah batch code settle.
- Tidak ada merge/force-push/cutover tanpa persetujuan pemilik.

## 7. Referensi

- `dshu-qa-fixes-luna-handoff-20261227.zip` → `HANDOFF_LUNA.md`
- `/home/timo/reports/LUNA-AUDIT-INDEPENDEN-20261227/REPORT.md`
- `/home/timo/reports/LUNA-QA-FIXES-AUDIT-20261227/REPORT.md`
- `CHANGELOG.md` (worktree), `app/src/main/assets/patch_history.json`
