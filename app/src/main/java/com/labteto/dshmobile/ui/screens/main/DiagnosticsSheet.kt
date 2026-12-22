package com.labteto.dshmobile.ui.screens.main

import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.labteto.dshmobile.core.wire.dto.SubagentListEntry
import com.labteto.dshmobile.core.wire.dto.subagentEntryName
import com.labteto.dshmobile.core.wire.dto.subagentSummary
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.DsBottomSheet
import com.labteto.dshmobile.ui.components.DsFullScreenDialog
import com.labteto.dshmobile.ui.components.dsDialogWindow
import com.labteto.dshmobile.ui.theme.DsTheme
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonObject

@Composable
internal fun DiagnosticsEntry(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text("Diagnostik", color = DsTheme.colors.accent) }
}

private fun outcomeTitle(outcome: String?) = when (outcome) {
    "attempted" -> "Pengiriman dicoba"
    "http_response" -> "Respons HTTP diterima"
    "unassessed" -> "Belum dapat dinilai"
    "running" -> "Menunggu hasil akhir"
    "suspected_refusal" -> "Dugaan penolakan dari teks"
    "explicit_refusal" -> "Sinyal penolakan eksplisit"
    "operational_error" -> "Gangguan operasional"
    "local_denial" -> "Keputusan lokal"
    "incomplete" -> "Respons belum lengkap"
    "access_error" -> "Masalah akses"
    "clarification" -> "Meminta informasi"
    "partial" -> "Jawaban sebagian"
    "completed" -> "Selesai"
    "tool_calls" -> "Panggilan alat"
    else -> outcome ?: "Belum dapat dinilai"
}

private fun JsonObject.title() = outcomeTitle(field("outcome"))
private fun DiagnosticDetailMetadata.title() = outcomeTitle(outcome)

/** Local only. A draft belongs to one event and never sends a message. */
internal data class DiagnosticsDraft(val event: String, val text: String = "") {
    fun edit(value: String) = copy(text = value.take(2000))
    fun proposal(current: String, lead: Boolean, conflict: String?, outcome: String?, corrected: Boolean): String? {
        if (!lead || !corrected || event.isBlank() || current != event || text.isBlank() || conflict.isNullOrBlank()) return null
        if (outcome != "suspected_refusal" && outcome != "explicit_refusal") return null
        return "Klarifikasi untuk percobaan $event. " + text.trim()
    }
}

@Composable
internal fun DiagnosticsSheet(
    store: SessionStore,
    host: String,
    id: String,
    lead: Boolean,
    onTarget: (String) -> Unit,
    onDismiss: () -> Unit,
    onDraft: (String) -> Unit,
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (!lifecycleState.isAtLeast(Lifecycle.State.STARTED)) return
    val connection by store.connectionState.collectAsStateWithLifecycle()
    val apiInstance = store.apiForHost(host)
    key(host, id, connection.phase, apiInstance) {
        val repository = remember(store, host, apiInstance) { DiagnosticsRepository(store, host) }
        val controller = remember(repository, id, lead) {
            DiagnosticsController(
                repository = repository,
                sessionId = id,
                lead = lead,
                clockMs = SystemClock::elapsedRealtime,
            )
        }
        val agents by store.subagents.collectAsStateWithLifecycle()
        val limit by store.subagentLimit.collectAsStateWithLifecycle()
        val parent by store.currentSessionId.collectAsStateWithLifecycle()
        val summary = subagentSummary(agents, limit)
        val capacity = summary.limit?.let { "${summary.working} dari $it worker aktif" }
            ?: "${summary.working} worker aktif · batas belum diketahui"
        val workerName = agents.firstOrNull { subagentId(it) == id }?.let { subagentEntryName(it) }
        val targetName = (if (lead) "Sesi utama" else workerName ?: "Worker") + " · " + id.takeLast(10)
        DiagnosticsSheetBody(
            controller = controller,
            repository = repository,
            id = id,
            targetName = targetName,
            capacity = capacity,
            agents = agents,
            parentSessionId = parent,
            hostName = connection.host?.name,
            connectionPhase = connection.phase.name,
            onTarget = onTarget,
            onDismiss = onDismiss,
            onDraft = onDraft,
        )
    }
}

@Composable
internal fun DiagnosticsSheetBody(
    controller: DiagnosticsController,
    repository: DiagnosticsRepository,
    id: String,
    targetName: String,
    capacity: String,
    agents: List<SubagentListEntry>,
    parentSessionId: String?,
    hostName: String?,
    connectionPhase: String,
    onTarget: (String) -> Unit,
    onDismiss: () -> Unit,
    onDraft: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state by controller.state.collectAsState()
    DisposableEffect(controller) {
        controller.start(scope)
        onDispose { controller.stop() }
    }

    val overviewScroll = rememberLazyListState()
    val historyScroll = rememberLazyListState()
    val scroll = if (state.tab == DiagnosticTab.Overview) overviewScroll else historyScroll
    LaunchedEffect(state.cursor, state.group) { historyScroll.scrollToItem(0) }

    val mode = state.mode
    val allowed = state.allowInspect
    val list = state.rows
    val latestIssue = remember(list) {
        list.filter { it.attention() }.maxByOrNull { it.field("seq")?.toLongOrNull() ?: 0L }
    }
    val color = DsTheme.colors.labelPrimary

    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            if (state.detail == null) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    DiagnosticTab.entries.forEach { next ->
                        FilterChip(
                            selected = state.tab == next,
                            enabled = !state.pending,
                            onClick = { controller.navigate(scope, next) },
                            label = { Text(next.label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                }
            }
            val selected = state.detail
            if (state.tab == DiagnosticTab.Agents) {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Text(capacity, color = color, style = MaterialTheme.typography.titleMedium)
                        Text("Pilih target untuk memeriksa bukti. Worker tetap berjalan.", color = color)
                        parentSessionId?.let { root ->
                            OutlinedButton(
                                onClick = { if (root == id) controller.navigate(scope, DiagnosticTab.Overview) else onTarget(root) },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Sesi saat ini · " + root.takeLast(10)) }
                        }
                    }
                    items(agents) { entry ->
                        val worker = subagentId(entry)
                        OutlinedButton(
                            enabled = !worker.isNullOrBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                worker?.let {
                                    if (it == id) controller.navigate(scope, DiagnosticTab.Overview) else onTarget(it)
                                }
                            },
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(subagentEntryName(entry) ?: "Worker", color = color)
                                Text(
                                    listOfNotNull(
                                        worker?.takeLast(10),
                                        if (subagentRunning(entry)) "Berjalan" else "Tidak aktif",
                                        if (worker == id) "Dipilih" else null,
                                    ).joinToString(" · "),
                                    color = color,
                                )
                            }
                        }
                    }
                    if (agents.isEmpty()) item { Text("Belum ada worker dalam daftar sesi.", color = color) }
                }
            } else if (state.tab == DiagnosticTab.Server) {
                DiagnosticsServer(repository, id, hostName, connectionPhase, mode, state.syncLabel)
            } else if (selected == null) {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), state = scroll, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        val failure = state.failure
                        Text(
                            when {
                                state.offline -> failure?.message ?: "Tidak tersambung atau RPC belum tersedia."
                                failure != null -> failure.message
                                mode == "disabled" -> "Fitur belum diaktifkan oleh operator host."
                                mode == "unavailable" -> "Sesi tidak tersedia atau akses terbatas."
                                mode == "capacity" -> "Batas sesi diagnostik tercapai."
                                mode == "off" -> "Nonaktif. Aktifkan sebelum menjalankan tugas. Data hanya tersimpan di RAM host."
                                mode == "inspect" -> "Inspeksi terbatas · maksimal 15 menit. Hanya fragmen tersamarkan."
                                mode == "metadata" -> "Metadata · maksimal 24 jam di RAM host."
                                state.pending -> "Memuat…"
                                else -> "Bukti sudah tidak tersedia."
                            },
                            color = color,
                        )
                        if (state.syncLabel.isNotEmpty()) {
                            Text("Sinkronisasi terakhir · ${state.syncLabel}", style = MaterialTheme.typography.bodySmall, color = color)
                        }
                        if (state.droppedCount > 0) {
                            Text("Riwayat tidak lengkap · ada event terlepas", color = color)
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(enabled = !state.pending, onClick = { controller.request(scope, "list", state.cursor) }) {
                                Text("Muat ulang")
                            }
                            if (!state.offline && mode in listOf("off", "metadata", "inspect")) {
                                if (mode != "metadata") {
                                    TextButton(enabled = !state.pending, onClick = { controller.request(scope, "metadata") }) {
                                        Text("Metadata")
                                    }
                                }
                                if (allowed && mode != "inspect") {
                                    TextButton(enabled = !state.pending, onClick = { controller.openConsent() }) {
                                        Text("Inspeksi 15 menit")
                                    }
                                }
                                if (mode != "off") {
                                    TextButton(enabled = !state.pending, onClick = { controller.openConfirmClear() }) {
                                        Text("Hapus & nonaktifkan")
                                    }
                                }
                            }
                        }
                        if (state.consent && allowed && mode != "inspect") {
                            Text("Rekam fragmen tersamarkan untuk aktivitas berikutnya hingga 15 menit di $targetName?", color = color)
                            Row {
                                TextButton(enabled = !state.pending, onClick = { controller.dismissConsent() }) { Text("Batal") }
                                TextButton(enabled = !state.pending, onClick = { controller.request(scope, "inspect") }) {
                                    Text("Aktifkan inspeksi")
                                }
                            }
                        }
                        if (state.confirmClear && mode in ACTIVE_DIAGNOSTIC_MODES) {
                            Text("Hapus hanya bukti diagnostik $targetName?", color = color)
                            Row {
                                TextButton(enabled = !state.pending, onClick = { controller.dismissConfirmClear() }) { Text("Batal") }
                                TextButton(enabled = !state.pending, onClick = { controller.request(scope, "clear") }) { Text("Hapus") }
                            }
                        }
                        state.baseline?.let {
                            Text("Pembanding · ${it.eventId} · pilih percobaan lain", color = color)
                        }
                    }
                    if (state.tab == DiagnosticTab.Overview) item {
                        Text(capacity, color = color, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${list.size} event dimuat" + if (state.hasMore) " · Sebagian riwayat" else "",
                            color = color,
                        )
                        latestIssue?.let { issue ->
                            ElevatedCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Column(Modifier.padding(16.dp)) {
                                    Text("Temuan terbaru di halaman ini", style = MaterialTheme.typography.labelMedium)
                                    Text(issue.title(), style = MaterialTheme.typography.titleMedium)
                                    if (issue.differentModels()) Text("Nama model berbeda")
                                    if (!issue.facts().field("conflict").isNullOrBlank()) Text("Konflik instruksi")
                                    issue.guidance()?.let { Text(it) }
                                    TextButton(
                                        enabled = !state.pending,
                                        onClick = { controller.request(scope, "detail", issue.field("eventId").orEmpty()) },
                                    ) { Text("Lihat bukti") }
                                }
                            }
                        }
                        TextButton(enabled = !state.pending, onClick = { controller.navigate(scope, DiagnosticTab.History) }) {
                            Text("Semua kejadian")
                        }
                    }
                    if (state.tab == DiagnosticTab.History) item {
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            DiagnosticGroup.entries.forEach { choice ->
                                FilterChip(
                                    selected = state.group == choice,
                                    onClick = { controller.setGroup(choice) },
                                    label = { Text(choice.label) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                        }
                        if (state.hasMore) Text("Filter berlaku di halaman ini.", color = color)
                    }
                    val visible = if (state.tab == DiagnosticTab.History) list.filter(state.group::accepts) else list.take(3)
                    if (visible.isEmpty() && !state.pending && mode in ACTIVE_DIAGNOSTIC_MODES) item {
                        Text(if (list.isEmpty()) "Belum ada kejadian." else "Tidak ada hasil di halaman ini.", color = color)
                    }
                    items(visible, key = { it.field("eventId").orEmpty() }) { entry ->
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !state.pending && !state.offline,
                            onClick = { controller.request(scope, "detail", entry.field("eventId").orEmpty()) },
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(entry.title(), color = color)
                                Text(
                                    listOfNotNull(
                                        entry.field("at")?.take(19),
                                        entry.facts().field("tool")?.let { sanitizeSingleLine(it, 40) },
                                        entry.field("stepId")?.let { "Langkah ${it.take(32)}" },
                                        entry.facts().field("attempt")?.let { "Percobaan ${it.take(16)}" },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = color,
                                )
                            }
                        }
                    }
                    if (state.tab == DiagnosticTab.History && state.hasMore && !list.lastOrNull()?.field("seq").isNullOrBlank()) item {
                        TextButton(
                            enabled = !state.pending,
                            onClick = { controller.request(scope, "list", list.lastOrNull()?.field("seq").orEmpty()) },
                        ) { Text("30 lebih lama") }
                    }
                    if (state.cursor.isNotEmpty()) item {
                        TextButton(enabled = !state.pending, onClick = { controller.request(scope, "list") }) {
                            Text("Terbaru")
                        }
                    }
                }
            } else {
                val fields = selected.fields
                val proof = state.inspectFragments
                val event = selected.eventId
                val conflict = selected.field("conflict")
                val candidate = controller.canClarify(selected)
                val old = state.baseline
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row {
                            TextButton(enabled = !state.pending, onClick = { controller.request(scope, "list", state.cursor) }) {
                                Text("Kembali")
                            }
                            if (selected.kind == "attempt") {
                                TextButton(enabled = !state.pending, onClick = { controller.startCompare(scope) }) {
                                    Text("Bandingkan")
                                }
                            }
                        }
                        selected.guidance()?.let { Text(it, color = color) }
                        Text(selected.title() + " · " + event, style = MaterialTheme.typography.titleMedium, color = color)
                        if (selected.kind == "runtime") {
                            Text("Periksa kuota, inode dan batas proses di host. Ruang kosong saja tidak memastikan penyebab.", color = color)
                        }
                        Text("Bukti · " + (selected.at ?: "—"), color = color)
                        Text("Asal: " + (fields["origin"]?.takeUnless { it == "unknown" } ?: "Tidak diketahui"), color = color)
                    }
                    val providerKeys = if (selected.kind == "attempt") setOf("selected", "sent", "reported") else emptySet()
                    val displayKeys = fields.keys.filter { it !in providerKeys }
                    items(displayKeys) { k ->
                        Text("$k · ${fields[k]}", color = color)
                    }
                    if (selected.kind == "attempt") item {
                        Text("Provider", style = MaterialTheme.typography.titleMedium, color = color)
                        for (key in listOf("selected", "sent", "reported")) {
                            val name = when (key) { "selected" -> "Pilihan"; "sent" -> "Payload"; else -> "Respons" }
                            val missing = if (key == "sent") "Belum teramati" else "Tidak dilaporkan"
                            Text(name + " · " + (fields[key] ?: missing), color = color)
                        }
                        if (selected.differentModels()) Text("Nama model berbeda", color = DsTheme.colors.accent)
                        Text("Perbedaan nama model saja belum membuktikan pergantian model.", color = color)
                        Text("Prompt dan konteks", style = MaterialTheme.typography.titleMedium, color = color)
                        if (fields["capture"] == "adapter_input") Text("Hanya input adapter", color = color)
                        Text(proof?.instructions ?: "Isi tidak direkam", color = color)
                        proof?.adapterSystem?.let { Text("System teramati · $it", color = color) }
                        proof?.responseHints?.let { Text("Indikasi teks · $it", color = color) }
                        if (fields["contextWindowLimited"] == "true") Text("Hanya sebagian konteks diperiksa.", color = color)
                    }
                    if (old != null && old.sessionId == id && old.eventId != event && selected.kind == "attempt") item {
                        Text("Perbedaan dengan " + old.eventId, style = MaterialTheme.typography.titleMedium, color = color)
                        val before = old.fields
                        for (k in ALLOWED_METADATA_FIELDS.keys) {
                            if (before[k] != fields[k]) {
                                Text("$k · ${before[k] ?: "—"} → ${fields[k] ?: "—"}", color = color)
                            }
                        }
                        Text("Kesamaan metadata tidak membuktikan isi asli identik.", color = color)
                        TextButton(onClick = { controller.clearBaseline() }) { Text("Hapus pembanding") }
                    }
                    if (conflict != null) item {
                        Text("Kemungkinan konflik hanya-baca dan perubahan pada pesan $conflict.", color = color)
                        TextButton(onClick = { controller.toggleAcknowledge() }) {
                            Text(if (state.acknowledge) "Batalkan koreksi" else "Tandai salah klasifikasi")
                        }
                        if (candidate && state.acknowledge && state.draft == null) {
                            TextButton(onClick = { controller.startDraft() }) { Text("Perjelas permintaan") }
                        }
                    }
                    val currentDraft = state.draft
                    if (candidate && state.acknowledge && currentDraft != null && currentDraft.event == event) item {
                        val proposal = currentDraft.proposal(event, controller.lead, conflict, selected.outcome, state.acknowledge)
                        Text("Klarifikasi untuk $event. Masukkan lingkup dan fakta yang ingin diperjelas.", color = color)
                        OutlinedTextField(
                            value = currentDraft.text,
                            onValueChange = { controller.editDraft(it) },
                            label = { Text("Maksud saya") },
                        )
                        Row {
                            TextButton(onClick = { controller.cancelDraft() }) { Text("Batal") }
                            TextButton(
                                enabled = proposal != null && !state.draftMoved,
                                onClick = { controller.submitDraft(onDraft) },
                            ) { Text("Ke editor") }
                        }
                    }
                }
            }
        }
    }

    var preview by remember(controller, state.detail, state.expanded) {
        mutableStateOf<CaptureSummary?>(null)
    }
    val snapshot = preview
    if (snapshot != null) {
        CapturePreview(snapshot) { preview = null }
    } else if (state.expanded || state.detail != null) {
        fun back() {
            if (state.detail != null) controller.request(scope, "list", state.cursor)
            else controller.setExpanded(false)
        }
        DsFullScreenDialog(onDismissRequest = { back() }) {
            // This is the dedicated diagnostics window, never the activity behind it.
            val view = LocalView.current
            SideEffect { view.dsDialogWindow()?.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(enabled = !state.pending, onClick = { back() }) {
                        Text(if (state.detail == null) "Perkecil" else "Kembali")
                    }
                    if (state.detail == null) {
                        TextButton(onClick = { preview = captureSummary(list) }) { Text("Tangkapan") }
                    }
                    TextButton(onClick = onDismiss) { Text("Tutup") }
                }
                Text(targetName, style = MaterialTheme.typography.titleMedium)
                content()
            }
        }
    } else {
        DsBottomSheet(
            title = "Diagnostik",
            subtitle = targetName,
            onDismiss = onDismiss,
            trailing = { TextButton(onClick = { controller.setExpanded(true) }) { Text("Perluas") } },
        ) {
            val sheetView = LocalView.current
            SideEffect { sheetView.dsDialogWindow()?.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            Box(Modifier.heightIn(max = 540.dp)) { content() }
        }
    }
}

@Composable
internal fun DiagnosticsServer(
    repository: DiagnosticsRepository,
    session: String,
    hostName: String?,
    phase: String,
    mode: String?,
    sync: String,
) {
    var revision by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<TelemetrySnapshotResult?>(null) }
    LaunchedEffect(revision, repository, session) {
        if (revision == 0) return@LaunchedEffect
        val result = repository.snapshot(session)
        ensureActive()
        snapshot = result
        loading = false
    }
    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(hostName ?: "Host", style = MaterialTheme.typography.titleMedium, color = DsTheme.colors.labelPrimary)
            Text("Koneksi · $phase", color = DsTheme.colors.labelPrimary)
            Text("Diagnostik · " + (mode ?: "Belum diketahui"), color = DsTheme.colors.labelPrimary)
            if (sync.isNotEmpty()) Text("Sinkronisasi sesi · $sync", color = DsTheme.colors.labelPrimary)
            Text("Pemantauan saja. Data diambil saat diminta.", color = DsTheme.colors.labelPrimary)
            OutlinedButton(
                enabled = !loading && repository.current(),
                onClick = {
                    snapshot = null
                    loading = true
                    revision++
                },
            ) { Text(if (loading) "Memeriksa…" else "Periksa dukungan host") }
            snapshot?.capabilitiesError?.let { err ->
                Text(err.message, color = DsTheme.colors.accent)
            }
            if (snapshot?.capabilitiesConfirmedEmpty == true) {
                Text("Host mengonfirmasi belum ada endpoint telemetri opsional yang aktif.", color = DsTheme.colors.labelPrimary)
            }
        }
        for ((endpoint, name) in listOf(
            "host/healthSnapshot" to "SHU Guardian",
            "session/orchestrationStatus" to "Orkestrasi",
            "session/traceSummary" to "SHU Trace",
            "host/benchmarkSummary" to "Laporan performa",
        )) {
            item(key = endpoint) {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(name, style = MaterialTheme.typography.titleMedium)
                        val currentSnapshot = snapshot
                        when {
                            currentSnapshot == null -> Text(if (loading) "Memeriksa…" else "Belum diperiksa")
                            currentSnapshot.capabilitiesError != null -> Text(currentSnapshot.capabilitiesError.message)
                            else -> when (val status = currentSnapshot.endpoints[endpoint]) {
                                is TelemetryEndpointResult.Loaded -> status.rows.forEach { Text(it) }
                                is TelemetryEndpointResult.Empty -> Text("Data belum tersedia untuk target ini.")
                                is TelemetryEndpointResult.Failed -> Text(status.error.message)
                                is TelemetryEndpointResult.Unsupported, null -> Text("Dukungan belum terkonfirmasi pada host ini.")
                            }
                        }
                        if (endpoint == "host/benchmarkSummary") {
                            Text("P95 berpasangan mengukur selisih antarperlakuan, bukan waktu respons chat.")
                        }
                    }
                }
            }
        }
    }
}

// The capture window receives only counts. Never pass through labels or wire fields.
internal data class CaptureSummary(val total: Int, val completed: Int, val attention: Int)

internal fun captureSummary(rows: List<JsonObject>) = CaptureSummary(
    total = rows.size,
    completed = rows.count { it.field("outcome") == "completed" },
    attention = rows.count { it.attention() },
)

private val syntheticSummary = CaptureSummary(24, 18, 4)

@Composable
private fun CapturePreview(snapshot: CaptureSummary, close: () -> Unit) {
    var enabled by remember { mutableStateOf(false) }
    var simulation by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) enabled = false
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val counts = if (simulation) syntheticSummary else snapshot
    // Replace the window when changing policy. Never clear a flag on an existing window.
    key(enabled) {
        DsFullScreenDialog(onDismissRequest = close) {
            val view = LocalView.current
            SideEffect {
                if (!enabled) view.dsDialogWindow()?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = close) { Text("Kembali ke diagnostik") }
                Text(
                    if (simulation) "SIMULASI · DATA SINTETIS" else "Ringkasan halaman saat dibuka",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text("Total peristiwa · ${counts.total}")
                Text("Selesai · ${counts.completed}")
                Text("Perlu perhatian · ${counts.attention}")
                HorizontalDivider()
                Text("Hanya jumlah peristiwa. Identitas, pesan dan detail disembunyikan.")
                Button(onClick = { enabled = !enabled }) {
                    Text(if (enabled) "Screenshot ON" else "Screenshot OFF")
                }
                Text("Izin hanya untuk pratinjau ini. Proteksi perangkat tetap berlaku.")
                OutlinedButton(onClick = {
                    enabled = false
                    simulation = !simulation
                }) {
                    Text(if (simulation) "Kembali ke ringkasan" else "Coba simulasi")
                }
            }
        }
    }
}
