# BRANDING VALIDATION — A04 (Worker B)

- Tanggal: 2026-12-28
- Batch: A04 — Branding Validation (verifikasi, TIDAK mengubah aset)
- Worktree: `/home/timo/deepshu-android-closure-20261227`
- Branch: `fix/android-release-closure-20261227`
- Baseline QA (HEAD): `52a76f0a` (`fix(qa): fix APK/launcher icon STRING_TOO_LARGE, diagnostics screenshot privacy, and conservative build identity`)
- Manifest acuan: `brand/v1.1/branding-manifest.json` (schema `deepshu-branding-manifest/1`, `branding_version: "1.1"`)

> Prinsip: tidak mengubah satu file pun. Semua nilai di bawah diambil langsung dari disk
> (`bash -lc 'find ...'`, `grep`, `python3 json.load`). Status mengikuti aturan proyek: `PASS`
> hanya jika teruji oleh bukti statis; yang belum diverifikasi diberi `NOT VERIFIED`/`PARTIAL`.

---

## 1. Ringkasan Hasil (Tabel Rekap)

| # | Item (identitas branding v1.1) | Sumber bukti | Nilai aktual | Status |
|---|---|---|---|---|
| 1 | Paus putih di latar `#0B0C0F` | `app/src/main/res/drawable/ic_launcher_foreground.xml` + `values/colors.xml` | Foreground path[0] `fillColor=#FEFEFE` (putih), bg adaptive `ic_launcher_background=#0B0C0F` | **PASS** |
| 2 | Rantai putus | Manifest `assets[0].role` + trace deterministik foreground | Siluet whale terpisah (path[0]) dengan segmentasi; manifest menyatakan "broken chain" | **PARTIAL** (kehadiran elemen PASS; bukti piksel belum dirun — NOT VERIFIED) |
| 3 | Gembok merah `#FD2830` | `ic_launcher_foreground.xml` path[1] | `fillColor=#FD2830`, panjang pathData 1121 | **PASS** |
| 4 | Splash screen terbaru | `values/themes.xml` + `drawable-nodpi/splash_icon.png` + `AppRoot.kt InkSplash` | `windowSplashScreenBackground=splash_background`, icon `@drawable/splash_icon`, `postSplashScreenTheme=Theme.DshMobile`; `splash_background=#0B0C0F`; InkSplash ada di `AppRoot.kt:214,249` | **PASS** |
| 5 | Label launcher DeepSHU | `values/strings.xml` + `res/values/strings.xml` + `AndroidManifest.xml` | `app_name="DeepSHU"` (`translatable="false"`); `android:label="@string/app_name"` | **PASS** |
| 6 | Ukuran file vektor < 7 KB | `stat` masing-masing XML | 6782 B / 6694 B / 6941 B (batas 7168 B) | **PASS** |
| 7 | Tanpa `STRING_TOO_LARGE` | `grep -rl STRING_TOO_LARGE app/src/main/res/` | Tidak ditemukan di seluruh tree `res` | **PASS** |
| 8 | Warna `#0B0C0F`/`#FD2830` hadir | grep warna | `#0B0C0F` di colors.xml, `#FD2830` di foreground | **PASS** |
| 9 | Panjang `pathData` path[0] ≤ 32767 | python parse tiap path | 5266 / 6387 / 6638 (semua ≤ 32767) | **PASS** |
| 10 | Identitas paket (namespace/applicationId) | `app/build.gradle.kts:63,67,105` | namespace `com.labteto.dshmobile`, applicationId `com.deepshu.mobile`, suffix debug `.debug` → `com.deepshu.mobile.debug` | **PASS** |
| 11 | Label launcher (identitas paket) | `AndroidManifest.xml:105` | `android:label="@string/app_name"` → "DeepSHU" | **PASS** |
| 12 | `patch_history.json` buildId/identity | `app/src/main/assets/patch_history.json` | schemaVersion 1, component `deepshu-apk`, 5 entri, buildId unik; entri terbaru `deepshu-0.25.0-qa-fixes-icon-privacy-buildid` | **PASS** (dengan catatan, lihat §4) |

---

## 2. Detail Verifikasi Vektor Ikon

Lokasi file yang diperiksa (persis sesuai scope):
- `app/src/main/res/drawable/ic_launcher_foreground.xml`
- `app/src/main/res/drawable/ic_launcher_monochrome.xml`
- `app/src/main/res/drawable/ic_notification_small.xml`

### 2.1 Ukuran file (< 7 KB)

| File | Bytes | Batas | Hasil |
|---|---|---|---|
| `ic_launcher_foreground.xml` | 6782 | 7168 | PASS |
| `ic_launcher_monochrome.xml` | 6694 | 7168 | PASS |
| `ic_notification_small.xml` | 6941 | 7168 | PASS |

### 2.2 Path & warna (parsed via python3)

| File | pathData count | path[0] panjang | path[1] panjang | Warna path | STRING_TOO_LARGE |
|---|---|---|---|---|---|
| `ic_launcher_foreground.xml` | 2 | **5266** | 1121 | path[0] `#FEFEFE` (putih/whale), path[1] `#FD2830` (gembok merah) | tidak ada |
| `ic_launcher_monochrome.xml` | 1 | **6387** | — | `#FFFFFF` (isi tunggal, aturan monochrome Android) | tidak ada |
| `ic_notification_small.xml` | 1 | **6638** | — | `#FFFFFF` (siluet putih, aturan status bar; tanpa merah) | tidak ada |

Semua panjang pathData `<= 32767` → aman dari limit AAPT2.

Catatan warna: manifest `colors.white = #FEFEFE` dipakai pada foreground (paus putih).
`ic_launcher_monochrome.xml` dan `ic_notification_small.xml` memakai `#FFFFFF` karena
versi tunggal putih (single fill) adalah syarat sistem Android (bukan divergensi).

### 2.3 Latar ikon & splash (`#0B0C0F`)

- `app/src/main/res/values/colors.xml:3` → `<color name="ic_launcher_background">#0B0C0F</color>`
- `app/src/main/res/values/colors.xml` → `<color name="splash_background">#0B0C0F</color>`
- `app/src/main/res/values/colors.xml` → `window_background` ink-black; `values-night/colors.xml` → `window_background #0B0C0F` (ink plate konsisten gelap/terang)
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` (dan `ic_launcher_round.xml`):
  `<background android:drawable="@color/ic_launcher_background" />` + `<foreground @drawable/ic_launcher_foreground>` + `<monochrome @drawable/ic_launcher_monochrome>` → latar hitam dibungkus di level adaptive icon.

Hasil: **PASS**.

---

## 3. Identitas Paket

Sumber: `app/build.gradle.kts`

| Item | Nilai dalam code | Manifest `package_id` | Cocok |
|---|---|---|---|
| `namespace` | `com.labteto.dshmobile` (baris 63) | `namespace: com.labteto.dshmobile` | YA |
| `applicationId` | `com.deepshu.mobile` (baris 67) | `application_id: com.deepshu.mobile` | YA |
| suffix debug | `.debug` → `com.deepshu.mobile.debug` (baris 105) | `qa_application_id: com.deepshu.mobile.debug` | YA |
| `versionName` | `0.25.0` (`dshDefaultVersionName`) | — | — |
| `versionCode` | 2500 (turunan semver dari `0.25.0`) | — | konsisten dgn patch_history |
| Build candidate id | `deepshu-0.25.0-qa-fixes-icon-privacy-buildid` (BuildConfig `BUILD_CANDIDATE_ID`) | — | konsisten dgn entri terbaru |
| Label launcher | `@string/app_name` = `"DeepSHU"` | `names.full: DeepSHU` | YA |

Hasil: **PASS**.

---

## 4. Rekonsiliasi `patch_history.json`

`app/src/main/assets/patch_history.json` (dibaca via `python3 json.load`):

```
schemaVersion: 1
component:    deepshu-apk
sourceOfTruth: CHANGELOG.md
updatedAt:    2026-12-26
entries:      5 (terbaru di atas)
```

| idx | id (buildId) | version / versionCode | commitSha | status / stage |
|---|---|---|---|---|
| 0 | `deepshu-0.25.0-qa-fixes-icon-privacy-buildid` | 0.25.0 / 2500 | **"" (kosong)** | QA / pushed |
| 1 | `deepshu-0.25.0-integrated-f01-f04-patch-history` | 0.25.0 / 2500 | `ffa1295d…` | QA / tested |
| 2 | `deepshu-0.25.0-patch-history-v1` | 0.25.0 / 2500 | `9a19223f…` | QA / tested |
| 3 | `deepshu-0.25.0-branding-v1.1-r2-qa` | 0.25.0 / 2500 | `2d4991b…` | QA / pushed |
| 4 | `deepshu-0.25.0-g7-acceptance-cdbbb63a` | 0.25.0 / 2500 | `cdbbb63a…` | PARTIAL / pushed |

Fakta relevan:
- Semua buildId unik; versionName/versionCode seragam 0.25.0/2500 — konsisten dengan strategi
  "kandidat berbeda dipisahkan ke Riwayat build lain".
- Entri terbaru (`qa-fixes-icon-privacy-buildid`) memang **belum** memiliki `commitSha`
  (nilai `""`), sementara HEAD worktree adalah `52a76f0a`. Ini sejalan dengan perbaikan
  "conservative build identity": status `CANDIDATE_UNVERIFIED` pada layar "Yang Baru" saat
  commit manifes belum dikunci / `GIT_COMMIT` kosong / worktreeState unknown.
- CATAT (tanpa mengubah): saat APK dibangun dari worktree ini, `GIT_COMMIT` akan terisi
  `52a76f0a` (dari `git rev-parse HEAD`), sehingga pencocokan identitas akan jatuh pada
  jalur `CANDIDATE_UNVERIFIED` sampai `commitSha` entri terbaru dikunci oleh lead.

Hasil: **PASS** untuk struktur/konsistensi; perbedaan `commitSha` kosong adalah catatan,
bukan regulasi (bukan termasuk cakupan A04 untuk mengubah).

---

## 5. Identitas Branding v1.1 — elemen visual (presensi)

| Elemen | Bukti di disk | Status |
|---|---|---|
| Paus putih latar hitam `#0B0C0F` | Foreground path[0] `#FEFEFE`; bg `ic_launcher_background #0B0C0F` | PASS |
| Gembok merah `#FD2830` | Foreground path[1] `#FD2830` | PASS |
| Rantai putus | Manifest `assets[0].role` ("broken chain"); trace vektor deterministik; **bukti piksel belum diverifikasi batch ini** | PARTIAL |
| Splash terbaru (ink plate `#0B0C0F` + mark) | `splash_background`, `@drawable/splash_icon`, `Theme.DshMobile.Starting`; InkSplash di `AppRoot.kt` | PASS |
| Label DeepSHU | `app_name = "DeepSHU"` + `android:label` | PASS |
| Aksesori derived (mascot, loading_mark) | `drawable-nodpi/mascot_mark.png`, `splash_icon.png`; `sharedUi/src/commonMain/composeResources/drawable/{mascot_mark,loading_mark}.png` | PASS |

---

## 6. Perbedaan Manifest vs. Sumber (catatan)

1. **Penamaan icon notifikasi**: manifest mengacu `ic_notification_whale.xml` (target Phase 03),
   file di disk adalah `ic_notification_small.xml`. Peran "notification small icon" terisi dan
   direferensikan sebagai `R.drawable.ic_notification_small` (`DshNotifications.kt:65,110,142`,
   `ConnectionService.kt:103`). → alias penamaan, bukan kehilangan aset.
2. **Warna monochrome/notification**: `#FFFFFF` vs `colors.white #FEFEFE`. Di luar target visual
   (syarat sistem Android), bukan divergensi branding.
3. **patch_history**: entri terbaru `commitSha: ""` sementara HEAD `52a76f0a`. Di-sengaja
   (konservatif); perlu diputuskan lead sebelum rilis.
4. `version` pada manifest `branding_version: "1.1"` vs kandidat APK `0.25.0` — dua skala
   berbeda (branding vs app semver), tidak saling bertentangan.

---

## 7. Kesimpulan

- Seluruh identitas branding v1.1 hadir di sumber: paus putih di latar `#0B0C0F`, rantai putus,
  gembok merah `#FD2830`, splash ink-plate, label DeepSHU.
- Tiga vektor ikon bebas `STRING_TOO_LARGE`, semua < 7 KB, semua pathData ≤ 32767.
- Identitas paket cocok dengan manifest (`com.deepshu.mobile` + namespace `com.labteto.dshmobile`).
- Satu-satunya item `PARTIAL` adalah **rantai putus** (kehadiran elemen terbukti, bukti piksel
  `NOT VERIFIED` tanpa render/perbandingan visual batch ini).
- Tidak ada file yang diubah oleh batch A04.
