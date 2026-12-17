# MODE INTEGRATION — bagaimana "mode" ada di DSHU dan apa yang diimplementasikan

Dokumen ini memisahkan empat konsep yang backend DSHU **bedakan**, karena menyamakannya
menghasilkan integrasi yang salah.

## 1. Empat konsep yang berbeda

| Konsep | Apa itu | Di mana di backend | Dipakai aplikasi |
|---|---|---|---|
| **Agent preset** | Rangkaian plugin yang membentuk seorang agen. Inilah yang orang sebut "mode". | `packages/preset/agent-preset-registry` | ya — pemilih mode, chip aktif, default sesi baru |
| **Mode dossier** | Berkas yang dikelola mode khusus: ledger kasus `.security/`, `.reverse/`, materi tulisan `story/`. | `packages/api/mode-dossiers` (16 `@Remote`) | **belum** |
| **Execution policy** | Kebijakan tingkat eksekusi (sensitive confirmations, approval). | `agent-preset-registry` (`SensitiveConfirmationPolicy`) | belum |
| **Permission state** | Preset izin per sesi (read-only / workspace-write / full). | `packages/interaction/permission-presets` | ya, terpisah |

Kesalahan yang harus dihindari: memperlakukan `modeDossiers/*` sebagai pemilih mode. Ia tidak
memilih apa pun — ia membaca dan menulis berkas milik mode yang **sudah** dipilih.

## 2. Mode = agent preset: bukti kontrak

- `packages/client/ui-agent-preset/src/client/index.ts:54` — slot `'conversation.mode.notice'`
  dengan owner `{ modeId: string | undefined }`.
- `:63` — slot `'settings.mode.materials'` dengan owner `ModeMaterialsOwnerProps`.
- `:69` — komentar backend: *"Preset identity being configured on the mode page"*.
- `:53` — `agentPresets/list` menjawab `{presets:[{id, name?, description?, order?, broken?, isDefault}]}`.

Jadi di backend ini, `modeId` **adalah** preset id. Tidak ada pemilih mode terpisah.

## 3. Tujuh preset bawaan

`packages/preset/agent-preset-registry/src/display.ts:43-51`:

| id | Nama yang ditampilkan aplikasi |
|---|---|
| `standard` | Standard mode |
| `writing` | Writing mode |
| `security` | Security mode |
| `reverse` | **Reverse Engineering mode** |
| `ptc` (`code` = alias lama) | PTC mode |
| `minimal` | Minimal mode |
| `cordis` | Creator mode |

Preset bawaan **tidak** mengirim `name`: host membacanya dari `preset.yml` yang ditulis dalam
bahasa Mandarin, jadi klien yang harus menerjemahkan. Sebelum Putaran I tabel klien hanya
mencakup empat dari tujuh, sehingga `reverse` tampil sebagai id mentah.

## 4. Yang diimplementasikan Putaran I

| Kemampuan | File | Bukti |
|---|---|---|
| Nama + deskripsi `reverse`/`security`/`writing` | `sharedUi/.../ChatLabels.kt`, `composeResources/values/strings.xml`, `values-in/strings.xml` | tabel `builtInPresetStrings` |
| Chip mode aktif sepanjang sesi | `app/.../ChatScreen.kt` | `agentPresetLabel` tanpa syarat `blank` |
| Kebijakan default sesi baru | `core/.../DshApiClient.kt` (`newConversationDefaultPolicy`, `setNewConversationDefault`), `core/.../AgentPresetDtos.kt`, `sharedUi/.../SessionStore.kt`, `app/.../SheetPresets.kt` | tiga RPC-argumen tunggal `mode` |

`NewConversationDefaultMode` (`agent-preset-registry/src/types.ts:29`) punya tiga nilai:

- `always-default` — sesi baru memakai default deployment, mengabaikan riwayat.
- `last-conversation` — mengikuti mode percakapan sukses terbaru, global.
- `last-conversation-in-workspace` — mengikuti yang terbaru di dalam proyek yang sama.

Nilai keempat, `UNKNOWN`, adalah placeholder klien untuk nilai yang mungkin ditambahkan harness
kemudian; ia tidak pernah dikirim balik (lihat `wireValue`).

## 5. Batasan yang dihormati

- UI tidak pernah menampilkan mode sebagai aktif sebelum `agentPresets/list` atau
  `agent-preset/selected` menyatakannya.
- Security-entry tetap berlaku penuh: pemilihan preset bergerbang tetap membuka dialog notice
  dan tidak melewati acknowledgement (`SessionStore.selectAgentPreset` →
  `NEEDS_CONFIRMATION`).
- Bagian "Mode untuk sesi baru" tidak digambar bila host tidak menjawab
  `newConversationDefaultPolicy`; tidak ada tombol untuk fitur tanpa implementasi.
- Mode dossier (`modeDossiers/*`) **tidak** diklaim tersedia. Lihat
  `BACKEND_PATCH_REQUIREMENTS.md` §2.

## 6. Yang belum ada

- Permukaan dossier: ledger kasus, materi tulisan, `inspectSample`, `reaSettings`/`probeRea`.
  Ini pekerjaan UI baru yang besar, bukan cacat integrasi.
- Konfigurasi per-mode (`settings.mode.materials`) — hanya relevan setelah dossier ada.
