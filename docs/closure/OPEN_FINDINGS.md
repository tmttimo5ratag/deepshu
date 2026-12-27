# OPEN_FINDINGS — DeepSHU Android Closure v1.1

**Tanggal:** 2026-12-28 (Asia/Jakarta)

## Sisa Pekerjaan / Terbuka
| # | Temuan | Severity | Status | Langkah |
|---|---|---|---|---|
| 1 | QA fisik Samsung A17 5G (ikon launcher, splash, screenshot Diagnostik, MT Manager) | — | NOT RUN | Jalankan checklist `PHYSICAL_QA_CHECKLIST_SAMSUNG_A17` pada perangkat owner |
| 2 | Instrumentation androidTest pada SHA closure final | — | NOT RUN (lokal) | Trigger GitHub Actions Instrumentation workflow |
| 3 | Live E2E Android ↔ backend R3 (4 kartu, host switching, reconnect) | — | BLOCKED | Setelah kandidat backend R3 tersedia; gunakan fixture `conformance/fixtures/` sebagai masukan |
| 4 | F-07 [MEDIUM] divergensi `origin/fork/dev` (0d96a4e, a99666b, 61092f4) | MEDIUM | OPEN | Keputusan owner: merge ke kandidat release atau biarkan fork/dev |
| 5 | Lag scroll subagent verifikasi visual di perangkat | LOW | NOT VERIFIED | Reproduksi di device; sumber sudah diperbaiki (contentType) |
| 6 | Pesan runtime "build has no runtime update source yet" | — | NOT VERIFIED | Diidentifikasi `RuntimeInstaller.kt:376` (`DEFAULT_MANIFEST_URL=""`), tidak diubah tanpa reproduksi |
| 7 | Play flavor unit test (995) belum dijalankan ulang lokal | — | NOT RUN | Jalankan `:app:testPlayDebugUnitTest` bila perlu |

## Catatan Integritas
- Tidak ada secret/credential di source, screenshot, log, report, atau workflow.
- Semua fixture berlabel `SYNTHETIC-FIXTURE`; bukan data produksi.
- Merge & deployment menunggu persetujuan pemilik.
