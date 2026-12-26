# Template Entri Patch — SHU Patch History v1.0

Salin blok ini ke `CHANGELOG.md` (dan untuk DeepSHU APK, padankan dengan entri terstruktur di `app/src/main/assets/patch_history.json`).

```markdown
## [<versi>] - <YYYY-MM-DD> | <label-kandidat> | Status: <WIP|QA|PARTIAL|BLOCKED|FAIL|STABLE> | Tahap: <committed|pushed|tested|released>

**Komponen**: `<nama-komponen>`
**Ringkasan**: <penjelasan 1-2 kalimat yang mudah dipahami pengguna/operator>

### Ditambahkan
- <item atau "Tidak ada.">

### Diperbaiki
- <item atau "Tidak ada.">

### Diubah
- <item atau "Tidak ada.">

### Dampak Pengguna / Operator
- <dampak nyata, perubahan alur, atau kebutuhan migrasi>

### Keterbatasan & Masalah Diketahui
- <masalah terbuka, ID temuan seperti F-01, atau "Belum ada temuan baru (NOT VERIFIED pada perangkat fisik).">

### Bukti Pengujian
- **Lulus**: <perintah, jumlah tes, SHA kandidat, atau "Tidak ada.">
- **Gagal**: <ringkasan kegagalan atau "Tidak ada.">
- **NOT RUN**: <tes yang belum dijalankan beserta alasan>
- **BLOCKED**: <tes yang terblokir lingkungan beserta bukti>

### Rujukan & Artifact
- Branch: `<branch>`
- Commit/Base SHA: `<sha>`
- CI Run / Issue: `<run-id atau tautan>`
- Artifact: `<nama file + sha256 hanya jika artifact benar-benar ada; jika belum ada tulis "Belum ada">`
```

Catatan penting:
- Jangan menaruh checksum sebuah arsip/APK di dalam arsip/APK yang sama.
- Jangan menaruh token, kredensial, path pribadi, atau data sesi.
- Jangan gunakan label `STABLE` hanya karena build sukses.
