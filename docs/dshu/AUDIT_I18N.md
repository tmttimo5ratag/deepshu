# AUDIT I18N — Fase 9

Repo: fork/dev @ mobile. Target: Bahasa Indonesia (values-in) + Inggris (default), tanpa merusak locale lain.

## Temuan

| Item | Nilai | Status |
|---|---|---|
| values-in/strings.xml | 437 key, lengkap | PASS |
| Placeholder locale lain | 32 file strings_*.xml (EN placeholder, tidak kosong) | PASS |
| XML valid | semua file parse OK | PASS |
| missing key | 0 (app_name non-translatable) | PASS |
| app_name default | `DeepSHU` | PASS |
| values-in/app_name | `DeepSHU` (nama produk, tidak diterjemahkan) | PASS |
| resConfigs | belum dideklarasikan eksplisit di build.gradle.kts (TODO kecil) | TODO |

## Bukti

```
ls app/src/main/res/values-in/                    → strings.xml (437 key)
ls app/src/main/res/ | grep values                → 11 locale + values-in
python3 -c "import xml.etree.ElementTree as ET; ET.parse(...)" → valid semua
diff key set values/ vs values-in/                → 0 missing
```

## Rekomendasi

1. Tambah `resourceConfigurations += listOf("en", "in")` di `app/build.gradle.kts` defaultConfig bila ingin memangkas APK (opsional, tidak blokir).
2. Kalau nanti menambah locale, copy dari values-in sebagai basis terjemahan.
3. Compose resources (`composeResources/values-in`) sudah tersedia untuk modul shared (11 locale).
