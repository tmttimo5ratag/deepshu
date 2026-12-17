# BACKEND PATCH REQUIREMENTS — usulan, belum diterapkan

Semua butir di bawah adalah usulan untuk repo backend
`tmttimo5ratag/deepseek-harness-uncensored-id`. **Tidak ada satu pun yang dieksekusi pada
Putaran I.** Backend tidak diubah; dokumen ini memisahkan pekerjaan aplikasi dari pekerjaan backend.

## 1. Persentase progres subagent (prioritas rendah)

**Masalah:** klien tidak bisa menampilkan progres karena kontrak tidak punya angkanya.

**Kontrak sekarang** (`packages/subagent/subagent/src/projection-types.ts:46-61`): hanya
`settledMs`, `active{since,through}`, `lastTurnCompleted`.

**Usulan:** tambahkan field opsional ke `SubagentTimingProjection`:

```ts
/** 0..1, dipublikasikan hanya bila Host tahu jumlah langkah turn yang terbuka. */
readonly progress?: number
```

Bila tidak bisa dihitung secara jujur, **jangan** tambahkan. Persentase karangan lebih buruk
daripada tidak ada persentase. Aplikasi sudah menampilkan yang ada tanpa angka ini.

## 2. Dossier mode (prioritas sedang, pekerjaan besar)

**Masalah:** 16 `@Remote` di `packages/api/mode-dossiers/src/index.ts` tidak dipakai aplikasi.

**Bukan** cacat integrasi: aplikasi belum punya permukaan dossier. Kalau ingin dipakai, yang
dibutuhkan dari sisi backend hanyalah dokumentasi klien yang lebih eksplisit tentang:

- bentuk `DossierInventory` (workspace identity, dua daftar kasus, registry tulisan, status tool);
- versi berkas `case.json` dan arti `expectedVersion` saat konflik;
- kode error `mode-dossier/mismatch`, `already-exists`, `referenced`, `conflict`.

Usulan kecil yang membantu: satu RPC `modeDossiers/capabilities` yang menyatakan mode mana yang
punya dossier di workspace ini, supaya klien bisa menyembunyikan panel tanpa mencoba delapan RPC.

## 3. Kapasitas host yang terlihat klien (prioritas tinggi untuk integrasi Guardian)

**Masalah:** Guardian (`shu-guardian`) menahan build dan membatasi worker, tetapi backend DSHU
tidak menyatakannya ke klien. Klien tidak bisa membedakan "host sedang kelelahan" dari "permintaan
saya salah".

**Usulan:** RPC baru `server/capacity` (nama bebas) yang menjawab:

```ts
{
  state: 'NORMAL' | 'WARNING' | 'CRITICAL' | 'RECOVERY',
  maxParallelSubagents: number,   // batas efektif saat ini
  allowHeavyBuild: boolean,
  reason?: string                 // alasan state, tanpa data sensitif
}
```

Plus kode error yang dipetakan klien ketika pekerjaan ditolak karena kapasitas, misalnya
`server/capacity-exhausted`, sehingga UI bisa menawarkan "coba lagi nanti" alih-alih error mentah.

**Prasyarat:** `shu-build` terpasang di host dan state Guardian dapat dibaca oleh service DSHU.
Keduanya belum benar saat ini (lihat `GUARDIAN_COMPATIBILITY.md` §2 dan §5).

## 4. Prompt batch subagent (prioritas rendah)

**Masalah:** `subagents/prompt` bekerja per anak. Mengirim instruksi ke empat anak berarti empat
panggilan.

**Usulan:** `subagents/promptMany` yang menerima daftar `{parentSessionId, childSessionId, mode,
content, requestId}` dan menjawab satu receipt per anak, atau error per anak bila ada yang gagal.
Perlu keputusan tentang semantik parsial: apakah satu kegagalan membatalkan seluruh batch.

**Tidak** diusulkan sebagai cara memaksa empat anak berjalan paralel. Batas paralel adalah
`maxActiveSubagents` dan harus tetap dihormati.

## 5. Panel token (prioritas rendah)

**Masalah:** `maxTokens` hanya di-decode (`Events.kt:361`, `LlmDtos.kt:51`); tidak ada UI.

**Usulan backend:** bila ingin aplikasi menampilkan sisa anggaran, backend perlu menerbitkan
pemakaian terhadap batas, bukan hanya batasnya. Tanpa itu, aplikasi tidak boleh menampilkan
persentase — dan saat ini tidak menampilkannya.

## 6. Admission resource yang lebih luas

**Masalah:** hanya 413 `TOO_LARGE` dan `workspace/session-active` yang dipetakan klien
(`ArchiveActivity.kt:83`).

**Usulan:** dokumentasikan seluruh kode penolakan admission yang bisa muncul (ukuran, kuota,
kapasitas, izin) beserta arti tiap kode, supaya klien dapat memetakan semuanya ke pesan yang bisa
ditindaklanjuti. Ini pekerjaan dokumentasi kontrak, bukan perubahan perilaku.

## 7. Yang sengaja tidak diusulkan

- Menurunkan `maxActiveSubagents` menjadi 4 sebagai default backend. Batas itu keputusan
  deployment; klien harus membaca nilainya, bukan mengasumsikan.
- Menambahkan RPC "mode" terpisah. Mode sudah **adalah** agent preset di repo ini; RPC baru akan
  membuat dua sumber kebenaran.
