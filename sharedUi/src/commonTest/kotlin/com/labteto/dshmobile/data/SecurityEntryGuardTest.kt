package com.labteto.dshmobile.data

import com.labteto.dshmobile.connection.ConnectionPhase
import com.labteto.dshmobile.connection.ConnectionUiState
import com.labteto.dshmobile.connection.HarnessConnection
import com.labteto.dshmobile.connection.HostConfig
import com.labteto.dshmobile.core.wire.DshApiClient
import com.labteto.dshmobile.core.wire.HostGeneration
import com.labteto.dshmobile.core.wire.MuxSocket
import com.labteto.dshmobile.core.wire.RemoteStreamMux
import com.labteto.dshmobile.core.wire.RpcHttpResponse
import com.labteto.dshmobile.core.wire.RpcTransport
import com.labteto.dshmobile.core.wire.WireJson
import com.labteto.dshmobile.core.wire.dto.HostDescription
import com.labteto.dshmobile.core.wire.dto.RemoteEventFrame
import com.labteto.dshmobile.core.wire.dto.SessionListValue
import com.labteto.dshmobile.core.wire.dto.SessionSummary
import com.labteto.dshmobile.testing.assertEquals
import com.labteto.dshmobile.testing.assertNull
import com.labteto.dshmobile.testing.assertTrue
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.Source
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * The first-entry notice as the store drives it, against a scripted Host.
 *
 * A web-profile deployment refuses to pin its security preset until the person has read the notice
 * and echoed its declaration back, so the store owns that handshake. These tests pin the rules a
 * screen cannot make on its own: a plain preset is not gated, a gated one opens a notice instead of
 * failing, a confirmation is single-use and single-flight, a challenge is bound to the session and
 * Host lifetime it was issued under, and the reading interval is the server's clock rather than a
 * guessed delay.
 *
 * Every test runs against the real [SessionStore] over fake ports; nothing here opens a socket.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SecurityEntryGuardTest {
    private val stores = mutableListOf<SessionStore>()

    @BeforeTest
    fun mainDispatcher() {
        // The store binds work to the main dispatcher, which a unit test does not have.
        Dispatchers.setMain(Dispatchers.Default)
    }

    @AfterTest
    fun resetMainDispatcher() {
        // The quota collector runs on Main. Wait for it even if an assertion failed.
        try {
            runBlocking {
                withTimeout(WAIT_MS) {
                    for (store in stores) store.closeAndJoin()
                }
            }
        } finally {
            stores.clear()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `a plain preset is pinned without a notice`() = runBlocking {
        val host = ScriptedHost(required = false)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)

        assertEquals(PresetSelectionOutcome.APPLIED, rig.store.selectAgentPreset("standard"))
        assertNull("no notice is opened for a preset the Host does not gate", rig.store.securityEntryPrompt.value)
        assertEquals("the preset is pinned once", listOf("standard"), host.presetCalls())
        assertEquals("no challenge is begun", 0, host.beginCount())
    }

    @Test
    fun `a gated preset opens the notice instead of failing`() = runBlocking {
        val host = ScriptedHost(required = true)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)

        assertEquals(PresetSelectionOutcome.NEEDS_CONFIRMATION, rig.store.selectAgentPreset(SECURITY_PRESET))
        val prompt = rig.store.securityEntryPrompt.value
        assertEquals("the notice names the preset it protects", SECURITY_PRESET, prompt?.preset)
        assertEquals("the notice belongs to the open session", SESSION_A, prompt?.sessionId)
        assertEquals("the Host's own declaration is carried, not invented", DECLARATION, prompt?.challenge?.declaration)
        assertEquals("the preset is NOT pinned yet", 0, host.presetCalls().size)
    }

    @Test
    fun `an acknowledged Host pins the preset without a notice`() = runBlocking {
        val host = ScriptedHost(required = true, acknowledged = true)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)

        assertEquals(PresetSelectionOutcome.APPLIED, rig.store.selectAgentPreset(SECURITY_PRESET))
        assertNull(rig.store.securityEntryPrompt.value)
        assertEquals(listOf(SECURITY_PRESET), host.presetCalls())
        assertEquals("no challenge is begun once the Host has recorded it", 0, host.beginCount())
    }

    @Test
    fun `cancelling drops the challenge and leaves the preset alone`() = runBlocking {
        val host = ScriptedHost(required = true)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)
        rig.store.selectAgentPreset(SECURITY_PRESET)
        val challenge = rig.store.securityEntryPrompt.value?.challenge?.id

        rig.store.cancelPendingSecurityEntry()

        assertNull("the notice is gone", rig.store.securityEntryPrompt.value)
        assertEquals("the Host is told to discard it", listOf(challenge), host.cancelled())
        assertEquals("no preset was pinned", 0, host.presetCalls().size)
    }

    @Test
    fun `a second confirm does not spend the challenge again`() = runBlocking {
        val host = ScriptedHost(required = true)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)
        rig.store.selectAgentPreset(SECURITY_PRESET)

        assertEquals(true, rig.store.confirmPendingSecurityEntry())
        val afterFirst = host.confirmCount()
        assertEquals("the preset is pinned after the confirmation", listOf(SECURITY_PRESET), host.presetCalls())

        assertEquals("a second tap reports no success", false, rig.store.confirmPendingSecurityEntry())
        assertEquals("and sends no second confirmation", afterFirst, host.confirmCount())
    }

    @Test
    fun `the reading interval is honoured before the confirmation is accepted`() = runBlocking {
        val host = ScriptedHost(required = true, waitRounds = 2)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)
        rig.store.selectAgentPreset(SECURITY_PRESET)

        assertEquals("the confirmation succeeds only after the Host's interval", true, rig.store.confirmPendingSecurityEntry())
        assertEquals("two waits and one accepted confirm", 3, host.confirmCount())
    }

    @Test
    fun `a Host that never settles fails within the poll bound`() = runBlocking {
        val host = ScriptedHost(required = true, waitRounds = -1)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)
        rig.store.selectAgentPreset(SECURITY_PRESET)

        assertEquals("an unsettled confirmation is not a success", false, rig.store.confirmPendingSecurityEntry())
        assertNull("the notice is cleared so the person can start again", rig.store.securityEntryPrompt.value)
        assertEquals("no preset was pinned", 0, host.presetCalls().size)
    }

    @Test
    fun `an expired challenge clears the notice instead of looping`() = runBlocking {
        val host = ScriptedHost(required = true, expireOnConfirm = true)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)
        rig.store.selectAgentPreset(SECURITY_PRESET)

        assertEquals(false, rig.store.confirmPendingSecurityEntry())
        assertNull(rig.store.securityEntryPrompt.value)
        assertEquals("the refusal is not retried", 1, host.confirmCount())
        assertEquals("nothing was pinned", 0, host.presetCalls().size)
    }

    @Test
    fun `opening another session drops the pending notice`() = runBlocking {
        val host = ScriptedHost(required = true)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)
        rig.store.selectAgentPreset(SECURITY_PRESET)
        assertTrue("a notice is pending", rig.store.securityEntryPrompt.value != null)

        rig.open(SESSION_B)

        assertNull("the notice for the old session is gone", rig.store.securityEntryPrompt.value)
        assertEquals("confirming has nothing left to pin", false, rig.store.confirmPendingSecurityEntry())
        assertEquals("no preset was pinned on the new session", 0, host.presetCalls().size)
    }

    @Test
    fun `a disconnect drops the challenge and the reconnect cannot replay it`() = runBlocking {
        val host = ScriptedHost(required = true)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)
        rig.store.selectAgentPreset(SECURITY_PRESET)
        assertTrue(rig.store.securityEntryPrompt.value != null)

        host.down()
        withTimeout(WAIT_MS) { while (rig.store.securityEntryPrompt.value != null) delay(POLL_MS) }

        host.up()
        assertNull("the notice does not survive the reconnect", rig.store.securityEntryPrompt.value)
        assertEquals(false, rig.store.confirmPendingSecurityEntry())
        assertEquals("the old challenge is never applied", 0, host.presetCalls().size)
    }

    @Test
    fun `a refused preset selection is not reported as applied`() = runBlocking {
        val host = ScriptedHost(required = false, refuseSelect = true)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)

        assertEquals(PresetSelectionOutcome.REJECTED, rig.store.selectAgentPreset("standard"))
    }

    @Test
    fun `a refused challenge is not reported as a pending notice`() = runBlocking {
        val host = ScriptedHost(required = true, refuseBegin = true)
        val rig = host.rig()
        host.up()
        rig.open(SESSION_A)

        assertEquals(PresetSelectionOutcome.REJECTED, rig.store.selectAgentPreset(SECURITY_PRESET))
        assertNull(rig.store.securityEntryPrompt.value)
    }

    @Test
    fun `the pre-check is true only for the guarded preset`() = runBlocking {
        val host = ScriptedHost(required = true)
        val rig = host.rig()
        host.up()

        // apiForHost compares the caller's key with activeHostKey, which is "<baseUrl>|<id>".
        val key = requireNotNull(rig.store.activeHostKey) { "the connected host is the key apiForHost compares" }
        assertEquals(true, rig.store.securityEntryRequiresAcknowledgement(key, SECURITY_PRESET))
        assertEquals(false, rig.store.securityEntryRequiresAcknowledgement(key, "standard"))
        assertEquals(
            "a host that is not the connected one answers false rather than claiming a gate",
            false,
            rig.store.securityEntryRequiresAcknowledgement("other-host", SECURITY_PRESET),
        )
    }

    // ------------------------------------------------------------------ the scripted Host

    /** A Host whose answers each test states; anything it does not model fails like an unregistered route. */
    private inner class ScriptedHost(
        private val required: Boolean,
        private val acknowledged: Boolean = false,
        /** How many too-early confirmations to answer; -1 never settles. */
        private val waitRounds: Int = 0,
        private val expireOnConfirm: Boolean = false,
        private val refuseSelect: Boolean = false,
        private val refuseBegin: Boolean = false,
    ) {
        private val lock = SynchronizedObject()
        private val selects = ArrayList<String>()
        private val cancels = ArrayList<String>()
        private var begins = 0
        private var confirms = 0
        private var waits = waitRounds

        fun presetCalls(): List<String> = synchronized(lock) { selects.toList() }
        fun cancelled(): List<String> = synchronized(lock) { cancels.toList() }
        fun beginCount(): Int = synchronized(lock) { begins }
        fun confirmCount(): Int = synchronized(lock) { confirms }

        /** True when this confirmation is too early; the interval is the Host's to decide. */
        private fun tooEarly(): Boolean = synchronized(lock) {
            when {
                waits == -1 -> true
                waits <= 0 -> false
                else -> { waits -= 1; true }
            }
        }

        val transport = object : RpcTransport {
            override suspend fun post(path: String, body: String): RpcHttpResponse {
                val envelope = WireJson.parseToJsonElement(body).jsonObject
                val rpcId = envelope["rpcId"]
                // The carrier path is `/api/<namespace>/<method>`; the envelope repeats it as `method`.
                val endpoint = path.removePrefix("/api/")

                // Every call's payload is `{"args": {...}}`; the keys are the host method's parameters.
                val args = envelope["payload"]?.jsonObject?.get("args")?.jsonObject

                val result = when (endpoint) {
                    "session/list" -> ok(WireJson.encodeToString(SessionListValue.serializer(), LIST))
                    "agentPresets/securityEntryState" -> ok(securityState(acknowledged))
                    "agentPresets/beginSecurityEntry" -> if (refuseBegin) {
                        err("security-entry/refused", "the Host refused the challenge")
                    } else {
                        val id = synchronized(lock) { begins += 1; "challenge-$begins" }
                        ok(
                            """{"id":"$id","waitMs":0,"declaration":"$DECLARATION",""" +
                                """"protection":{"state":"unavailable","revision":0,"capabilities":[]}}""",
                        )
                    }
                    "agentPresets/confirmSecurityEntry" -> {
                        synchronized(lock) { confirms += 1 }
                        when {
                            expireOnConfirm -> err("security-entry/expired", "the challenge expired")
                            tooEarly() -> err("security-entry/wait", "still reading", remaining = 1L)
                            else -> ok(securityState(true))
                        }
                    }
                    "agentPresets/cancelSecurityEntry" -> {
                        cancels += args?.get("id")?.jsonPrimitive?.content.orEmpty()
                        ok(securityState(false))
                    }
                    "agentPresets/select" -> {
                        val preset = args?.get("agentPreset")?.jsonPrimitive?.content.orEmpty()
                        if (refuseSelect) err("agent-preset-locked", "the session has started") else {
                            selects += preset
                            ok("\"$preset\"")
                        }
                    }
                    else -> err("gateway/internal", "unregistered $endpoint")
                }
                return RpcHttpResponse(200, """{"type":"server-response","rpcId":$rpcId,"result":$result}""")
            }

            override suspend fun <T> download(path: String, consume: (String?, String?, Source) -> T): T = error("unused")

            override suspend fun upload(
                path: String,
                contentType: String,
                contentLength: Long,
                body: Source,
                onProgress: ((Long) -> Unit)?,
            ): RpcHttpResponse = error("unused")
        }

        private fun securityState(ack: Boolean): String =
            """{"required":$required,"preset":"$SECURITY_PRESET","acknowledged":$ack,""" +
                """"protection":{"state":"unavailable","revision":0,"capabilities":[]}}"""

        private fun ok(value: String) = """{"ok":true,"value":$value}"""

        private fun err(code: String, message: String, remaining: Long? = null): String {
            val details = if (remaining == null) "{}" else """{"remainingMs":$remaining}"""
            return """{"ok":false,"error":{"code":"$code","message":"$message","details":$details}}"""
        }

        private val link = ScriptedLink(DshApiClient(transport))

        fun rig(): Rig = Rig(link).also { stores.add(it.store) }

        suspend fun up() = link.up()
        fun down() = link.down()
    }

    private class Rig(private val link: ScriptedLink) {
        val store = SessionStore(Platform(), link, NoLastSessions)

        suspend fun open(sessionId: String) {
            store.openSession(sessionId)
            withTimeout(WAIT_MS) { store.currentSessionId.first { it == sessionId } }
        }
    }

    private class ScriptedLink(private val api: DshApiClient) : HarnessConnection {
        private val mutable = MutableStateFlow(ConnectionUiState())
        override val state: StateFlow<ConnectionUiState> = mutable.asStateFlow()
        override var generation: HostGeneration? = null
            private set
        override var connectedApi: DshApiClient? = null
            private set
        override val eventFrames = MutableSharedFlow<RemoteEventFrame>()

        suspend fun up() {
            withTimeout(WAIT_MS) { mutable.subscriptionCount.first { it >= STORE_COLLECTORS } }
            val description = HostDescription("/home/demo")
            generation = HostGeneration(description, "client-1", MuxHolder.mux)
            connectedApi = api
            mutable.value = ConnectionUiState(
                phase = ConnectionPhase.CONNECTED,
                host = HOST,
                description = description,
                hasConnected = true,
                connectedGeneration = 1,
            )
        }

        fun down() {
            connectedApi = null
            generation = null
            mutable.value = ConnectionUiState(phase = ConnectionPhase.DISCONNECTED, host = HOST, hasConnected = true)
        }

        override suspend fun connect(config: HostConfig) = Unit

        override fun disconnect() = Unit

        override fun reconnectIfNeeded() = Unit
    }

    private object MuxHolder {
        val mux = RemoteStreamMux { sink ->
            object : MuxSocket {
                override fun start() = sink.onOpen()
                override fun close() = Unit
                override fun send(text: String): Boolean = true
            }
        }.also { it.start() }
    }

    private object NoLastSessions : LastSessionStore {
        override suspend fun lastSessionId(host: HostConfig): String? = null
        override suspend fun setLastSessionId(hostKey: String, sessionId: String) = Unit
    }

    private class MemoryStore : KeyValueStore {
        private val lock = SynchronizedObject()
        private val values = HashMap<String, String>()

        override fun getString(key: String): String? = synchronized(lock) { values[key] }

        override fun edit(changes: Map<String, String?>) = synchronized(lock) {
            changes.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
        }
    }

    private class Platform : StorePlatform {
        override val noCurrentGoalMessage = "No goal is set"
        override val migrationRequiredMessage = "Migration required"
        override val subagentReadOnlyMessage = "Read only"
        override val timeZoneId = "UTC"
        override val timeZoneOffsetSeconds = 0
        override val languageTag = "en-US"
        override val language = "en"
        override val appVersion = "0.0.0-test"
        override val pluginOperationStore: KeyValueStore = MemoryStore()
        override val composerDraftStore: KeyValueStore = MemoryStore()

        override fun log(message: String, throwable: Throwable?) = Unit
    }

    private companion object {
        const val WAIT_MS = 10_000L
        const val POLL_MS = 20L
        const val STORE_COLLECTORS = 2
        const val SECURITY_PRESET = "security"
        const val DECLARATION = "I will review every tool call this preset enables."
        const val SESSION_A = "demo-a"
        const val SESSION_B = "demo-b"
        const val HOST_ID = "host-1"
        val HOST = HostConfig(id = HOST_ID, name = "demo", host = "127.0.0.1", port = 3190)
        val LIST = SessionListValue(
            items = listOf(
                SessionSummary(sessionId = SESSION_A, updatedAt = 2_000, running = false, blank = true),
                SessionSummary(sessionId = SESSION_B, updatedAt = 1_000, running = false, blank = true),
            ),
        )
    }
}
