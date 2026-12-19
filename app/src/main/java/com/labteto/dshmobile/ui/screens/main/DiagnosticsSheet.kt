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
import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.DsBottomSheet
import com.labteto.dshmobile.ui.theme.DsTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.*

@Composable
internal fun DiagnosticsEntry(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text("Diagnostik", color = DsTheme.colors.accent) }
}

private fun JsonObject.field(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.facts() = this["fields"] as? JsonObject ?: JsonObject(emptyMap())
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

private suspend fun SessionStore.queryDiagnostics(host: String, id: String, op: String, arg: String): JsonObject? {
    val api = apiForHost(host) ?: return null
    val result = api.call("session/diagnostics", buildJsonObject {
        put("sessionId", id)
        put("operation", op)
        put("argument", arg)
    }, String.serializer())
    if (result !is RpcResult.Ok || apiForHost(host) !== api) return null
    return Json.parseToJsonElement(result.value).jsonObject
}

private data class Query(val operation: String, val argument: String = "", val revision: Int = 0)

@Composable
internal fun DiagnosticsSheet(
    store: SessionStore,
    host: String,
    id: String,
    lead: Boolean,
    onDismiss: () -> Unit,
    onDraft: (String) -> Unit,
) {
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
    var draft by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var moved by remember { mutableStateOf(false) }
    val scroll = rememberLazyListState()
    val mode = page?.field("mode")
    val allowed = page?.field("allowInspect") == "true"
    val rows = page?.get("rows") as? JsonArray
    val color = DsTheme.colors.labelPrimary
    fun request(op: String, arg: String = "") {
        if (pending) return
        pending = true
        detail = null
        acknowledge = false
        confirmClear = false
        editing = false
        draft = ""
        if (op != "detail") cursor = arg
        if (op == "clear" || op == "metadata") baseline = null
        query = Query(op, arg, query.revision + 1)
    }
    LaunchedEffect(query) {
        var op = query.operation
        while (true) {
            val response = try {
                store.queryDiagnostics(host, id, op, query.argument)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) { null }
            pending = false
            offline = response == null
            if (response == null) {
                detail = null
                page = null
                baseline = null
                break
            }
            sync = java.text.DateFormat.getTimeInstance().format(java.util.Date())
            if (op == "detail") {
                detail = response["entry"] as? JsonObject
                if (detail == null) page = null
                val ttl = response.field("remainingMs")?.toLongOrNull() ?: 0L
                if (ttl > 0) {
                    delay(ttl.coerceAtMost(900_000L))
                    detail = null
                    page = null
                }
                break
            }
            if (response.field("mode") !in listOf("metadata", "inspect")) baseline = null
            page = response
            if (response.field("mode") !in listOf("metadata", "inspect") || cursor.isNotEmpty()) break
            delay(3000)
            op = "list"
        }
    }
    DsBottomSheet(title = "Diagnostik", subtitle = (if (lead) "Sesi" else "Worker") + " · " + id.takeLast(10), onDismiss = onDismiss) {
        val selected = detail
        if (selected == null) {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 540.dp), state = scroll, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    Text(when {
                        offline -> "Tidak tersambung atau RPC belum tersedia. Sinkronisasi terakhir $sync"
                        mode == "disabled" -> "Fitur belum diaktifkan oleh operator host."
                        mode == "unavailable" -> "Sesi tidak tersedia atau akses terbatas."
                        mode == "capacity" -> "Batas sesi diagnostik tercapai."
                        mode == "off" -> "Nonaktif. Aktifkan sebelum menjalankan tugas. Data hanya tersimpan di RAM host."
                        mode == "inspect" -> "Inspeksi terbatas · maksimal 15 menit. Hanya fragmen tersamarkan."
                        mode == "metadata" -> "Metadata · maksimal 24 jam di RAM host."
                        pending -> "Memuat…"
                        else -> "Bukti sudah tidak tersedia."
                    }, color = color)
                    if ((page?.field("dropped")?.toIntOrNull() ?: 0) > 0) Text("Riwayat tidak lengkap · ada event terlepas", color = color)
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(enabled = !pending, onClick = { request("list") }) { Text("Muat ulang") }
                        if (!offline && mode in listOf("off", "metadata", "inspect")) {
                            if (mode != "metadata") TextButton(enabled = !pending, onClick = { request("metadata") }) { Text("Metadata") }
                            if (allowed && mode != "inspect") TextButton(enabled = !pending, onClick = { request("inspect") }) { Text("Inspeksi 15 menit") }
                            if (mode != "off") TextButton(enabled = !pending, onClick = { confirmClear = true }) { Text("Hapus & nonaktifkan") }
                        }
                    }
                    if (confirmClear) {
                        Text("Hapus hanya bukti diagnostik sesi ini?", color = color)
                        Row {
                            TextButton(onClick = { confirmClear = false }) { Text("Batal") }
                            TextButton(onClick = { request("clear") }) { Text("Hapus") }
                        }
                    }
                    baseline?.let { Text("Pembanding · " + it.field("eventId") + " · pilih percobaan lain", color = color) }
                }
                val list = rows.orEmpty().filterIsInstance<JsonObject>()
                items(list, key = { it.field("eventId").orEmpty() }) { entry ->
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
                if (page?.field("more") == "true") item {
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
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 540.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Row {
                        TextButton(onClick = { request("list", cursor) }) { Text("Kembali") }
                        if (selected.field("kind") == "attempt") TextButton(onClick = {
                            baseline = JsonObject(selected.filterKeys { it != "detail" })
                            request("list", cursor)
                        }) { Text("Bandingkan") }
                    }
                    Text(selected.title() + " · " + event, style = MaterialTheme.typography.titleMedium, color = color)
                    if (selected.field("kind") == "attempt") {
                        Text("Model pilihan · " + (fields.field("selected") ?: "Tidak tersedia"), color = color)
                        Text("Model terkirim · " + (fields.field("sent") ?: "Belum teramati"), color = color)
                        Text("Model respons · " + (fields.field("reported") ?: "Tidak dilaporkan"), color = color)
                        if (fields.field("capture") == "adapter_input") Text("Hanya input adapter", color = color)
                        Text("Perbedaan alias tidak membuktikan pergantian model.", color = color)
                    }
                    if (selected.field("kind") == "runtime") Text("Periksa kuota, inode dan batas proses di host. Ruang kosong saja tidak memastikan penyebab.", color = color)
                    Text("Bukti · " + selected.field("at"), color = color)
                    Text("Asal: " + (fields.field("origin")?.takeUnless { it == "unknown" } ?: "Tidak diketahui"), color = color)
                }
                items(fields.keys.filter { fields.field(it) != null && it !in listOf("selected", "sent", "reported") || it == "sent" && selected.field("kind") == "dispatch" && fields.field(it) != null }) { k ->
                    Text(k + " · " + fields.field(k), color = color)
                }
                if (selected.field("kind") == "attempt") item {
                    Text("Provider", style = MaterialTheme.typography.titleMedium, color = color)
                    for (key in listOf("selected", "sent", "reported")) {
                        val name = when (key) { "selected" -> "Pilihan"; "sent" -> "Payload"; else -> "Respons" }
                        Text(name + " · " + (fields.field(key) ?: "Tidak dilaporkan"), color = color)
                    }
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
                    TextButton(onClick = { acknowledge = !acknowledge; editing = false }) {
                        Text(if (acknowledge) "Batalkan koreksi" else "Tandai salah klasifikasi")
                    }
                    if (candidate && acknowledge && !editing) TextButton(onClick = { editing = true }) { Text("Perjelas permintaan") }
                }
                if (candidate && editing) item {
                    Text("Klarifikasi untuk $event. Masukkan lingkup dan fakta yang ingin diperjelas.", color = color)
                    OutlinedTextField(value = draft, onValueChange = { draft = it.take(2000) }, label = { Text("Maksud saya") })
                    Row {
                        TextButton(onClick = { editing = false }) { Text("Batal") }
                        TextButton(enabled = draft.isNotBlank() && !moved, onClick = {
                            if (!moved) { moved = true; onDraft("Klarifikasi untuk percobaan $event. " + draft.trim()) }
                        }) { Text("Ke editor") }
                    }
                }
            }
        }
    }
}
