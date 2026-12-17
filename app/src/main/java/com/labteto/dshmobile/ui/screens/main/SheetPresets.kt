package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import com.labteto.dshmobile.ui.components.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.dto.AgentPresetEntry
import com.labteto.dshmobile.core.wire.dto.AgentPresetListValue
import com.labteto.dshmobile.core.wire.dto.AgentPresetTrust
import com.labteto.dshmobile.core.wire.dto.NewConversationDefaultMode
import com.labteto.dshmobile.data.PresetSelectionOutcome
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.DsBottomSheet
import com.labteto.dshmobile.ui.components.DsButtonVariant
import com.labteto.dshmobile.ui.components.DsDialog
import com.labteto.dshmobile.ui.components.DsPill
import com.labteto.dshmobile.ui.components.DsTextAction
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.theme.DsAnimations
import com.labteto.dshmobile.ui.theme.DsShapes
import com.labteto.dshmobile.ui.theme.DsSpacing
import com.labteto.dshmobile.ui.theme.DsTheme
import com.labteto.dshmobile.ui.theme.DsType
import kotlinx.coroutines.launch

/**
 * The agent-preset picker (design 14's "Agent preset" row, opened).
 *
 * A preset determines which tools an agent has, so the harness pins it for the life of a session
 * and refuses a change once work has started. Rather than surfacing that as a failure after the
 * fact, the rows go inert with an explanation whenever the session is no longer blank.
 */
@Composable
internal fun PresetsSheet(
    presets: AgentPresetListValue?,
    currentPreset: String?,
    sessionBlank: Boolean,
    store: SessionStore,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val colors = DsTheme.colors
    val haptics = rememberDsHaptics()
    // Null until a read has shown whether this host answers `agentPresets/read`.
    val viewable by store.presetCompositionAvailable.collectAsStateWithLifecycle()
    val pendingNotice by store.securityEntryPrompt.collectAsStateWithLifecycle()
    var viewing by remember { mutableStateOf<AgentPresetEntry?>(null) }
    var confirming by remember { mutableStateOf(false) }
    // Which mode a session started without a choice follows. Null means this host does not answer
    // the question, and the section below is not drawn at all.
    val newDefault by store.newConversationDefault.collectAsStateWithLifecycle()
    val savingDefault by store.newConversationDefaultSaving.collectAsStateWithLifecycle()
    var defaultRefused by remember { mutableStateOf(false) }
    viewing?.let { PresetCompositionPage(it, store, onClose = { viewing = null }) }
    // A web-profile Host gates its security preset behind the first-entry notice. The store opens
    // the challenge and hands it here; the person reads the declaration, and only then does the
    // confirmation pin the preset. DsDialog is the shared plate: the window and the insets that keep
    // the buttons off the gesture bar come from DsWindow, never from a hand-built AlertDialog.
    pendingNotice?.let { notice ->
        DsDialog(
            title = stringResource(R.string.security_entry_title),
            onDismiss = {
                haptics.tap()
                scope.launch { store.cancelPendingSecurityEntry() }
            },
            body = {
                Text(stringResource(R.string.security_entry_body), style = DsType.small13)
                notice.challenge.declaration
                    .takeIf { it.isNotBlank() }
                    ?.let { Text(it, style = DsType.caption11, color = colors.labelTertiary) }
                if (confirming) {
                    Text(
                        stringResource(R.string.security_entry_waiting),
                        style = DsType.caption11,
                        color = colors.labelTertiary,
                    )
                }
            },
            actions = {
                FeatureAction(stringResource(R.string.security_entry_cancel), enabled = !confirming) {
                    haptics.tap()
                    scope.launch { store.cancelPendingSecurityEntry() }
                }
                FeatureAction(
                    stringResource(R.string.security_entry_confirm),
                    enabled = !confirming,
                    variant = DsButtonVariant.Primary,
                ) {
                    haptics.selection()
                    confirming = true
                    scope.launch {
                        val applied = store.confirmPendingSecurityEntry()
                        confirming = false
                        if (applied) onDismiss()
                    }
                }
            },
        )
    }
    DsBottomSheet(
        title = stringResource(R.string.presets_title),
        subtitle = if (sessionBlank) null else stringResource(R.string.presets_locked),
        onDismiss = {
            haptics.tap()
            onDismiss()
        },
    ) {
        val entries = presets?.presets.orEmpty()
        if (entries.isEmpty()) {
            Text(
                stringResource(R.string.presets_empty),
                style = DsType.small13,
                color = colors.labelTertiary,
            )
            return@DsBottomSheet
        }
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.xsmall),
        ) {
            entries.forEach { entry ->
                val selected = entry.id == currentPreset
                val selectable = sessionBlank && entry.broken == null
                val fill by animateColorAsState(
                    targetValue = if (selected) colors.accentTertiary else colors.bgModulePlatform,
                    animationSpec = DsAnimations.tabSwapColor,
                    label = "presetCardFill",
                )
                val stroke by animateColorAsState(
                    targetValue = if (selected) colors.accent else colors.borderL1,
                    animationSpec = DsAnimations.tabSwapColor,
                    label = "presetCardStroke",
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = DsShapes.block,
                    color = fill,
                    border = BorderStroke(1.dp, stroke),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = selectable) {
                                haptics.selection()
                                scope.launch {
                                    if (store.selectAgentPreset(entry.id) == PresetSelectionOutcome.APPLIED) onDismiss()
                                }
                            }
                            .heightIn(min = 60.dp)
                            .padding(horizontal = DsSpacing.medium, vertical = DsSpacing.small),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    entry.displayName(),
                                    style = DsType.rowTitle,
                                    color = when {
                                        selected -> colors.accent
                                        selectable -> colors.labelPrimary
                                        else -> colors.labelTertiary
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                when (entry.trust) {
                                    AgentPresetTrust.SYSTEM -> R.string.presets_system
                                    AgentPresetTrust.USER -> R.string.presets_user
                                    // A tier this build cannot name is better left unlabelled than
                                    // mislabelled as something the person authored themselves.
                                    AgentPresetTrust.UNKNOWN -> null
                                }?.let { trustLabel ->
                                    Spacer(Modifier.width(DsSpacing.xsmall))
                                    DsPill(text = stringResource(trustLabel))
                                }
                                if (entry.isDefault) {
                                    Spacer(Modifier.width(DsSpacing.tiny))
                                    DsPill(text = stringResource(R.string.presets_default))
                                }
                            }
                            entry.displayDescription()?.let {
                                Text(
                                    it,
                                    style = DsType.small13,
                                    color = colors.labelTertiary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            entry.broken?.let {
                                Text(
                                    stringResource(R.string.presets_broken, it),
                                    style = DsType.caption11,
                                    color = colors.warnLabel,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            // Reading is allowed on every row, broken ones included: a failed preset's
                            // diagnostic points into its own contents. A host without the call hides it.
                            if (viewable != false) {
                                DsTextAction(
                                    label = stringResource(R.string.preset_comp_open),
                                    onClick = { viewing = entry },
                                    contentDescription = stringResource(R.string.preset_comp_open_for, entry.displayName()),
                                )
                            }
                        }
                        if (selected) {
                            Spacer(Modifier.width(DsSpacing.small))
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = stringResource(R.string.presets_current),
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            // Which mode a session started without a choice follows. This is a policy about
            // inheritance, not a mode: it never changes the open session, so it stays usable after
            // the harness has pinned this one. A host that does not answer the question draws
            // nothing here rather than offering a choice it would refuse.
            newDefault?.let { current ->
                Text(
                    stringResource(R.string.preset_new_default_title),
                    style = DsType.rowTitle,
                    color = colors.labelPrimary,
                    modifier = Modifier.padding(top = DsSpacing.small),
                )
                Text(
                    stringResource(R.string.preset_new_default_hint),
                    style = DsType.caption11,
                    color = colors.labelTertiary,
                )
                NewConversationDefaultRows(
                    current = current,
                    enabled = !savingDefault,
                    onPick = { mode ->
                        haptics.selection()
                        scope.launch { defaultRefused = !store.setNewConversationDefault(mode) }
                    },
                )
                if (defaultRefused) {
                    Text(
                        stringResource(R.string.preset_new_default_failed),
                        style = DsType.caption11,
                        color = colors.warnLabel,
                    )
                }
            }
        }
    }
}

/**
 * The three tiers a new conversation can follow, as tappable rows rather than a segmented control:
 * three labels of this length do not fit a 360 dp phone at a large font scale, and a row wraps.
 */
@Composable
private fun NewConversationDefaultRows(
    current: NewConversationDefaultMode,
    enabled: Boolean,
    onPick: (NewConversationDefaultMode) -> Unit,
) {
    val colors = DsTheme.colors
    val options = listOf(
        NewConversationDefaultMode.ALWAYS_DEFAULT to R.string.preset_new_default_always,
        NewConversationDefaultMode.LAST_CONVERSATION to R.string.preset_new_default_last,
        NewConversationDefaultMode.LAST_CONVERSATION_IN_WORKSPACE to R.string.preset_new_default_last_workspace,
    )
    Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.tiny)) {
        options.forEach { (mode, label) ->
            val selected = mode == current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled && !selected) { onPick(mode) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = DsSpacing.small, vertical = DsSpacing.xsmall),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(label),
                    style = DsType.small13,
                    color = if (selected) colors.accent else colors.labelPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = stringResource(R.string.presets_current),
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
