# PREFLIGHT I18N — Preflight Fase 10b (Worker B, read-only)

Tanggal: 2026-12-15 · Branch: fork/dev · Metode: grep/read statis (bash diblokir untuk worker; hitungan >24-char memakai regex `name="[^"]+">[^<]{25,}</string>` dan heuristic kata-EN; diff persis menunggu run scripted oleh thread utama).

## 1. Kandidat untranslated (nilai identik EN, panjang > 24 char)

Test yang menegakkan: `AccountStringsTest.the other languages are not the English text left in place` (satu2nya test "untranslated"; value EN > 24 char yang sama persis = gagal). Locale non-Latin (ar, bn, hi, ru, th, ur, zh-rCN): **0 nilai ASCII > 24 char** (grep 0 match) → bersih. es/pt/fr: nilai ASCII tapi terjemahan asli (spot-check banyak file: es/pt/fr ≠ EN) → bersih. Seluruh kandidat ada di **values-in** (locale ke-12, file hasil salin EN):

| File values-in | Nilai EN identik >24 char (perkiraan grep) | Dampak test |
|---|---|---|
| strings_account.xml | **21 (persis, diverifikasi vs baseline)** | GAGAL — lihat di bawah |
| strings_runtime.xml | ~54 | tidak ada test untranslated |
| strings_harness_settings.xml | 47 | tidak ada |
| strings_models.xml | 33 | tidak ada |
| strings_projects.xml | ~30 | tidak ada |
| strings_updater.xml | ~30 | tidak ada |
| strings_ux_a.xml | 30 | tidak ada |
| strings_plugin_market.xml | 25 | tidak ada |
| strings_ui_addons.xml | 24 | tidak ada |
| strings_browser_tab.xml | 21 | tidak ada |
| strings_voice_input.xml | 15 | tidak ada |
| strings_ux_r2.xml | 13 | tidak ada |
| strings_ink_preview.xml | 12 | tidak ada |
| strings_ink_theme.xml | 8 | tidak ada |
| strings_balance_currency.xml | 6 | **3 key kena test lain** — di bawah |
| strings_preset_editor.xml | 6 | tidak ada |
| strings_haptics.xml | 6 | tidak ada |
| strings_agent_teams.xml | 6 | tidak ada |
| strings_ink_panels.xml | 5 | tidak ada |
| strings_trajectory_inspector.xml | 7 | tidak ada |
| strings_ux_b.xml / r3 / alpha2 / preview_md / ink_files | 2–3 each | tidak ada |
| strings_chat_tools, chat_output, ink_chat, ink_connect, compact_sessions, redesign | 0 marker EN | tidak ada |
| strings.xml | terjemah ID penuh | bersih |

## 2. Risiko GAGAL pada re-run (setelah fix Worker A 11→12)

Simulasi statis per test (locale dihitung dinamis dari `res.listFiles()` = kini 12):

1. **AccountStringsTest — MASIH GAGAL.** Worker A hanya menerjemahkan `acct_summary`. Sisa 21 key EN identik >24 char di values-in/strings_account.xml: acct_unavailable, acct_signed_out_body, acct_session_ended, acct_outcome_failed, acct_outcome_expired, acct_outcome_cancelled, acct_reason_platform, acct_reason_storage, acct_reason_generic, acct_remote_title, acct_remote_body, acct_progress_browser, acct_progress_remote, acct_browser_missing, acct_link_refused, acct_profile_unavailable, acct_sign_out_idle, acct_sign_out_running, acct_sign_out_unknown, acct_fail_rejected, acct_fail_unreachable. Perlu terjemahan ID untuk 21 key ini (tanpa em dash, tanpa `%s`, tanpa http/token — test lain di file itu menegakkan).
2. **UsageLocaleParityTest — MASIH GAGAL.** Baseline quota = 31 key (26 app + 5 sharedUi `quota_compact_*`). values-in/strings.xml punya 26 quota_ key ID tapi **0 key quota_compact_***, dan sharedUi tidak punya folder values-in → `assertEquals(baseline.keys, translated.keys)` gagal untuk values-in (kurang 5: quota_compact_day/hour/minute/session/week). Fix: tambah 5 key itu ke values-in/strings.xml (ID: h/j/m/5 jam/minggu — ikuti pola sharedUi).
3. **BalanceCurrencyLocaleParityTest — MASIH GAGAL.** Check "is still English" (tanpa syarat panjang) untuk balance_currency_title / _hint / _region: ketiganya di values-in masih identik EN ("Also show balance in", "Adds an estimate…", "Match my region") → 3 assertion gagal. Fix: terjemahkan 3 key itu (sekaligus 6 key EN lain di file itu untuk kualitas).

HarnessSettingsStringsTest, UiAddonsStringsTest: lolos untuk values-in (salinan EN konsisten: key/arg/NBSP sama). PluginPresentationTest:445 (file lead): values-in/strings_ux_a.xml punya plugins_count_on dengan `&#160;` dan %1$d/%2$d → lolos begitu count 11→12.

## 3. Sisa hardcode 11 (test yang menghitung locale/res)

Diverifikasi: 6 test parity KINI SUDAH `assertEquals(12, …)` di disk (AccountStringsTest:29, HarnessSettingsStringsTest:31, UiAddonsStringsTest:31, UsageLocaleParityTest:26, BalanceCurrencyLocaleParityTest:31 — fix Worker A sudah landing; PluginPresentationTest:445 masih 11, file lead).

Sisa `assertEquals(11` yang BUKAN hitungan locale (tidak di daftar Worker A, tidak perlu diubah):
- DictationLanguageTest.kt:47 — menghitung tag LanguageOptions = 11 (en,zh,hi,es,fr,ar,bn,pt,ru,ur,th). Bukan gagal test, tapi **gap**: `in` (Indonesia) belum ada di LanguageOptions (SettingsViewModel.kt:38-51), DictationLanguage.kt, dan locales_config.xml — user tidak bisa memilih bahasa Indonesia in-app. Ikuti-up fase berikutnya.
- DictationTextTest.kt:16,28; PendingDictationTransformationTest.kt:47,49 (cursor/offset), DumpsTest.kt:69 (byte), JsonDocsTest.kt:130 (baris), ProjectTransferTest.kt:157 (byte) — bukan locale.

Test locale hardcoded 11 (SharedResourcesTest.kt:26, PermissionPresetLabelResourcesTest.kt:17-20, AgentPresetLabelResourcesTest.kt:17-20): lolos apa adanya (tidak scan values-in), tapi jadi utang konsistensi saat values-in mau diikutkan.

## 4. Sisa "sorsama"

- app/src: **0 match** ✓ (manifest testGithub kini menunjuk github.com/tmttimo5ratag, sesuai brief Worker A; grep diverifikasi).
- Di luar app/src (informasi, bukan scope brief): docs/SECURITY.md:63,245; docs/COMPATIBILITY.md:71,85,95; docs/ARCHITECTURE.md:152; docs/dshu/COMPATIBILITY.md:72; catatan historis docs/dshu/AUDIT_RUNTIME.md:3,13,20 dan docs/dshu/STATE.md:20,25,30.

## Kesimpulan risiko re-run

Fix Worker A (count 11→12 + acct_summary + manifest) TIDAK membuat :app:testGithubDebugUnitTest hijau. Tiga test masih akan gagal karena values-in: AccountStringsTest (21 key), UsageLocaleParityTest (5 key quota_compact), BalanceCurrencyLocaleParityTest (3 key "still English"). Perlu satu batch terjemahan values-in (29 key penghalang + utang kualitas ~350 key EN lain) sebelum re-run diharapkan hijau.
