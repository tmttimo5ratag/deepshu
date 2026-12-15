# AUDIT CONNECTION — Fase 7

Repo: fork/dev @ mobile. Audit koneksi DeepSHU Mobile → DSHU backend (0.2.3-alpha.4).

## Temuan

| Area | Bukti | Status |
|---|---|---|
| Token→cookie exchange | `HarnessSession.exchange` (HarnessSession.kt:46-67) — GET `/?token=`, tangkap `Set-Cookie dsh-auth-<43 b64url>` dari 303; salah token → 401 | PASS |
| Mux WebSocket | `KtorMuxSocket.kt` — `/api/remote.mux`, header Cookie manual, 401 vs 403 dibedakan | PASS |
| Handshake /connect | relay path `RelayPairing.kt`; server 302 → `./api/remote.mux` + cookie v2 | PASS |
| Trust fence | `isTrustedApiRequest` — Host loopback/bind-literal/trustedHosts; cross-site & Origin null ditolak (403) | PASS |
| Heartbeat | server ping 2000 ms; klien Ktor default menjawab | PASS |
| Envelope RPC | POST `/api/<ns>/<m>`, `client-request{rpcId,method,payload}` → `server-response` | PASS |

## Risiko sesi

| Risiko | Bukti | Mitigasi | Status |
|---|---|---|---|
| Token dicetak plain di log | grep `token` di file koneksi/log | `TokenRedactor` sudah dipakai di HarnessSupervisor tail; cek path log lain | PASS (sudah direduksi di runtime log) |
| Cookie tersimpan plaintext | penyimpanan sesi | di luar batas fase ini; catat sebagai TODO kecil | TODO |
| Token di crash report / analytics | tidak ada analytics upstream | tidak berlaku untuk fork | PASS |

## Rekomendasi

1. TokenRedactor hanya menutup tail runtime. Kalau menambah file log baru (misal debug file), pakai redactor yang sama.
2. Penyimpanan cookie: pertimbangkan EncryptedSharedPreferences (androidx.security) sebagai tindak lanjut — tidak blokir rilis.
3. Semua jalur inti cocok statis dengan backend 0.2.3-alpha.4 (detail: COMPATIBILITY.md §2–7). Uji live tetap diperlukan sebelum klaim 100%.
