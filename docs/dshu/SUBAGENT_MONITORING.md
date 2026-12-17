# SUBAGENT MONITORING — apa yang host benar-benar terbitkan

Dokumen ini mencatat kontrak subagent yang nyata dan apa yang ditampilkan aplikasi. Aturan
utamanya satu: **jangan menampilkan angka yang host tidak berikan.**

## 1. Kontrak yang ada

### Catalog (keanggotaan)

`packages/subagent/subagent/src/projection-types.ts:35-43` — `SubagentCatalogEntry`:

| Field | Arti |
|---|---|
| `id` | session id anak, stabil lintas aktivasi |
| `createdAt` | waktu katalog induk mencatat anak |
| `mode` | `one-shot` \| `continuable` \| `external` \| `unknown` |
| `label` | label pembuatan (opsional untuk anak satu-kali) |
| `name` | nama unik di antara anak induk (harness 0.2.2-rc.2) |

### Activity (apakah ada sesi residen)

`packages/subagent/subagent/src/control-types.ts:27-37`:

```ts
readonly activity: 'running' | 'inactive'
```

Backend sendiri menuliskan batasnya: *"This does not encode a durable outcome or guarantee
continuation delivery."*

**Jadi `inactive` bukan `completed`.** Aplikasi tidak boleh menyamakannya, dan tidak.

### Timing (durasi turn)

`projection-types.ts:46-61` — `SubagentTimingProjection`:

| Field | Arti |
|---|---|
| `settledMs` | total milidetik turn yang sudah ditutup |
| `active` | `{since, through}` turn yang masih terbuka |
| `lastTurnCompleted` | apakah turn tertutup terakhir selesai normal; absen saat turn terbuka |

### Batas konkuren

`packages/subagent/subagent/src/index.ts:200-201`:

- `maxDepth` default `1`, min `0`.
- `maxActiveSubagents` default **8**, min **1**.

Batas ini milik konfigurasi backend dan dibaca lewat `settings/describe` (namespace `subagent`).
Tidak ada batas 2 di runtime mana pun.

## 2. Empat keadaan yang aplikasi bedakan

`core/.../dto/SubagentMonitor.kt` → `SubagentState`:

| Keadaan | Kondisi | Teks UI |
|---|---|---|
| `WORKING` | `activity == running`, atau turn terbuka | "Berjalan" |
| `FINISHED` | turn tertutup terakhir selesai normal | "Tidak aktif" + fakta turn selesai |
| `STOPPED` | turn tertutup terakhir **tidak** selesai normal | "Tidak aktif" + fakta berhenti |
| `IDLE` | host tidak menyatakan apa pun | "Tidak aktif" |

`IDLE` sengaja bukan `FINISHED`: ketiadaan informasi bukan bukti penyelesaian.

## 3. Angka yang ditampilkan

Subjudul sheet: **"Bekerja: N dari M"**

- `N` = jumlah anak dengan `activity == running`.
- `M` = `subagent.maxActiveSubagents` dari `settings/describe`, atau **tidak ditampilkan** bila
  gagal dibaca (maka hanya `N`).
- `atLimit` hanya benar bila `N >= M`. Batas adalah batas, bukan target: satu anak dengan batas
  delapan normal dan digambar sebagai baris biasa, bukan grid slot kosong.

Tidak ada persentase, tidak ada estimasi sisa waktu, tidak ada progress bar per anak.

## 4. Perubahan Putaran I

| Perubahan | File |
|---|---|
| `SubagentTiming` + `subagentTimingFrom` + `SubagentState` + `SubagentSummary` | `core/src/commonMain/.../dto/SubagentMonitor.kt` (baru) |
| `createdAt` dibawa dari katalog ke DTO | `core/.../dto/SubagentDtos.kt` |
| Subjudul hitungan + waktu mulai per baris | `app/.../SheetSubagents.kt` |
| Batas efektif dibaca dari `settings/describe` | `sharedUi/.../SessionStore.kt` (`refreshSubagentLimit`) |
| 18 test | `core/src/commonTest/.../dto/SubagentMonitorTest.kt` (baru) |

## 5. Yang tidak ada dan tidak dikarang

- Persentase progres per anak — tidak ada di kontrak.
- Riwayat aktivitas per anak — tidak ada RPC-nya.
- Error/alasan berhenti yang dinamai — hanya `lastTurnCompleted` boolean.
- Prompt batch untuk banyak anak — `subagents/prompt` bekerja per anak.

## 6. Batas dari Guardian

Guardian punya `max_parallel_subagents` (tabel kapasitas: NORMAL 4, WARNING 2, CRITICAL 0,
RECOVERY 1→2→4), tetapi itu batas **host**, bukan batas yang terlihat lewat backend DSHU.
Aplikasi tidak membaca state Guardian dan tidak boleh menampilkannya sebagai batas subagent
harness. Lihat `GUARDIAN_COMPATIBILITY.md`.
