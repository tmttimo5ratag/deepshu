package com.labteto.dshmobile.core.wire.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Agent-preset DTOs, ported from `packages/host/apiproxy/src/api/agent-presets.schema.ts` and
 * `packages/host/apiproxy/src/api/agent-presets.ts` (v0.1.1-rc.2).
 */

/** Trust tier of an agent preset. */
@Serializable
enum class AgentPresetTrust {
    /**
     * A trust tier this build does not know.
     *
     * Presented as neither shipped nor authored, which is the honest reading: a preset from a tier
     * this client cannot name should not be labelled as if it came from the person. Failing the row
     * instead would empty the whole preset roster over one new word.
     */
    UNKNOWN,

    @SerialName("system")
    SYSTEM,

    @SerialName("user")
    USER,
}

/** AgentPresetEntry row of `agentPreset.list`. */
@Serializable
data class AgentPresetEntry(
    @SerialName("id") val id: String,
    @SerialName("trust") val trust: AgentPresetTrust = AgentPresetTrust.UNKNOWN,
    @SerialName("isDefault") val isDefault: Boolean,
    @SerialName("name") val name: String? = null,
    @SerialName("description") val description: String? = null,
    /** Present when the preset is known but its composition cannot be mounted. */
    @SerialName("broken") val broken: String? = null,
)

/** Value of `agentPreset.list`. */
@Serializable
data class AgentPresetListValue(
    @SerialName("presets") val presets: List<AgentPresetEntry> = emptyList(),
    /**
     * Whether presets can be authored from a client. Harness 0.1.7 declares presets in profile YAML
     * and dropped the field, so its absence means "no", not a malformed roster.
     */
    @SerialName("authorable") val authorable: Boolean = false,
    @SerialName("hasDocument") val hasDocument: Boolean = false,
    /** Dropped in harness 0.1.7, which gates the picker client-side; absent reads as enabled. */
    @SerialName("modeSelectionEnabled") val modeSelectionEnabled: Boolean = true,
)

/** Request payload of `agentPreset.select`. */
@Serializable
data class AgentPresetSelectRequest(
    @SerialName("sessionId") val sessionId: String,
    @SerialName("agentPreset") val agentPreset: String,
)

/** Value of `agentPreset.select`. */
@Serializable
data class AgentPresetSelectValue(
    @SerialName("agentPreset") val agentPreset: String,
)

/** Request payload of `agentPreset.read`. */
@Serializable
data class AgentPresetReadRequest(
    @SerialName("agentPreset") val agentPreset: String,
)

/** Value of `agentPreset.read`. */
@Serializable
data class AgentPresetReadValue(
    @SerialName("agentPreset") val agentPreset: String,
    @SerialName("trust") val trust: AgentPresetTrust = AgentPresetTrust.UNKNOWN,
    @SerialName("content") val content: String,
    @SerialName("name") val name: String? = null,
    @SerialName("description") val description: String? = null,
)

/** Request payload of `agentPreset.copy`. */
@Serializable
data class AgentPresetCopyRequest(
    @SerialName("from") val from: String,
    @SerialName("agentPreset") val agentPreset: String,
    @SerialName("name") val name: String? = null,
)

/** Value of `agentPreset.copy`. */
@Serializable
data class AgentPresetCopyValue(
    @SerialName("agentPreset") val agentPreset: String,
)

/** Request payload of `agentPreset.openDocument`. */
@Serializable
data class AgentPresetOpenDocumentRequest(
    @SerialName("agentPreset") val agentPreset: String,
)

/**
 * Value of `agentPreset.openDocument`: `{opened: true}` when the document opened,
 * `{opened: false, path}` when the deployment cannot open it (the path names the document).
 */
@Serializable
data class AgentPresetOpenDocumentValue(
    @SerialName("opened") val opened: Boolean,
    @SerialName("path") val path: String? = null,
)

/** Request payload of `agentPreset.remove`. */
@Serializable
data class AgentPresetRemoveRequest(
    @SerialName("agentPreset") val agentPreset: String,
)

/** Value of `agentPreset.remove` (empty object). */
@Serializable
class AgentPresetRemoveValue

/** Live state of the backend that watches domestic websites (`security-entry.ts`). */
@Serializable
enum class SecurityProtectionState {
    @SerialName("enabled")
    ENABLED,

    @SerialName("disabled")
    DISABLED,

    @SerialName("unavailable")
    UNAVAILABLE,
}

/** One protection capability the provider currently enforces. */
@Serializable
enum class SecurityProtectionCapability {
    @SerialName("mainland-domains")
    MAINLAND_DOMAINS,

    @SerialName("target-rules")
    TARGET_RULES,
}

/**
 * Live protection status reported by the Host, never a configuration mirror.
 *
 * `revision` increases whenever `state` or `capabilities` change, so a challenge opened under
 * older conditions can be refused at confirmation time (backend `types.ts:59-70`).
 */
@Serializable
data class SecurityProtectionStatus(
    @SerialName("state") val state: SecurityProtectionState,
    @SerialName("revision") val revision: Long = 0,
    @SerialName("capabilities") val capabilities: List<SecurityProtectionCapability> = emptyList(),
)

/** Value of `agentPresets/securityEntryState`: first-entry policy plus live protection. */
@Serializable
data class SecurityEntryState(
    /** Whether this deployment requires the first-entry acknowledgement. */
    @SerialName("required") val required: Boolean,
    /** Preset identity the acknowledgement protects. */
    @SerialName("preset") val preset: String,
    /** Whether this Host lifetime already recorded the acknowledgement. */
    @SerialName("acknowledged") val acknowledged: Boolean,
    /** Live protection state at read time. */
    @SerialName("protection") val protection: SecurityProtectionStatus,
)

/** Value of `agentPresets/beginSecurityEntry`: one single-use first-entry challenge. */
@Serializable
data class SecurityEntryChallenge(
    /** Single-use identity; replaced by every new challenge. */
    @SerialName("id") val id: String,
    /** Minimum reading duration before the Host accepts a confirmation. */
    @SerialName("waitMs") val waitMs: Long,
    /** Exact declaration to echo back; empty when protection is enabled and available. */
    @SerialName("declaration") val declaration: String,
    /** Protection state the challenge was issued under. */
    @SerialName("protection") val protection: SecurityProtectionStatus,
)

/** Value of `agentPresets/read`: one preset's stored composition. */
@Serializable
data class AgentPresetDocument(
    /** The preset the composition belongs to. */
    @SerialName("agentPreset") val agentPreset: String,
    /** Trust of the root this preset was discovered under. */
    @SerialName("trust") val trust: AgentPresetTrust = AgentPresetTrust.UNKNOWN,
    /** The composition exactly as stored. */
    @SerialName("content") val content: String,
    /** Display name the preset published. */
    @SerialName("name") val name: String? = null,
    /** One sentence on what this preset is for. */
    @SerialName("description") val description: String? = null,
)

/**
 * The tier a new conversation follows when its caller names no mode.
 *
 * The harness's own values, from `agent-preset-registry/src/types.ts:29`. They are a policy about
 * *which* mode a new session inherits, not a mode itself: `always-default` ignores the history,
 * `last-conversation` follows the newest successful conversation anywhere, and
 * `last-conversation-in-workspace` follows the newest one inside the project the session joins.
 */
@Serializable
enum class NewConversationDefaultMode {
    @SerialName("always-default")
    ALWAYS_DEFAULT,

    @SerialName("last-conversation")
    LAST_CONVERSATION,

    @SerialName("last-conversation-in-workspace")
    LAST_CONVERSATION_IN_WORKSPACE,

    /** A value a later harness added; the picker shows nothing rather than guessing. */
    UNKNOWN,
    ;

    /**
     * The wire spelling this tier is sent as, or null for [UNKNOWN].
     *
     * Null rather than a guess: [UNKNOWN] is this client's placeholder for a value a later harness
     * introduced, and sending one of the three known spellings in its place would ask the host to
     * store a policy the reader never chose.
     */
    val wireValue: String?
        get() = when (this) {
            ALWAYS_DEFAULT -> "always-default"
            LAST_CONVERSATION -> "last-conversation"
            LAST_CONVERSATION_IN_WORKSPACE -> "last-conversation-in-workspace"
            UNKNOWN -> null
        }
}

/** Value of `agentPresets/newConversationDefaultPolicy` and `setNewConversationDefault`. */
@Serializable
data class NewConversationDefaultPolicy(
    @SerialName("mode") val mode: NewConversationDefaultMode = NewConversationDefaultMode.UNKNOWN,
)
