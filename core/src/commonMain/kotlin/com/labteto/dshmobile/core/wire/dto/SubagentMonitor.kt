package com.labteto.dshmobile.core.wire.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * What the harness actually reports about a child's turns.
 *
 * Ported from `packages/subagent/subagent/src/projection-types.ts:46-61`. Every field is measured by
 * the host; none of them is a percentage, and this client must not invent one. `settledMs` is the
 * time accumulated across turns that have already closed, `active` bounds the turn that is still
 * open, and `lastTurnCompleted` says whether the last closed turn finished normally.
 */
@Serializable
data class SubagentTiming(
    /** Milliseconds accumulated across turns that closed after the child's own descriptor. */
    @SerialName("settledMs") val settledMs: Long = 0,
    /** Bounds of the turn that is still open, when one has not reached `turn/end`. */
    @SerialName("active") val active: ActiveTurn? = null,
    /** Whether the latest closed turn completed normally; absent while a turn is open. */
    @SerialName("lastTurnCompleted") val lastTurnCompleted: Boolean? = null,
) {
    /** One open turn: when it started and the latest event time folded into this cut. */
    @Serializable
    data class ActiveTurn(
        @SerialName("since") val since: Long = 0,
        @SerialName("through") val through: Long = 0,
    )

    /** True while a turn is open, which is the only thing that means "working right now". */
    val working: Boolean get() = active != null

    /**
     * Elapsed work in milliseconds at [now]: the settled total plus the open turn so far.
     *
     * A clock that has gone backwards (a device time change) yields the settled total rather than a
     * negative number.
     */
    fun elapsedMs(now: Long): Long {
        val open = active ?: return settledMs
        return settledMs + (now - open.since).coerceAtLeast(0)
    }
}

/**
 * Read the `subagentTiming` projection off a session projection object.
 *
 * The projection is a plain JSON object on the wire, and a host that does not publish this key is
 * not an error: it simply has no timing to report, and the sheet shows the row without a duration
 * rather than a zero that would read as "finished instantly".
 */
fun subagentTimingFrom(projection: JsonElement?): SubagentTiming? {
    val root = projection as? JsonObject ?: return null
    val timing = root["subagentTiming"] as? JsonObject ?: return null
    val settled = timing["settledMs"]?.jsonPrimitive?.longOrNull ?: 0L
    val active = (timing["active"] as? JsonObject)?.let { open ->
        val since = open["since"]?.jsonPrimitive?.longOrNull ?: return@let null
        val through = open["through"]?.jsonPrimitive?.longOrNull ?: since
        SubagentTiming.ActiveTurn(since = since, through = through)
    }
    val completed = timing["lastTurnCompleted"]?.jsonPrimitive?.booleanOrNull
    return SubagentTiming(settledMs = settled, active = active, lastTurnCompleted = completed)
}

/**
 * How a child stands, from the two facts the host publishes: whether a turn is open, and whether the
 * last closed turn completed.
 *
 * Deliberately not a percentage and not a lifecycle enum: the harness does not report a child's
 * progress, so this type cannot express one. In particular [FINISHED] and [STOPPED] are different
 * answers and neither of them is implied by "inactive".
 */
enum class SubagentState {
    /** A turn is open right now. */
    WORKING,

    /** No turn is open and the last closed one completed normally. */
    FINISHED,

    /** No turn is open and the last closed one did not complete: it stopped, for a reason the host
     * does not name here. */
    STOPPED,

    /** No turn is open and the host said nothing about the last closed one. */
    IDLE,
}

/**
 * Resolve [SubagentState] from the entry's activity and its timing.
 *
 * `activity == "running"` is the host's own word for "a resident session exists", and it is the
 * strongest signal available; the timing refines what a non-running child means. A child the client
 * knows nothing about reads as [SubagentState.IDLE], never as finished.
 */
fun subagentState(activity: String?, timing: SubagentTiming?): SubagentState = when {
    activity == "running" || activity == "active" -> SubagentState.WORKING
    timing?.working == true -> SubagentState.WORKING
    timing?.lastTurnCompleted == true -> SubagentState.FINISHED
    timing?.lastTurnCompleted == false -> SubagentState.STOPPED
    else -> SubagentState.IDLE
}

/**
 * The header line's numbers: how many children are working, out of how many, against the host's cap.
 *
 * [limit] is the harness's `subagent.maxActiveSubagents`, which caps *concurrent* children. It is not
 * a target and not a count of anything the client starts: a session with one child and a cap of
 * eight is completely normal, so the sheet says "1 of 8" rather than drawing an eight-slot grid.
 */
data class SubagentSummary(
    val working: Int,
    val total: Int,
    /** The host's concurrent cap, or null when this client could not read it. */
    val limit: Int?,
) {
    /** Whether the cap is reached, which is the only thing the cap is good for saying. */
    val atLimit: Boolean get() = limit != null && working >= limit
}

/** Whether one catalog row is working right now, by the host's own activity word. */
fun subagentIsRunning(entry: SubagentListEntry): Boolean = when (entry) {
    is SubagentListEntry.ChildOneShot -> entry.activity == "running" || entry.activity == "active"
    is SubagentListEntry.ChildContinuable -> entry.activity == "running" || entry.activity == "active"
    is SubagentListEntry.ChildExternal -> entry.activity == "running" || entry.activity == "active"
    else -> false
}

/** Count the rows the sheet is about to draw. Diagnostics are not children and are not counted. */
fun subagentSummary(entries: List<SubagentListEntry>, limit: Int?): SubagentSummary {
    val children = entries.filter { it.kind == "child" }
    return SubagentSummary(
        working = children.count { subagentIsRunning(it) },
        total = children.size,
        limit = limit,
    )
}

/** The creation time of a catalog row, or null for a row that carries none. */
fun subagentCreatedAt(entry: SubagentListEntry): Long? = when (entry) {
    is SubagentListEntry.ChildOneShot -> entry.createdAt.takeIf { it > 0 }
    is SubagentListEntry.ChildContinuable -> entry.createdAt.takeIf { it > 0 }
    is SubagentListEntry.ChildExternal -> entry.createdAt.takeIf { it > 0 }
    else -> null
}

/** The unlocalized creation label of a catalog row, when the host recorded one. */
fun subagentLabelText(entry: SubagentListEntry): String? = when (entry) {
    is SubagentListEntry.ChildOneShot -> entry.label?.takeIf { it.isNotBlank() }
    is SubagentListEntry.ChildContinuable -> entry.label.takeIf { it.isNotBlank() }
    is SubagentListEntry.ChildExternal -> entry.label?.takeIf { it.isNotBlank() }
    is SubagentListEntry.Diagnostic -> entry.reason.takeIf { it.isNotBlank() }
    is UnknownSubagentListEntry -> null
}

/** A diagnostic row's reason, for the sheet's explanation line. */
fun subagentDiagnosticReason(entry: SubagentListEntry): String? =
    (entry as? SubagentListEntry.Diagnostic)?.reason?.takeIf { it.isNotBlank() }
