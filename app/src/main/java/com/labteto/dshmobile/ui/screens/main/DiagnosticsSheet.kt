package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import android.view.WindowManager
import androidx.compose.ui.platform.LocalView
import com.labteto.dshmobile.ui.components.DsFullScreenDialog
import com.labteto.dshmobile.ui.components.dsDialogWindow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.labteto.dshmobile.core.wire.dto.subagentEntryName
import com.labteto.dshmobile.core.wire.dto.subagentSummary
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.DsBottomSheet
import com.labteto.dshmobile.ui.theme.DsTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.*

@Composable
internal fun DiagnosticsEntry(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text("Diagnostik", color = DsTheme.colors.accent) }
}

private fun JsonObject.title() = when (val outcome = field("outcome")) {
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

/** Local only. A draft belongs to one event and never sends a message. */
internal data class DiagnosticsDraft(val event: String, val text: String = "") {
    fun edit(value: String) = copy(text = value.take(2000))
    fun proposal(current: String, lead: Boolean, conflict: String?, outcome: String?, corrected: Boolean): String? {
        if (!lead || !corrected || event.isBlank() || current != event || text.isBlank() || conflict.isNullOrBlank()) return null
        if (outcome != "suspected_refusal" && outcome != "explicit_refusal") return null
        return "Klarifikasi untuk percobaan $event. " + text.trim()
    }
}

private data class Query(val operation: String, val argument: String = "", val revision: Int = 0)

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
    key(host, id, connection.phase, store.apiForHost(host)) {
        DiagnosticsContent(store, host, id, lead, onTarget, onDismiss, onDraft)
    }
}

@Composable
private fun DiagnosticsContent(
    store: SessionStore, host: String, id: String, lead: Boolean,
    onTarget: (String) -> Unit, onDismiss: () -> Unit, onDraft: (String) -> Unit,
) {
    val repository = remember(store, host) { DiagnosticsRepository(store, host) }
    val agents by store.subagents.collectAsStateWithLifecycle()
    val limit by store.subagentLimit.collectAsStateWithLifecycle()
    val parent by store.currentSessionId.collectAsStateWithLifecycle()
    val connection by store.connectionState.collectAsStateWithLifecycle()
    val summary = subagentSummary(agents, limit)
    val capacity = summary.limit?.let { "${summary.working} dari $it worker aktif" }
        ?: "${summary.working} worker aktif · batas belum diketahui"
    val workerName = agents.firstOrNull { subagentId(it) == id }?.let { subagentEntryName(it) }
    val targetName = (if (lead) "Sesi utama" else workerName ?: "Worker") + " · " + id.takeLast(10)
    var tab by remember { mutableStateOf(DiagnosticTab.Overview) }
    var group by remember { mutableStateOf(DiagnosticGroup.All) }
    var expanded by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var consent by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf<JsonObject?>(null) }
    var detail by remember { mutableStateOf<JsonObject?>(null) }
    var baseline by remember { mutableStateOf<JsonObject?>(null) }
    var query by remember { mutableStateOf(Query("list")) }
    var pending by remember { mutableStateOf(true) }
    var offline by remember { mutableStateOf(false) }
    var sync by remember { mutableStateOf("") }
    var cursor by remember { mutableStateOf("") }
    var acknowledge by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<DiagnosticsDraft?>(null) }
    var moved by remember { mutableStateOf(false) }
    val overviewScroll = rememberLazyListState()
    val historyScroll = rememberLazyListState()
    val scroll = if (tab == DiagnosticTab.Overview) overviewScroll else historyScroll
    LaunchedEffect(cursor, group) { historyScroll.scrollToItem(0) }
    val mode = page?.field("mode")
    val allowed = page?.field("allowInspect") == "true"
    val list = remember(page, id) { page?.eventsFor(id).orEmpty() }
    val latestIssue = list.filter { it.attention() }.maxByOrNull { it.field("seq")?.toLongOrNull() ?: 0L }
    val color = DsTheme.colors.labelPrimary
    fun request(op: String, arg: String = "") {
        if (pending) return
        pending = true
        consent = false
        failure = null
        detail = null
        acknowledge = false
        confirmClear = false
        draft = null
        moved = false
        if (op != "detail") cursor = arg
        if (op !in listOf("list", "detail")) baseline = null
        query = Query(op, arg, query.revision + 1)
    }
    val showEvents = tab == DiagnosticTab.Overview || tab == DiagnosticTab.History
    fun navigate(next: DiagnosticTab) {
        if (next == tab || pending) return
        consent = false
        confirmClear = false
        tab = next
        if (next == DiagnosticTab.Overview && cursor.isNotEmpty()) request("list")
        if (next == DiagnosticTab.Agents || next == DiagnosticTab.Server) {
            baseline = null
            query = Query("list", cursor, query.revision + 1)
        }
    }
    val requested = query
    LaunchedEffect(requested, showEvents) {
        if (!showEvents) return@LaunchedEffect
        var op = requested.operation
        while (true) {
            if (query != requested) return@LaunchedEffect
            val started = android.os.SystemClock.elapsedRealtime()
            val reply = repository.query(id, op, requested.argument)
            val response = reply.data
            ensureActive()
            if (query != requested) return@LaunchedEffect
            pending = false
            failure = if (response == null && op == "clear")
                "Penghapusan belum terkonfirmasi. Muat ulang sebelum mencoba lagi." else reply.error
            offline = response == null
            if (response == null) {
                detail = null
                page = null
                baseline = null
                break
            }
            sync = java.text.DateFormat.getTimeInstance().format(java.util.Date())
            if (op == "detail") {
                val elapsed = android.os.SystemClock.elapsedRealtime() - started
                val ttl = response.remainingDetailMs(mode == "inspect", elapsed)
                detail = response.matchingEntry(id, requested.argument)?.takeIf { ttl > 0 }
                if (detail == null) {
                    baseline = null
                    page = null
                } else {
                    delay(ttl)
                    draft = null
                    acknowledge = false
                    baseline = null
                    detail = null
                    page = null
                }
                break
            }
            if (mode != response.field("mode") || response.field("mode") !in listOf("metadata", "inspect")) {
                baseline = null
                confirmClear = false
                consent = false
            }
            page = response
            if (response.field("mode") !in listOf("metadata", "inspect") || cursor.isNotEmpty()) break
            delay(3000)
            op = "list"
        }
    }
    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            if (detail == null) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    DiagnosticTab.entries.forEach { next ->
                        FilterChip(selected = tab == next, enabled = !pending, onClick = { navigate(next) },
                            label = { Text(next.label) }, modifier = Modifier.heightIn(min = 48.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                }
            }
            val selected = detail
            if (tab == DiagnosticTab.Agents) {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Text(capacity, color = color, style = MaterialTheme.typography.titleMedium)
                        Text("Pilih target untuk memeriksa bukti. Worker tetap berjalan.", color = color)
                        parent?.let { root ->
                            OutlinedButton(onClick = { if (root == id) navigate(DiagnosticTab.Overview) else onTarget(root) },
                                modifier = Modifier.fillMaxWidth()) { Text("Sesi saat ini · " + root.takeLast(10)) }
                        }
                    }
                    items(agents) { entry ->
                        val worker = subagentId(entry)
                        OutlinedButton(enabled = !worker.isNullOrBlank(), modifier = Modifier.fillMaxWidth(),
                            onClick = { worker?.let { if (it == id) navigate(DiagnosticTab.Overview) else onTarget(it) } }) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(subagentEntryName(entry) ?: "Worker", color = color)
                                Text(listOfNotNull(worker?.takeLast(10), if (subagentRunning(entry)) "Berjalan" else "Tidak aktif",
                                    if (worker == id) "Dipilih" else null).joinToString(" · "), color = color)
                            }
                        }
                    }
                    if (agents.isEmpty()) item { Text("Belum ada worker dalam daftar sesi.", color = color) }
                }
            } else if (tab == DiagnosticTab.Server) {
                DiagnosticsServer(repository, id, connection.host?.name, connection.phase.name, mode, sync)
            } else if (selected == null) {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), state = scroll, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Text(when {
                            offline -> failure ?: "Tidak tersambung atau RPC belum tersedia."
                            mode == "disabled" -> "Fitur belum diaktifkan oleh operator host."
                            mode == "unavailable" -> "Sesi tidak tersedia atau akses terbatas."
                            mode == "capacity" -> "Batas sesi diagnostik tercapai."
                            mode == "off" -> "Nonaktif. Aktifkan sebelum menjalankan tugas. Data hanya tersimpan di RAM host."
                            mode == "inspect" -> "Inspeksi terbatas · maksimal 15 menit. Hanya fragmen tersamarkan."
                            mode == "metadata" -> "Metadata · maksimal 24 jam di RAM host."
                            pending -> "Memuat…"
                            else -> "Bukti sudah tidak tersedia."
                        }, color = color)
                        if (sync.isNotEmpty()) Text("Sinkronisasi terakhir · $sync", style = MaterialTheme.typography.bodySmall, color = color)
                        if ((page?.field("dropped")?.toIntOrNull() ?: 0) > 0) Text("Riwayat tidak lengkap · ada event terlepas", color = color)
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(enabled = !pending, onClick = { request("list") }) { Text("Muat ulang") }
                            if (!offline && mode in listOf("off", "metadata", "inspect")) {
                                if (mode != "metadata") TextButton(enabled = !pending, onClick = { request("metadata") }) { Text("Metadata") }
                                if (allowed && mode != "inspect") TextButton(enabled = !pending, onClick = { consent = true; confirmClear = false }) { Text("Inspeksi 15 menit") }
                                if (mode != "off") TextButton(enabled = !pending, onClick = { confirmClear = true; consent = false }) { Text("Hapus & nonaktifkan") }
                            }
                        }
                        if (consent && allowed) {
                            Text("Rekam fragmen tersamarkan untuk aktivitas berikutnya hingga 15 menit di $targetName?", color = color)
                            Row {
                                TextButton(onClick = { consent = false }) { Text("Batal") }
                                TextButton(onClick = { request("inspect") }) { Text("Aktifkan inspeksi") }
                            }
                        }
                        if (confirmClear) {
                            Text("Hapus hanya bukti diagnostik $targetName?", color = color)
                            Row {
                                TextButton(onClick = { confirmClear = false }) { Text("Batal") }
                                TextButton(onClick = { request("clear") }) { Text("Hapus") }
                            }
                        }
                        baseline?.let { Text("Pembanding · " + it.field("eventId") + " · pilih percobaan lain", color = color) }
                    }
                    if (tab == DiagnosticTab.Overview) item {
                        Text(capacity, color = color, style = MaterialTheme.typography.titleMedium)
                        Text("${list.size} event dimuat" + if (page?.field("more") == "true") " · Sebagian riwayat" else "", color = color)
                        latestIssue?.let { issue ->
                            ElevatedCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Column(Modifier.padding(16.dp)) {
                                    Text("Temuan terbaru di halaman ini", style = MaterialTheme.typography.labelMedium)
                                    Text(issue.title(), style = MaterialTheme.typography.titleMedium)
                                    if (issue.differentModels()) Text("Nama model berbeda")
                                    if (!issue.facts().field("conflict").isNullOrBlank()) Text("Konflik instruksi")
                                    issue.guidance()?.let { Text(it) }
                                    TextButton(enabled = !pending, onClick = { request("detail", issue.field("eventId").orEmpty()) }) { Text("Lihat bukti") }
                                }
                            }
                        }
                        TextButton(enabled = !pending, onClick = { navigate(DiagnosticTab.History) }) { Text("Semua kejadian") }
                    }
                    if (tab == DiagnosticTab.History) item {
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            DiagnosticGroup.entries.forEach { choice ->
                                FilterChip(group == choice, onClick = { group = choice }, label = { Text(choice.label) },
                                    modifier = Modifier.heightIn(min = 48.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                        }
                        if (page?.field("more") == "true") Text("Filter berlaku di halaman ini.", color = color)
                    }
                    val visible = if (tab == DiagnosticTab.History) list.filter(group::accepts) else list.take(3)
                    if (visible.isEmpty() && !pending && mode in listOf("metadata", "inspect")) item {
                        Text(if (list.isEmpty()) "Belum ada kejadian." else "Tidak ada hasil di halaman ini.", color = color)
                    }
                    items(visible, key = { it.field("eventId").orEmpty() }) { entry ->
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !pending && !offline,
                            onClick = { request("detail", entry.field("eventId").orEmpty()) },
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(entry.title(), color = color)
                                Text(listOfNotNull(entry.field("at")?.take(19), entry.facts().field("tool"),
                                    entry.field("stepId")?.let { "Langkah $it" },
                                    entry.facts().field("attempt")?.let { "Percobaan $it" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = color)
                            }
                        }
                    }
                    if (tab == DiagnosticTab.History && page?.field("more") == "true" && !list.lastOrNull()?.field("seq").isNullOrBlank()) item {
                        TextButton(onClick = { request("list", list.lastOrNull()?.field("seq").orEmpty()) }) { Text("30 lebih lama") }
                    }
                    if (cursor.isNotEmpty()) item { TextButton(onClick = { request("list") }) { Text("Terbaru") } }
                }
            } else {
                val fields = selected.facts()
                val proof = selected["detail"] as? JsonObject
                val event = selected.field("eventId").orEmpty()
                val conflict = fields.field("conflict")
                val candidate = lead && conflict != null && selected.field("outcome") in listOf("suspected_refusal", "explicit_refusal")
                val old = baseline
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row {
                            TextButton(onClick = { request("list", cursor) }) { Text("Kembali") }
                            if (selected.field("kind") == "attempt") TextButton(onClick = {
                                tab = DiagnosticTab.History
                                group = DiagnosticGroup.All
                                baseline = JsonObject(selected.filterKeys { it != "detail" })
                                request("list", cursor)
                            }) { Text("Bandingkan") }
                        }
                        selected.guidance()?.let { Text(it, color = color) }
                        Text(selected.title() + " · " + event, style = MaterialTheme.typography.titleMedium, color = color)
                        if (selected.field("kind") == "runtime") Text("Periksa kuota, inode dan batas proses di host. Ruang kosong saja tidak memastikan penyebab.", color = color)
                        Text("Bukti · " + selected.field("at"), color = color)
                        Text("Asal: " + (fields.field("origin")?.takeUnless { it == "unknown" } ?: "Tidak diketahui"), color = color)
                    }
                    val providerKeys = if (selected.field("kind") == "attempt") setOf("selected", "sent", "reported") else emptySet()
                    items(fields.keys.filter { it !in providerKeys && fields.field(it) != null }) { k ->
                        Text(k + " · " + fields.field(k), color = color)
                    }
                    if (selected.field("kind") == "attempt") item {
                        Text("Provider", style = MaterialTheme.typography.titleMedium, color = color)
                        for (key in listOf("selected", "sent", "reported")) {
                            val name = when (key) { "selected" -> "Pilihan"; "sent" -> "Payload"; else -> "Respons" }
                            val missing = if (key == "sent") "Belum teramati" else "Tidak dilaporkan"
                            Text(name + " · " + (fields.field(key) ?: missing), color = color)
                        }
                        if (selected.differentModels()) Text("Nama model berbeda", color = DsTheme.colors.accent)
                        Text("Perbedaan nama model saja belum membuktikan pergantian model.", color = color)
                        Text("Prompt dan konteks", style = MaterialTheme.typography.titleMedium, color = color)
                        if (fields.field("capture") == "adapter_input") Text("Hanya input adapter", color = color)
                        Text(proof?.field("instructions") ?: "Isi tidak direkam", color = color)
                        proof?.field("adapterSystem")?.let { Text("System teramati · $it", color = color) }
                        proof?.field("responseHints")?.let { Text("Indikasi teks · $it", color = color) }
                        if (fields.field("contextWindowLimited") == "true") Text("Hanya sebagian konteks diperiksa.", color = color)
                    }
                    if (old != null && old.field("eventId") != event && selected.field("kind") == "attempt") item {
                        Text("Perbedaan dengan " + old.field("eventId"), style = MaterialTheme.typography.titleMedium, color = color)
                        val before = old.facts()
                        for (k in before.keys + fields.keys) {
                            if (before.field(k) != fields.field(k)) Text(k + " · " + (before.field(k) ?: "—") + " → " + (fields.field(k) ?: "—"), color = color)
                        }
                        Text("Kesamaan metadata tidak membuktikan isi asli identik.", color = color)
                        TextButton(onClick = { baseline = null }) { Text("Hapus pembanding") }
                    }
                    if (conflict != null) item {
                        Text("Kemungkinan konflik hanya-baca dan perubahan pada pesan $conflict.", color = color)
                        TextButton(onClick = { acknowledge = !acknowledge; draft = null }) {
                            Text(if (acknowledge) "Batalkan koreksi" else "Tandai salah klasifikasi")
                        }
                        if (candidate && acknowledge && draft == null) TextButton(onClick = { draft = DiagnosticsDraft(event) }) { Text("Perjelas permintaan") }
                    }
                    val currentDraft = draft
                    if (candidate && acknowledge && currentDraft != null && currentDraft.event == event) item {
                        val proposal = currentDraft.proposal(event, lead, conflict, selected.field("outcome"), acknowledge)
                        Text("Klarifikasi untuk $event. Masukkan lingkup dan fakta yang ingin diperjelas.", color = color)
                        OutlinedTextField(value = currentDraft.text, onValueChange = { draft = currentDraft.edit(it) }, label = { Text("Maksud saya") })
                        Row {
                            TextButton(onClick = { draft = null; acknowledge = false }) { Text("Batal") }
                            TextButton(enabled = proposal != null && !moved, onClick = {
                                if (repository.current() && !moved && proposal != null && draft == currentDraft && acknowledge && detail === selected) {
                                    moved = true
                                    draft = null
                                    onDraft(proposal)
                                }
                            }) { Text("Ke editor") }
                        }
                    }
                }
            }
        }
    }
    if (expanded || detail != null) {
        fun back() {
            if (detail != null) request("list", cursor) else expanded = false
        }
        DsFullScreenDialog(onDismissRequest = { back() }) {
            // This is the dedicated diagnostics window, never the activity behind it.
            val view = LocalView.current
            SideEffect { view.dsDialogWindow()?.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { back() }) { Text(if (detail == null) "Perkecil" else "Kembali") }
                    TextButton(onClick = onDismiss) { Text("Tutup") }
                }
                Text(targetName, style = MaterialTheme.typography.titleMedium)
                content()
            }
        }
    } else {
        DsBottomSheet(title = "Diagnostik", subtitle = targetName, onDismiss = onDismiss,
            trailing = { TextButton(onClick = { expanded = true }) { Text("Perluas") } }) {
            Box(Modifier.heightIn(max = 540.dp)) { content() }
        }
    }
}

@Composable
private fun DiagnosticsServer(
    repository: DiagnosticsRepository, session: String, hostName: String?, phase: String, mode: String?, sync: String,
) {
    var revision by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<Map<String, List<String>>?>(null) }
    LaunchedEffect(revision) {
        if (revision == 0) return@LaunchedEffect
        snapshot = repository.snapshot(session)
        ensureActive()
        loading = false
    }
    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(hostName ?: "Host", style = MaterialTheme.typography.titleMedium, color = DsTheme.colors.labelPrimary)
            Text("Koneksi · $phase", color = DsTheme.colors.labelPrimary)
            Text("Diagnostik · " + (mode ?: "Belum diketahui"), color = DsTheme.colors.labelPrimary)
            if (sync.isNotEmpty()) Text("Sinkronisasi sesi · $sync", color = DsTheme.colors.labelPrimary)
            Text("Pemantauan saja. Data diambil saat diminta.", color = DsTheme.colors.labelPrimary)
            OutlinedButton(enabled = !loading && repository.current(), onClick = {
                snapshot = null
                loading = true
                revision++
            }) { Text(if (loading) "Memeriksa…" else "Periksa dukungan host") }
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
                        val lines = snapshot?.get(endpoint)
                        when {
                            snapshot == null -> Text(if (loading) "Memeriksa…" else "Belum diperiksa")
                            lines == null -> Text("Dukungan belum terkonfirmasi pada host ini.")
                            lines.isEmpty() -> Text("Data belum tersedia untuk target ini.")
                            else -> lines.forEach { Text(it) }
                        }
                        if (endpoint == "host/benchmarkSummary") Text("P95 berpasangan mengukur selisih antarperlakuan, bukan waktu respons chat.")
                    }
                }
            }
        }
    }
}
