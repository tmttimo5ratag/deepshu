# AUDIT IDENTITY — Fase 6

Repo: fork/dev @ mobile. Target: applicationId `com.timo.deepshu.mobile`, label `DeepSHU`, namespace Kotlin TIDAK diubah (tetap `com.labteto.dshmobile`).

## Temuan

| Item | Nilai | Status |
|---|---|---|
| applicationId | `com.timo.deepshu.mobile` (app/build.gradle.kts) | PASS |
| app_name | `DeepSHU` (res/values*/strings.xml, 11 locale) | PASS |
| Namespace | `com.labteto.dshmobile` (tidak diubah, sesuai batas modul) | PASS |
| Package source | `com.labteto.dshmobile` (tidak diubah) | PASS |
| Proguard | disesuaikan (keep rule untuk aplikasi fork) | PASS |
| play.yml | `Lcom/labteto/dshmobile` path disesuaikan | PASS |
| check-play-apk.sh | path `Lcom/...` disesuaikan | PASS |
| Sisa branding "DSH Mobile" | 0 di source aktif | PASS |
| Sisa "DSHMobile" | 0 di source aktif (kecuali comment sejarah, jika ada) | PASS |

## Bukti (grep)

```
grep -rn "com.labteto.dshmobile" app/build.gradle.kts        → namespace saja, bukan applicationId
grep -n "applicationId" app/build.gradle.kts                  → com.timo.deepshu.mobile
grep -rn "DSH Mobile" app/src/main/res/ core/                 → 0 match
grep -rn "DSHMobile" app/src --include=*.kt                   → 0 match (selain nama xcodeproj historis di iosApp)
grep -n "app_name" app/src/main/res/values/strings.xml        → DeepSHU
```

## Rekomendasi

1. applicationId berubah tapi `namespace`/`package` Kotlin sengaja tetap — jangan lakukan refactor rename paket global; biaya tinggi dan di luar batas modul.
2. Cek sisa branding di file non-kode: `.github/`, `docs/`, `iosApp/` — sudah diganti saat batch branding (83 file modified).
3. Nama APK output: `app-github-debug.apk` (flavor github) — label tampil di launcher = DeepSHU.
