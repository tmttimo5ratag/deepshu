# COMPATIBILITY — DeepSHU Mobile vs deepseek-harness-uncensored-id

Fork: fork/dev @ mobile SHA `9f90da4214f0446aaab3486eb310c41d226337af` (tmttimo5ratag/deepseek-harness-uncensored-id).
Backend referensi: `/tmp/dshu-backend-ref` SHA `29ec5f30b18beb6350cc1fe69034ac6c53d91e8c`, root package.json version **0.2.3-alpha.4** (GPL-3.0-or-later).
Metode audit: statis (baca kode kedua sisi, dikutip `file:baris` pada SHA di atas) **plus** eksekusi suite conformance end-to-end (bagian 8). Backend yang benar-benar diuji conformance: checkout harness terpasang via `DSH_HARNESS_SRC` (garis keturunan `29ec5f30`), diboot nyata dengan `--profile web`.

## 1. Ringkasan

Klien mobile sudah ditulis untuk protokol harness 0.1.2–0.2.2 (baseline `DshCore.PROTOCOL_BASELINE`, label 0.2.2-rc.5 per docs/COMPATIBILITY.md upstream). Backend referensi 0.2.3-alpha.4 meneruskan garis keturunan yang sama: auth token→cookie, mux `/api/remote.mux`, envelope `client-request`/`server-response`, dan semua namespace inti yang dipakai klien terdaftar di gateway.

## 2. Transport & autentikasi (COCOK, dibaca kedua sisi)

| Fitur | Klien | Server | Status |
|---|---|---|---|
| Envelope RPC | `Envelopes.kt:34,102-115` — POST `/api/<ns>/<m>`, JSON `client-request{rpcId,method,payload}` → `server-response` | gateway typert (`packages/api/gateway`), `Reflect.get(binding,'namespace')` gateway/src/index.ts:387 | COCOK |
| Pertukaran token | `HarnessSession.exchange` HarnessSession.kt:46-67 — `GET /?token=…`, redirect tak diikuti, ambil `Set-Cookie` berawalan `dsh-auth-` (:34,:71-81) | `authorizeIndex` browser-auth.ts:324-356 — `GET /` + `token` tunggal → **303** + Set-Cookie `dsh-auth-<hash authority>` (nama regex `^dsh-auth-[A-Za-z0-9_-]{43}$` browser-auth.ts:19-21); salah → **401** | COCOK |
| CONNECT | klien direct: cookie dari index; relay: `RelayPairing.kt` `/relay/pair`,`/relay/health`, payload `dsh-relay-pair` v1, deadline 8s/12s, Retry-After 429 (default 60s) | `CONNECT_PATH='/connect'` connect-protocol.ts:7, route `auth:'anonymous'` index.ts:63, handler `authorizeConnect` → **302** `./api/remote.mux` + cookie v2, param `interactions` (`answer|none`, >1 → 400) browser-auth.ts:385-407 | COCOK (klien 0.1.2 tak memakai `/connect`; perjalanan via cookie index — bukti tinggal live test) |
| Mux WebSocket | `KtorMuxSocket.kt` — `/api/remote.mux`, header Host di-spell manual + Cookie sesi (:157-159), 401 vs 403 dibedakan (:68-75) | `REMOTE_STREAM_MUX_PATH` stream-protocol.ts:8, upgrade `auth:'required'` gateway/src/index.ts:278-285, peer tanpa cookie → socket.destroy (authentication-token/src/index.ts:82-95) | COCOK |
| Heartbeat mux | Ktor default session menjawab ping (KtorMuxSocket.kt komentar keep-alive) | server heartbeat 2000 ms, MAX_MISSED_HEARTBEATS 2 (gateway stream-server.ts:42,134-152) | COCOK (peran sisi klien pasif) |
| Kompresi | OkHttp/Ktor permessage-deflate otomatis | `permessage-deflate` level 1 default (stream-server.ts:52,85-87) | COCOK |
| Backoff reconnect | `LoopConfig` ConnectionLoop.kt:113-133 — base 500 ms, factor 2.0, max 10 s, jitter [cap/2,cap], streamOpenTimeout 3 s, readyTimeout 5 s | — (kebijakan klien) | COCOK internal |
| Klasifikasi error | `TransportFailure` verdict: REFUSED/TIMEOUT/DNS/UNREACHABLE/TRUST_FENCE(403)/UNAUTHENTICATED(401)/NOT_FOUND/TOO_LARGE/RATE_LIMITED/UPSTREAM_DOWN | server menghasilkan 401/403/429+Retry-After/502 sesuai jalur auth fence | COCOK |
| Host/Origin fence | klien menghormati 403 TRUST_FENCE | `isTrustedApiRequest` api-request-trust.ts:121-160: Host wajib loopback/bind-literal/`trustedHosts`; `sec-fetch-site: cross-site` ditolak; Origin `null` ditolak; deny 403 (rpc-host.ts:87-93,118) | COCOK |

## 3. Endpoint per fitur (klien → server)

Format: fitur | klien (file:baris) | server | status.

| Fitur | Klien | Server | Status |
|---|---|---|---|
| Sesi: list/search/create/delete/rename/fork/page/projections/prompt/attachment/updateQueue/cancel/selectModel/modelCatalog/canOpenWorkspacePath/openWorkspacePath | `DshApiClient.kt` :385-472 | session-controller/src/index.ts `@Remote` :436-853 (semua nama ada) | COCOK |
| Stream sesi: session/follow, session/control | SessionStore.kt:1047,2165,3093 (`mux.openStream`) | `follow` :842 (stream), `control` :863 (stream) | COCOK |
| Workspace: create/rename/delete/insertBefore/insertSessionBefore/archive/unarchive/pin/unpin + stream workspace/follow | DshApiClient.kt:526-563,827; SessionStore.kt:1055 | workspace-controller/src/index.ts :90-205 (`follow` stream :205) | COCOK |
| File workspace: list/read/readAll/readBytes/readRelated/stat + stream workspaceFiles/changes | DshApiClient.kt:833-860; WorkspacePanels.kt:321,336 | workspace-files/src/index.ts :276-433 (`changes` stream :433); limit default maxBytes 2 MiB, maxFileBytes 32 MiB | COCOK |
| Terminal: environment/shells/list/create/rename/close + stream retain/attach/follow; write+resize pre-alpha.3 fallback | DshApiClient.kt:889-907; TerminalPanel.kt:381,525,650 | terminal-controller/src/index.ts :154-355 — unary `environment,shells,list,create,rename,close,readScreen,inspectActivity`; stream `watch` :278, `retain` :312, `attach` :329 (input via uplink `TerminalInput` write/resize — types.ts:121-124) | COCOK; fallback klien untuk host pra-alpha.3 tetap ada |
| Background jobs: job/kill + stream job/list, job/follow | DshApiClient.kt:574; SessionStore.kt:2216,2241 | job-controller/src/index.ts `list` :78, `follow` :93, `kill` :112 | COCOK |
| Goals: get/edit/pause/resume/complete/clear/create | DshApiClient.kt (`goals/*`) | goal/goal/src/index.ts `@Remote` :279-646 | COCOK |
| Subagents: list/prompt/interruptByParent/interruptByUser | DshApiClient.kt:486-511 | subagent/subagent/src/index.ts:214 | COCOK |
| Pertanyaan/approval | event `user-questions/request` (waterfall), `approval/request` (waterfall); jawaban via `userQuestions/answer`, `approval/*` | interaction/user-questions/src/index.ts:86; interaction/user-approval/src/index.ts:178; allowlist event packages/api/remotes/src/remote-events.ts:17,65 | COCOK |
| Preset: agentPresets/list,read,select; permissionPresets/catalog | DshApiClient.kt:585-600,824 | preset/agent-preset-registry/src/index.ts:105; interaction/permission-presets/src/index.ts:213 | COCOK |
| Settings: describe/openSettingsDocument/update/replace/mutate | DshApiClient.kt:663-733 | settings-controller/src/index.ts:86 | COCOK |
| Credentials: describe/set/unset | DshApiClient.kt:743 | settings-controller/src/credentials.ts:71 | COCOK |
| LLM: listProviders/listConfigurableProviders/discoverModels | DshApiClient.kt:754-769 | llm/llm/src/index.ts:348 | COCOK |
| Feedback: messageFeedback/list,put,delete | DshApiClient.kt:909-916 | feedback/message-feedback/src/index.ts:136 | COCOK |
| Lampiran upload | envelope `fileUploads/upload` (base64, cap 300 MiB) DshApiClient.kt:940-946; raw `POST /api/session/uploadFileBinary` FILE_UPLOAD_PATH :104, 941-995 (octet-stream, query sessionId+name, 404 → capability-unavailable) | client/file-upload/src/index.ts:69 (service), protocol.ts:2 `FILE_UPLOAD_PATH`, POST wajib, 415 non-octet-stream, 400 tanpa sessionId; batas gambar 50 MiB/file, 20 img, 200 MiB/pesan (attachment-local/src/index.ts:36-40) | COCOK |
| Export sesi | `GET /api/session.export?sessionId=…[&includeDescendants=true]` DshApiClient.kt:1075 | session-query/session-log-export/src/routes.ts:7 `SESSION_LOG_EXPORT_PATH='/api/session.export'` (+ `/api/session.markdown`) | COCOK |
| Skill & plugin | skills/list; pluginInventory/list (404 → capability-unavailable); pluginManager/* (10 metode); pluginMarket/* di MarketApi.kt:30-51; fileReferences/list | skill/skill/src/index.ts:377; host/plugin-inventory/src/index.ts:55; boot/plugin-manager/src/index.ts:372; boot/plugin-market/src/index.ts:137; session-controller/src/file-references.ts:22 | COCOK |
| Directory picker | directoryPicker/list,pick,createDirectory DshApiClient.kt:359+ | host/directory-picker/src/index.ts:105; api/workspace-controller/src/directory-picker.ts:46 | COCOK |
| Account: 11 endpoint (state/profile/balance/notifications/signIn/cancelSignIn/signOut/bonus) | DshApiClient.kt:142-208 | account/deepseek-account/src/index.ts:139 (`namespace 'account'`) | COCOK |
| Lain yang dipakai klien: cotTranslation, balance, spending, modeDossiers, remoteAccess, fileUploads, team/agentTeams, mcpManager, schedule, memory | string endpoint core/wire | semuanya terdaftar (lihat tabel namespace laporan audit) | COCOK |

## 4. Selisih & risiko

1. **`$events/result`** — klien menjawab waterfall via `DshApiClient.kt:1045-1050` (`REMOTE_EVENT_RESULT_ENDPOINT` StreamProtocol.kt:52); backend gateway memakai nama sama (`stream-protocol.ts:14`). COCOK, tapi perilaku replays butuh uji live.
2. **`session/export` markdown** — backend juga punya `/api/session.markdown`; klien belum memakainya (tidak masalah, hanya fitur klien web).
3. **Terminal input** — backend 0.2.3 menerima input lewat uplink stream `terminal/attach`; klien mengirim `terminal/write`+`terminal/resize` unary hanya untuk host pra-alpha.3 (DshApiClient.kt:900-904, komentar "Pre-alpha.3 only"). Untuk backend ini jalur uplink yang dipakai. COCOK dengan syarat host ≥ 0.2.1-alpha.3.
4. **`host.describe`** — dihapus di 0.1.2; klien sudah tidak memanggil (HostDtos.kt komentar). COCOK.
5. **Namespace `plugins`/`permissions`** — tidak ada sebagai nama; klien sudah memakai `pluginManager`/`permissionPresets` yang benar. COCOK.
6. **`account/getState`** bersifat owner-only di backend (endpoint-classification.ts:158) — klien hanya memakainya setelah pairing penuh. Perlu dipastikan saat uji live.

## 5. Autentikasi & penyimpanan rahasia (klien)

- Token relay: **dienkripsi** AES-GCM di AndroidKeyStore (RelayCredentialStore.kt:111-151), blob `base64(iv):base64(ct)` di DataStore; rusak → dihapus + minta pairing ulang (:59-67). COCOK dengan tuntutan Bagian 7 master prompt.
- Cookie sesi harness: disimpan **plain** di DataStore per host (HarnessSessionStore.kt:31-39, komentar desain: hanya dipakai untuk harness loopback/direct; di balik relay tetap kosong). Risiko rendah, catatan eksplisit di kode.
- HostConfig: tanpa token (HostConfig.kt komentar `The bearer token is deliberately not here`), kredensial dipisah ke RelayCredentialStore. COCOK.
- Tidak ada host/token yang ditanam di source (dicek: hanya host loopback/test `127.0.0.1,10.0.2.2` di UpdateFeedOverride). COCOK dengan Bagian 7.

## 6. Updater & runtime (flavor github) — audit untuk Fase 8

- Feed APK upstream: `REPO="tmttimo5ratag/deepseek-harness-uncensored-id"` (UpdateFeed.kt:52), `https://api.github.com/repos/$REPO/releases/latest` (:55), host policy hanya github.com/api.github.com/objects.githubusercontent.com/release-assets (HTTPS 443, cek ulang per redirect) (:29-35).
- Override debug: file `update-feed-override.txt` di filesDir, hanya host loopback/10.0.2.2 (UpdateFeedOverride.kt:16-44); githubRelease selalu null.
- Runtime harness: `DEFAULT_MANIFEST_URL="https://github.com/sorsama/dsh-mobile-runtime/releases/latest/download/manifest.json"` (RuntimeInstaller.kt:374), Ed25519 `manifest.json.sig`, `minAppVersion` dicek (ManifestPolicy.kt:43-49), unduhan layer resumable (LayerDownloader.kt:21), auto-install default off (BuiltInHarnessHost.kt:205-211).
- Worker berkala: BackgroundUpdateCheck menumpang KeepAliveWorker, max 1×/hari, hanya jika setting check+notify aktif; RuntimeUpdates harian dengan constraint network+baterai.
- **Status fork**: dua jalur upstream ini harus dinonaktifkan/dialihkan sebelum rilis fork (Bagian 8 master prompt) — direncanakan di Fase 8.

## 7. Lokalisasi — data untuk Fase 9

- values-* yang ada: default(en), ar, bn, es, fr, hi, pt, ru, th, ur, zh-rCN (+values-night). **values-in BELUM ADA**.
- Compose resources mirror: `sharedUi/src/commonMain/composeResources/values{,-ar,-bn,-es,-fr,-hi,-pt,-ru,-th,-ur,-zh-rCN}`.
- Hardcoded Compose text praktis nol — semua UI via `stringResource`; pemakaian terpadat: PluginManagerScreen.kt (46), DetailsPanel.kt (35), PluginMarketView.kt (33) — semuanya resource.
- Teks updater di strings_updater.xml (65 entri).
- Baseline lint: `MissingTranslation` dan `ImpliedQuantity` = error (app/build.gradle.kts lint block) — penambahan values-in harus lengkap 100% key.

## 8. Hasil conformance (dijalankan, bukan hanya statis)

Suite: `:conformance:test` dengan `DSH_HARNESS_SRC=<harness checkout>` (backend ter-build, `system.node` ada). Hasil terakhir: **24/24 PASS** (12 suite, exit 0), termasuk 2 kegagalan lama yang sudah diperbaiki:

| Fitur | Hasil | Bukti |
|---|---|---|
| Handshake token→cookie, mux, RPC unary | PASS | HandshakeConformanceTest 4/4 |
| Sesi, workspace, terminal, job, preset, settings | PASS | Harness021 3/3, Harness022Rc5 3/3, HarnessSettings 4/4 |
| Protokol alpha.2 (termasuk pergantian direktori kerja) | PASS | HarnessAlpha2 1/1 — harness menulis `workspace-root/change` (nama lama `working-directory/change` sudah tidak di-commit); test kini mencari nama baru |
| Security-entry (preset security di web profile) | PASS | AgentPreset 2/2 — klien kini punya `securityEntryState`/`beginSecurityEntry`/`confirmSecurityEntry`/`cancelSecurityEntry`; handshake begin→wait→confirm dieksekusi test, bukan di-skip |
| TLS native, terminal attach, timed question, tool result, inbox, endpoint catalogue | PASS | masing-masing suite hijau |

Perbaikan: setup/handshake di `AgentPresetConformanceTest` + parity 4 RPC di `core/wire/DshApiClient.kt`; rename event di `HarnessAlpha2ConformanceTest`. Assertion lama tidak ada yang dilemahkan; 1 test regresi baru ditambahkan.

Catatan jujur: konfirmasi security-entry dieksekusi di level RPC oleh suite conformance. Sejak Putaran F aplikasi Android sudah punya dialog notice konfirmasi (`SheetPresets.kt` + `SessionStore.confirmPendingSecurityEntry`), tetapi dialog itu belum pernah dijalankan di perangkat — status perangkat tetap **UNTESTED** (lihat `DEVICE_QA.md`).

## 9. Belum terverifikasi (butuh host live / perangkat)

- Perilaku waterfall `$events/result` + reconnect tanpa duplikasi (butuh harness hidup atau conformance suite).
- `account/getState` owner-only terhadap koneksi non-owner.
- Upgrade mux 401 vs 403 melalui reverse-proxy TLS (Tailscale).
- Semua jalur di atas diverifikasi statis pada kode kedua sisi; belum ada uji runtime (Bagian 10 lapisan "Integrasi"/"Android").

## 9. Sumber

- Klien: core/wire/*, sharedUi/data/SessionStore.kt, app/src/main/connection/*, app/src/github{,Debug,Release}/* pada SHA 9f90da4.
- Server: packages/{api/gateway,api/session-controller,api/terminal-controller,api/job-controller,api/workspace-controller,api/workspace-files,host/authentication-token,client/connection,client/file-upload,goal/goal,account/deepseek-account,interaction/*,subagent/subagent,skill/skill,boot/plugin-manager,boot/plugin-market,host/plugin-inventory,feedback/message-feedback,preset/agent-preset-registry,settings-controller…} pada SHA 29ec5f3.

## 10. Katalog command & skill — Putaran C (C1–C3, SHA 29ec5f3)

| command | ada di web (bukti) | sumber backend | dikirim lewat wire? | diterima model mobile? | tampil di mobile? | penyebak akar (file:baris) | klasifikasi |
|---|---|---|---|---|---|---|---|
| /goal | ya (builtin.ts:6) | harness builtin | ya — commands/list | ya | ya | — | COCOK |
| /plan | ya (builtin.ts:7) | harness builtin | ya | ya | ya | — | COCOK |
| /feedback | ya (builtin.ts:8) | harness builtin | ya | ya | ya | — | COCOK |
| /compact | ya (builtin.ts:9) | harness builtin | ya | ya | ya | — | COCOK |
| /permission | ya (builtin.ts:10) | harness builtin | ya | ya | ya | — | COCOK |
| /export | ya (builtin.ts:11) | harness builtin | ya | ya | ya | — | COCOK |
| /btw | ya (asides/index.ts:327) | kontribusi klien web via ctx.commandUi.register | TIDAK pernah | tidak | tidak | klien mobile tidak punya commandUi.register | BUTUI UI BARU (zona terlarang) |
| /side | ya (asides/index.ts:335) | kontribusi klien web | TIDAK pernah | tidak | tidak | sama | BUTUI UI BARU (zona terlarang) |
| /clear | ya (asides/index.ts:352) | kontribusi klien web (action, clear aside) | TIDAK pernah | tidak | tidak | sama | BUTUI UI BARU (zona terlarang) |
| /model | ya (ui-model-selection/src/client/index.ts:132) | kontribusi klien web (popupSelect) | TIDAK pernah | tidak | tidak | sama; butuh pemilih model | BUTUI UI BARU (zona terlarang) |
| /file | ya (ui-conversation/src/client/apply.ts:325) | kontribusi klien web (picker) | TIDAK pernah | tidak | tidak | sama; butuh file picker | BUTUI UI BARU (zona terlarang) |
| /permission (decoration) | ya (ui-permission-presets/src/client/index.ts:188) | kontribusi klien web (decoration → popupSelect) | TIDAK pernah | tidak | tidak | sama | BUTUI UI BARU (zona terlarang) |

Kesimpulan C3:
- Bukan bug filter/allowlist di klien mobile. Panel Perintah mobile merender persis apa yang datang dari `commands/list` (DshApiClient.kt:822 → CommandDtos.kt:33 → SessionStore.kt:680).
- `/btw`, `/side`, `/clear`, `/model`, `/file`, `/permission-decorate` adalah kontribusi sisi-klien WEB (`ctx.commandUi.register` di packages/client/ui-*), tidak pernah masuk wire. Muncul di mobile butuh implementasi klien (UI + register lokal), yaitu zona terlarang (app/ui, sharedUi) → catatan konflik di `/tmp/zone_conflict_note_3.md`, tidak diterapkan diam-diam.
- `/goal` dan `/plan` memang dari backend (builtin.ts:6-7), bukan dibuat klien.
- Skill 17 di mobile = `skills/list` per sesi (SessionSkillCatalog.list, skill-catalog.ts:35-91), sumber sama dengan web → COCOK di level data.
- Data path mobile (decode toleran, refresh per-sesi, capability gating) sudah benar di zona adaptasi → tidak ada patch C4 yang diperlukan untuk data path.

## 11. Audit integrasi 18 butir — Putaran H (SHA 29ec5f30, klien 617a85d9)

Metode: baca statis klien + kontrak backend read-only. Tanpa perubahan kode. Rincian per butir
ada di `STATE.md` baris H3.

| Butir | Status | Bukti |
|---|---|---|
| Preset selection | DIDUKUNG | `DshApiClient.kt:587-601`, `SessionStore.kt:3514-3542` |
| Reverse Engineering mode | TIDAK DIDUKUNG | `modeDossiers` 0 hit di `*.kt`; backend punya 14 `@Remote` (`api/mode-dossiers/src/index.ts:161-586`) |
| Security-entry acknowledgement | DIDUKUNG | `DshApiClient.kt:605-636` ↔ `agent-preset-registry/src/index.ts:306-350` + `security-entry/wait` |
| Session persistence | DIDUKUNG | `HostsStore.kt:212,228-253` |
| Session resume | DIDUKUNG | `SessionStore.kt:2098-2164` |
| Reconnect setelah network interruption | DIDUKUNG | `ConnectionLoop.kt:113-133,211` (backoff 500 ms→10 s + jitter) |
| Subagent lifecycle | DIDUKUNG | `DshApiClient.kt:487-514`, `SessionStore.kt:3088-3108` |
| Subagent status & progress | SEBAGIAN | kontrak hanya `activity ∈ {running,inactive}` (`control-types.ts:35`); tidak ada persentase |
| Parallel worker limit dari backend | DIDUKUNG (config) | `maxActiveSubagents` default **8** (`subagent/src/index.ts:201`), diubah lewat `settings/mutate` (`HarnessSettingsPages.kt:230-233`) |
| Cancellation & interruption | DIDUKUNG | `SessionStore.kt:2740-2759`, `DshApiClient.kt:575` |
| Token limit reached | SEBAGIAN | `maxTokens` hanya di-decode (`Events.kt:361`, `LlmDtos.kt:51`), tanpa field UI |
| Context exhaustion | DIDUKUNG | `ChatToolMapping.kt:868`, `Events.kt:1117-1155` |
| Timeout | DIDUKUNG | `HarnessSession.kt:57-65`, `KtorRpcTransport.kt:77-78` |
| Transport error | DIDUKUNG | `TransportFailure.kt:30-99` |
| Rate limit | DIDUKUNG | `CarrierRules.kt:45,74` |
| Backend unavailable | DIDUKUNG | `TransportFailure.kt:31,75,78` |
| Server resource restriction | SEBAGIAN | hanya 413 `TOO_LARGE` + `workspace/session-active` dipetakan (`ArchiveActivity.kt:83`) |
| Pergantian host | DIDUKUNG | `SessionStore.kt:1040-1051` (`activeHostKey` reset + prompt dibuang) |

**Limit 2 subagent tidak ada di runtime.** Sweep seluruh `*.kt`: angka 2 hanya muncul sebagai
fixture UI (`ChatTabsCollapseTest.kt:124`, `ChatTopBarTest.kt:110`) dan dokumentasi; tidak ada
batas runtime 2 yang perlu diubah. Batas sebenarnya milik backend dan bisa dikonfigurasi.

**RE mode** adalah fitur yang belum diimplementasi di klien, bukan cacat integrasi: jangan
diklaim tersedia sebelum ada pemanggilan `modeDossiers/*` dan permukaan UI-nya.

## 12. Putaran I — mode, subagent, updater, Guardian (SHA e61530d0, backend 29ec5f30)

Metode: kontrak backend read-only + conformance runtime terhadap harness nyata. Rincian per
dokumen ada di `MODE_INTEGRATION.md`, `SUBAGENT_MONITORING.md`, `GUARDIAN_COMPATIBILITY.md`,
`BACKEND_PATCH_REQUIREMENTS.md`.

### Yang berubah dari Putaran H

| Butir | Putaran H | Putaran I |
|---|---|---|
| Mode `reverse`/`security`/`writing` | tampil sebagai id mentah | bernama + deskripsi, ID/EN |
| Chip mode aktif | hanya saat sesi kosong | sepanjang sesi |
| Default sesi baru | tidak ada | `newConversationDefaultPolicy` + `setNewConversationDefault` |
| Subagent timing | tidak dimodelkan | `SubagentTiming` + 4 keadaan |
| Batas subagent | tidak dibaca | dibaca dari `settings/describe` |
| Subagent `createdAt` | di-decode, tidak ditampilkan | ditampilkan per baris |
| Updater 404 | semua jadi `Unreachable` | `NoRelease` terpisah |
| Updater draft/prerelease | tidak difilter | ditolak sebelum perbandingan versi |
| Updater URL halaman | menerima https apa pun | hanya repo ini, feed diputuskan dulu |

### Konformansi (dijalankan, bukan statis)

| Transport | Discovered | Executed | Passed | Failed | Skipped | Durasi | Exit |
|---|---|---|---|---|---|---|---|
| OkHttp | 24 | 24 | 24 | 0 | 0 | 5m41s | 0 |
| Ktor | 24 | 24 | 24 | 0 | 0 | 5m41s | 0 |

Backend `29ec5f30b18beb6350cc1fe69034ac6c53d91e8c` di `/tmp/dshu-conformance-test`, Node `v24.22.3`.
Kedua transport terbukti berbeda: `HandshakeConformanceTest.kt:70-77` meng-assert
`KtorRpcTransport`/`KtorMuxSocket` vs `OkHttpRpcTransport`/`WsChannel`.

### Unit test

CI run 50027091506: **4585 test, 0 FAIL, 0 ERROR, 11 SKIP** — core 1391, sharedUi 972,
mock-harness 46, app githubDebug 1237, app playDebug 939. Gate CI menolak modul yang tidak
menghasilkan hasil, tidak menemukan test, atau seluruhnya skip.

### Yang masih terbuka

- `modeDossiers/*` (16 RPC) tidak dipakai aplikasi — fitur UI baru, bukan cacat integrasi.
- Panel batas token tidak ada; `maxTokens` hanya di-decode.
- Admission resource selain 413 dan `workspace/session-active` tidak dipetakan.
- Kapasitas Guardian tidak terlihat oleh klien; `shu-build` tidak terpasang di host.
- Seluruh skenario perangkat (18 dari Putaran H + 11 dari Putaran I) **UNTESTED**.
