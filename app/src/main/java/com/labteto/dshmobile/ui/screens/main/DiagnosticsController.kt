package com.labteto.dshmobile.ui.screens.main

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import java.text.DateFormat
import java.util.Date

internal const val DEFAULT_DIAGNOSTICS_POLL_INTERVAL_MS = 3_000L

internal data class DiagnosticsUiState(
    val tab: DiagnosticTab = DiagnosticTab.Overview,
    val group: DiagnosticGroup = DiagnosticGroup.All,
    val expanded: Boolean = false,
    val pending: Boolean = true,
    val offline: Boolean = false,
    val failure: DiagnosticError? = null,
    val syncLabel: String = "",
    val cursor: String = "",
    val mode: String? = null,
    val allowInspect: Boolean = false,
    val hasMore: Boolean = false,
    val droppedCount: Int = 0,
    val rows: List<JsonObject> = emptyList(),
    val detail: DiagnosticDetailMetadata? = null,
    val inspectFragments: InspectFragments? = null,
    val baseline: DiagnosticDetailMetadata? = null,
    val consent: Boolean = false,
    val confirmClear: Boolean = false,
    val acknowledge: Boolean = false,
    val draft: DiagnosticsDraft? = null,
    val draftMoved: Boolean = false,
    val unconfirmedClear: Boolean = false,
)

/**
 * Deterministic state and polling controller for one diagnostics target (host + session).
 * Uses monotonic clock injection and request generation tokens so late responses, duplicate
 * polling, stale closures, and expired inspect fragments cannot corrupt UI state.
 */
internal class DiagnosticsController(
    private val repository: DiagnosticsRepository,
    val sessionId: String,
    val lead: Boolean,
    private val clockMs: () -> Long,
    private val formatSyncTime: () -> String = { DateFormat.getTimeInstance().format(Date()) },
    private val pollIntervalMs: Long = DEFAULT_DIAGNOSTICS_POLL_INTERVAL_MS,
) {
    private val _state = MutableStateFlow(DiagnosticsUiState())
    val state: StateFlow<DiagnosticsUiState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var fragmentExpiryJob: Job? = null
    private var activeRequestToken: Long = 0L
    private var started: Boolean = false

    fun start(scope: CoroutineScope) {
        if (started) return
        started = true
        launchQuery(scope, "list", "", resetBaseline = false)
    }

    fun stop() {
        started = false
        activeRequestToken++
        activeJob?.cancel()
        activeJob = null
        fragmentExpiryJob?.cancel()
        fragmentExpiryJob = null
        _state.update {
            it.copy(
                pending = false,
                detail = null,
                inspectFragments = null,
                draft = null,
                acknowledge = false,
                consent = false,
                confirmClear = false,
            )
        }
    }

    fun request(scope: CoroutineScope, op: String, arg: String = "") {
        val current = _state.value
        if (!started || current.pending || !repository.current()) return
        when (op) {
            "clear" -> if (!current.confirmClear || current.mode !in ACTIVE_DIAGNOSTIC_MODES) return
            "inspect" -> if (!current.consent || !current.allowInspect || current.mode !in setOf("off", "metadata")) return
            "metadata" -> if (current.mode !in setOf("off", "inspect")) return
            "detail" -> if (current.mode !in ACTIVE_DIAGNOSTIC_MODES || arg.isBlank()) return
            "list" -> Unit
            else -> return
        }
        if (op != "list" && op != "detail" && arg.isNotEmpty()) return
        launchQuery(scope, op, arg, resetBaseline = op !in setOf("list", "detail"))
    }

    private fun launchQuery(scope: CoroutineScope, op: String, arg: String, resetBaseline: Boolean) {
        activeRequestToken++
        val token = activeRequestToken
        activeJob?.cancel()
        fragmentExpiryJob?.cancel()
        fragmentExpiryJob = null

        _state.update { current ->
            current.copy(
                pending = true,
                consent = op == "list" && current.consent,
                confirmClear = op == "list" && current.confirmClear,
                failure = null,
                detail = null,
                inspectFragments = null,
                acknowledge = false,
                draft = null,
                draftMoved = false,
                unconfirmedClear = if (op == "clear") current.unconfirmedClear else false,
                cursor = if (op != "detail") arg else current.cursor,
                baseline = if (resetBaseline) null else current.baseline,
            )
        }

        activeJob = scope.launch {
            runQueryLoop(scope, token, op, arg)
        }
    }

    private suspend fun runQueryLoop(
        scope: CoroutineScope,
        token: Long,
        initialOp: String,
        argument: String,
    ) {
        var op = initialOp
        while (true) {
            if (token != activeRequestToken) return
            val startedMs = clockMs()
            val reply = try {
                repository.query(sessionId, op, argument)
            } catch (cancel: CancellationException) {
                throw cancel
            }
            currentCoroutineContext().ensureActive()
            if (token != activeRequestToken || !repository.current()) {
                if (token == activeRequestToken && !repository.current()) {
                    _state.update {
                        it.copy(
                            pending = false,
                            offline = true,
                            failure = DiagnosticError(
                                DiagnosticErrorKind.HOST_CHANGED,
                                "Host tidak tersambung atau koneksi berubah.",
                            ),
                            detail = null,
                            inspectFragments = null,
                            rows = emptyList(),
                            mode = null,
                            allowInspect = false,
                            baseline = null,
                            consent = false,
                            confirmClear = false,
                            draft = null,
                            acknowledge = false,
                        )
                    }
                }
                return
            }

            val response = reply.data
            if (response == null) {
                val baseError = reply.errorDetail ?: DiagnosticError(
                    DiagnosticErrorKind.UNKNOWN,
                    reply.error ?: "Sinkronisasi gagal. Periksa koneksi host.",
                )
                val uiError = when {
                    op == "clear" -> DiagnosticError(
                        baseError.kind,
                        "Penghapusan belum terkonfirmasi. Muat ulang sebelum mencoba lagi.",
                    )
                    op == "inspect" && baseError.kind == DiagnosticErrorKind.LOCAL_TIMEOUT -> DiagnosticError(
                        DiagnosticErrorKind.LOCAL_TIMEOUT,
                        "Aktivasi inspeksi belum terkonfirmasi. Muat ulang sebelum mencoba lagi.",
                    )
                    else -> baseError
                }
                _state.update {
                    it.copy(
                        pending = false,
                        offline = true,
                        failure = uiError,
                        unconfirmedClear = op == "clear",
                        detail = null,
                        inspectFragments = null,
                        rows = emptyList(),
                        mode = null,
                        allowInspect = false,
                        hasMore = false,
                        droppedCount = 0,
                        baseline = null,
                        consent = false,
                        confirmClear = false,
                        draft = null,
                        acknowledge = false,
                    )
                }
                break
            }

            val syncedAt = formatSyncTime()
            if (op == "detail") {
                val elapsedMs = (clockMs() - startedMs).coerceAtLeast(0L)
                val currentMode = _state.value.mode
                val resolved = response.resolveDetail(sessionId, argument, currentMode, elapsedMs)
                if (resolved == null) {
                    _state.update {
                        it.copy(
                            pending = false,
                            offline = false,
                            syncLabel = syncedAt,
                            failure = DiagnosticError(
                                DiagnosticErrorKind.MALFORMED_RESPONSE,
                                "Bukti tidak cocok dengan target atau mode aktif.",
                            ),
                            detail = null,
                            inspectFragments = null,
                            draft = null,
                            acknowledge = false,
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            pending = false,
                            offline = false,
                            failure = null,
                            syncLabel = syncedAt,
                            detail = resolved.metadata,
                            inspectFragments = resolved.fragments,
                        )
                    }
                    if (resolved.fragments != null && resolved.fragmentTtlMs > 0L) {
                        val ttlMs = resolved.fragmentTtlMs
                        fragmentExpiryJob?.cancel()
                        fragmentExpiryJob = scope.launch {
                            delay(ttlMs)
                            if (token == activeRequestToken) {
                                _state.update { it.copy(inspectFragments = null) }
                            }
                        }
                    }
                }
                break
            }

            val nextMode = response.field("mode")
            val nextAllowed = response["allowInspect"] == kotlinx.serialization.json.JsonPrimitive(true)
            val activeMode = nextMode in ACTIVE_DIAGNOSTIC_MODES
            val nextRows = if (activeMode) response.eventsFor(sessionId) else emptyList()

            _state.update { current ->
                val modeChanged = current.mode != null && current.mode != nextMode
                val preserveContext = activeMode && !modeChanged
                current.copy(
                    pending = false,
                    offline = false,
                    failure = null,
                    unconfirmedClear = false,
                    syncLabel = syncedAt,
                    mode = nextMode,
                    allowInspect = nextAllowed,
                    hasMore = activeMode && response.field("more") == "true",
                    droppedCount = if (activeMode) (response.field("dropped")?.toIntOrNull() ?: 0).coerceAtLeast(0) else 0,
                    rows = nextRows,
                    baseline = if (preserveContext) current.baseline else null,
                    confirmClear = preserveContext && current.confirmClear && nextMode != "off",
                    consent = current.mode == nextMode && current.consent && nextAllowed && nextMode in setOf("off", "metadata"),
                    detail = if (preserveContext) current.detail else null,
                    inspectFragments = if (preserveContext) current.inspectFragments else null,
                    draft = if (preserveContext) current.draft else null,
                    acknowledge = if (preserveContext) current.acknowledge else false,
                )
            }

            val latest = _state.value
            val showEvents = latest.tab == DiagnosticTab.Overview || latest.tab == DiagnosticTab.History
            if (!activeMode || latest.cursor.isNotEmpty() || !showEvents) break
            delay(pollIntervalMs)
            op = "list"
        }
    }

    fun navigate(scope: CoroutineScope, next: DiagnosticTab) {
        val current = _state.value
        if (next == current.tab || current.pending) return
        fragmentExpiryJob?.cancel()
        fragmentExpiryJob = null

        val leavingEvents = next == DiagnosticTab.Agents || next == DiagnosticTab.Server
        val returningToEvents = (current.tab == DiagnosticTab.Agents || current.tab == DiagnosticTab.Server) && !leavingEvents
        val nextCursor = if (next == DiagnosticTab.Overview) "" else current.cursor

        if (leavingEvents) {
            activeRequestToken++
            activeJob?.cancel()
            activeJob = null
            _state.update {
                it.copy(
                    tab = next,
                    consent = false,
                    confirmClear = false,
                    baseline = null,
                    detail = null,
                    inspectFragments = null,
                    draft = null,
                    acknowledge = false,
                )
            }
            return
        }

        _state.update {
            it.copy(
                tab = next,
                consent = false,
                confirmClear = false,
                detail = null,
                inspectFragments = null,
                draft = null,
                acknowledge = false,
            )
        }

        if (returningToEvents || (next == DiagnosticTab.Overview && current.cursor.isNotEmpty())) {
            launchQuery(scope, "list", nextCursor, resetBaseline = false)
        }
    }

    fun setGroup(group: DiagnosticGroup) {
        _state.update { it.copy(group = group) }
    }

    fun setExpanded(expanded: Boolean) {
        _state.update { it.copy(expanded = expanded) }
    }

    fun openConsent() {
        _state.update { current ->
            if (current.pending || current.offline || !current.allowInspect || current.mode == "inspect") current
            else current.copy(consent = true, confirmClear = false)
        }
    }

    fun dismissConsent() {
        _state.update { it.copy(consent = false) }
    }

    fun openConfirmClear() {
        _state.update { current ->
            if (current.pending || current.offline || current.mode !in ACTIVE_DIAGNOSTIC_MODES) current
            else current.copy(confirmClear = true, consent = false)
        }
    }

    fun dismissConfirmClear() {
        _state.update { it.copy(confirmClear = false) }
    }

    fun startCompare(scope: CoroutineScope) {
        val current = _state.value
        val selected = current.detail ?: return
        if (current.pending || selected.kind != "attempt" || selected.sessionId != sessionId) return
        fragmentExpiryJob?.cancel()
        fragmentExpiryJob = null
        _state.update {
            it.copy(
                tab = DiagnosticTab.History,
                group = DiagnosticGroup.All,
                baseline = selected,
                inspectFragments = null,
            )
        }
        launchQuery(scope, "list", current.cursor, resetBaseline = false)
    }

    fun clearBaseline() {
        _state.update { it.copy(baseline = null) }
    }

    fun toggleAcknowledge() {
        _state.update { it.copy(acknowledge = !it.acknowledge, draft = null) }
    }

    fun startDraft() {
        _state.update { current ->
            val selected = current.detail ?: return@update current
            if (!canClarify(selected) || !current.acknowledge || current.draft != null) current
            else current.copy(draft = DiagnosticsDraft(selected.eventId))
        }
    }

    fun editDraft(value: String) {
        _state.update { current ->
            val active = current.draft ?: return@update current
            current.copy(draft = active.edit(value))
        }
    }

    fun cancelDraft() {
        _state.update { it.copy(draft = null, acknowledge = false) }
    }

    fun canClarify(detail: DiagnosticDetailMetadata): Boolean =
        lead &&
            detail.sessionId == sessionId &&
            !detail.field("conflict").isNullOrBlank() &&
            detail.outcome in setOf("suspected_refusal", "explicit_refusal")

    fun submitDraft(onDraft: (String) -> Unit): Boolean {
        val current = _state.value
        val selected = current.detail ?: return false
        val currentDraft = current.draft ?: return false
        if (!repository.current() || !lead || current.draftMoved || !current.acknowledge) return false
        val proposal = currentDraft.proposal(
            current = selected.eventId,
            lead = lead,
            conflict = selected.field("conflict"),
            outcome = selected.outcome,
            corrected = current.acknowledge,
        ) ?: return false
        _state.update { it.copy(draftMoved = true, draft = null) }
        onDraft(proposal)
        return true
    }
}
