# AUDIT RUNTIME & UPDATER — Fase 8

Repo: fork/dev @ mobile. Target: updater & runtime tidak lagi menunjuk upstream `sorsama`/repo lama; runtime auto-download dinonaktifkan atau diarahkan ke fork.

## Temuan

| Item | Nilai | Status |
|---|---|---|
| UpdateFeed.kt `REPO` | `tmttimo5ratag/deepseek-harness-uncensored-id` | PASS |
| UpdateFeed.kt `SPONSOR_URL` | diarahkan ke repo fork | PASS |
| RuntimeInstaller.kt `DEFAULT_MANIFEST_URL` | `""` (kosong — auto-download runtime mati default) | PASS |
| Pemanggil DEFAULT_MANIFEST_URL | hanya dipakai sebagai fallback string; tidak ada URL upstream tersisa | PASS |
| Sisa `sorsama` di source aktif | 0 (grep) | PASS |
| Runtime manifest signing | Ed25519 pinned key, fail-closed (ManifestVerifier.kt:22-58) | PASS |
| Fixtures test | repo runtime fork `tmttimo5ratag/dsh-mobile-runtime` (bukan repo harness) — terpisah by design | PASS |

## Bukti (grep)

```
grep -rn "sorsama" app/src .github docs --include=*.{kt,yml,md}   → 0 match
grep -n "DEFAULT_MANIFEST_URL" app/src/github/java/**/RuntimeInstaller.kt → =""
grep -rn "DEFAULT_MANIFEST_URL" app/src/                          → hanya definisi + 1 pemakaian internal
grep -rn "dsh-mobile-runtime" app/src/testGithub/resources/       → fixtures (diperbolehkan)
```

## Status updater

- **UpdateFeed** menunjuk repo fork (`tmttimo5ratag/deepseek-harness-uncensored-id`), releases page URL diarahkan ke sana.
- **Runtime auto-download**: dinonaktifkan (DEFAULT_MANIFEST_URL kosong). Pengguna menginstal runtime manual via file lokal / release page.
- **Tidak ada download upstream yang tersisa** — semua jalur download runtime butuh manifest yang ditandatangani kunci fork.

## Rekomendasi

1. Kalau nanti mengaktifkan auto-download runtime, isi DEFAULT_MANIFEST_URL dengan URL manifest fork yang sudah ditandatangani Ed25519 kunci yang di-pin di ManifestVerifier.
2. UpdateFeed releases page akan 404 sampai release pertama fork dibuat — tidak blokir build, hanya UX update.
3. `RuntimeSystem.kt:57` membuka halaman release via `UpdateFeed.GitHub.releasesPageUrl` — sudah cocok dengan repo fork.
