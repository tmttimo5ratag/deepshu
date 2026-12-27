package com.labteto.dshmobile.ui.screens.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.BuildConfig
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.DsButton
import com.labteto.dshmobile.ui.components.DsButtonSize
import com.labteto.dshmobile.ui.components.DsButtonVariant
import com.labteto.dshmobile.ui.components.DsCard
import com.labteto.dshmobile.ui.components.DsDivider
import com.labteto.dshmobile.ui.components.DsFullScreenDialog
import com.labteto.dshmobile.ui.components.DsIconButton
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.ui.components.DsPill
import com.labteto.dshmobile.ui.components.DsTopBar
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.theme.DsShapes
import com.labteto.dshmobile.ui.theme.DsSpacing
import com.labteto.dshmobile.ui.theme.DsTheme
import com.labteto.dshmobile.ui.theme.DsType
import java.io.FileNotFoundException

/** Membaca file catatan perubahan lokal dari APK assets tanpa akses jaringan. */
private fun readPatchHistoryAsset(context: Context): String? = try {
    context.assets.open(PatchHistoryParser.ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
} catch (_: FileNotFoundException) {
    null
} catch (_: Exception) {
    null
}

/**
 * Layar penuh "Yang Baru" (offline-first) yang dibuka dari Pengaturan > Tentang.
 *
 * Menampilkan catatan untuk versi APK yang sedang terpasang secara terpisah dari riwayat
 * versi lain, lengkap dengan status, keterbatasan yang diketahui, dan bukti pengujian.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PatchHistoryDialog(
    onDismiss: () -> Unit,
    protect: Boolean = false,
    installedIdentity: InstalledBuildIdentity = InstalledBuildIdentity(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        distribution = BuildConfig.DISTRIBUTION,
        buildId = BuildConfig.BUILD_CANDIDATE_ID,
        gitCommit = BuildConfig.GIT_COMMIT,
        worktreeState = BuildConfig.GIT_WORKTREE_STATE,
        applicationId = BuildConfig.APPLICATION_ID,
    ),
    rawJsonOverride: String? = null,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val configuration = LocalConfiguration.current
    val languageTag = configuration.locales.get(0)?.toLanguageTag() ?: "in"
    val colors = DsTheme.colors

    val state = remember(rawJsonOverride, installedIdentity) {
        val raw = rawJsonOverride ?: readPatchHistoryAsset(context)
        PatchHistoryParser.loadFromJson(raw, installedIdentity)
    }

    var showOtherVersions by rememberSaveable { mutableStateOf(false) }

    DsFullScreenDialog(onDismissRequest = onDismiss) {
        if (protect) {
            com.labteto.dshmobile.ui.components.SecureContent()
        }
        DsTopBar(
            title = stringResource(R.string.patch_history_title),
            subtitle = stringResource(
                R.string.patch_history_installed_meta,
                installedIdentity.versionName,
                installedIdentity.versionCode,
                installedIdentity.distribution,
            ),
            trailing = {
                DsIconButton(
                    icon = DsIcons.Close,
                    contentDescription = stringResource(R.string.patch_history_close),
                    onClick = onDismiss,
                )
            },
        )
        DsDivider()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(DsSpacing.comfortable),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.medium),
        ) {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DsSpacing.small),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.xsmall),
                ) {
                    DsPill(text = stringResource(R.string.patch_history_offline_badge))
                    DsPill(
                        text = stringResource(
                            R.string.patch_history_installed_badge,
                            installedIdentity.versionName,
                            installedIdentity.versionCode,
                        ),
                        selected = true,
                    )
                    if (installedIdentity.applicationId.isNotBlank()) {
                        DsPill(text = installedIdentity.applicationId)
                    }
                    if (installedIdentity.buildId.isNotBlank()) {
                        DsPill(text = installedIdentity.buildId)
                    }
                    if (installedIdentity.gitCommit.isNotBlank()) {
                        val isDirty = installedIdentity.worktreeState.equals(
                            InstalledBuildIdentity.WORKTREE_DIRTY,
                            ignoreCase = true,
                        )
                        val commitLabel = if (isDirty) {
                            "${installedIdentity.gitCommit.take(7)}-dirty"
                        } else {
                            installedIdentity.gitCommit.take(7)
                        }
                        DsPill(text = commitLabel, warn = isDirty)
                    }
                    if (state is PatchHistoryLoadState.Loaded) {
                        when (state.identityStatus) {
                            PatchHistoryIdentityStatus.VERIFIED -> DsPill(
                                text = stringResource(R.string.patch_history_identity_verified),
                                selected = true,
                            )
                            PatchHistoryIdentityStatus.CANDIDATE_UNVERIFIED -> DsPill(
                                text = stringResource(R.string.patch_history_identity_candidate_badge),
                                warn = true,
                            )
                            PatchHistoryIdentityStatus.MODIFIED_WORKTREE -> DsPill(
                                text = stringResource(R.string.patch_history_identity_dirty_badge),
                                warn = true,
                            )
                            PatchHistoryIdentityStatus.UNAVAILABLE -> DsPill(
                                text = stringResource(R.string.patch_history_identity_unavailable_badge),
                                warn = true,
                            )
                            PatchHistoryIdentityStatus.AMBIGUOUS -> DsPill(
                                text = stringResource(R.string.patch_history_identity_ambiguous_badge),
                                warn = true,
                            )
                            PatchHistoryIdentityStatus.NO_MATCH -> DsPill(
                                text = stringResource(R.string.patch_history_identity_unmatched_badge),
                                warn = true,
                            )
                        }
                    }
                }
            }

            when (state) {
                PatchHistoryLoadState.Missing -> item {
                    StatusMessageCard(
                        title = stringResource(R.string.patch_history_unavailable_title),
                        body = stringResource(
                            R.string.patch_history_unavailable_body,
                            installedIdentity.versionName,
                            installedIdentity.versionCode,
                        ),
                    )
                }

                is PatchHistoryLoadState.Invalid -> item {
                    StatusMessageCard(
                        title = stringResource(R.string.patch_history_invalid_title),
                        body = stringResource(R.string.patch_history_invalid_body, state.reason),
                    )
                }

                is PatchHistoryLoadState.Loaded -> {
                    item {
                        Text(
                            text = stringResource(R.string.patch_history_current_section),
                            style = DsType.rowTitle,
                            color = colors.labelPrimary,
                        )
                    }

                    when (state.identityStatus) {
                        PatchHistoryIdentityStatus.UNAVAILABLE -> item {
                            StatusMessageCard(
                                title = stringResource(R.string.patch_history_identity_unavailable_title),
                                body = stringResource(
                                    R.string.patch_history_identity_unavailable_body,
                                    state.installedVersionName,
                                    state.installedVersionCode,
                                    state.installedIdentity.distribution,
                                ),
                            )
                        }

                        PatchHistoryIdentityStatus.AMBIGUOUS -> item {
                            StatusMessageCard(
                                title = stringResource(R.string.patch_history_identity_ambiguous_title),
                                body = stringResource(
                                    R.string.patch_history_identity_ambiguous_body,
                                    state.installedVersionName,
                                    state.installedVersionCode,
                                    state.installedIdentity.distribution,
                                ),
                            )
                        }

                        PatchHistoryIdentityStatus.NO_MATCH -> item {
                            StatusMessageCard(
                                title = stringResource(R.string.patch_history_empty_title),
                                body = stringResource(
                                    R.string.patch_history_empty_body,
                                    state.installedVersionName,
                                    state.installedVersionCode,
                                    state.installedIdentity.distribution,
                                ),
                            )
                        }

                        PatchHistoryIdentityStatus.CANDIDATE_UNVERIFIED -> {
                            item {
                                val shortCommit = state.installedIdentity.gitCommit.trim().take(7).ifBlank { "-" }
                                val worktreeLabel = state.installedIdentity.worktreeState.trim().ifBlank {
                                    InstalledBuildIdentity.WORKTREE_UNKNOWN
                                }
                                StatusMessageCard(
                                    title = stringResource(R.string.patch_history_identity_candidate_title),
                                    body = stringResource(
                                        R.string.patch_history_identity_candidate_body,
                                        state.installedVersionName,
                                        state.installedVersionCode,
                                        state.installedIdentity.distribution,
                                        state.installedIdentity.buildId.ifBlank { "-" },
                                        shortCommit,
                                        worktreeLabel,
                                    ),
                                )
                            }
                            items(state.currentEntries, key = { it.id }) { entry ->
                                PatchHistoryEntryCard(
                                    entry = entry,
                                    languageTag = languageTag,
                                    isInstalledBuild = true,
                                    isModifiedWorktree = false,
                                )
                            }
                        }

                        PatchHistoryIdentityStatus.MODIFIED_WORKTREE -> {
                            item {
                                StatusMessageCard(
                                    title = stringResource(R.string.patch_history_identity_dirty_title),
                                    body = stringResource(
                                        R.string.patch_history_identity_dirty_body,
                                        state.installedIdentity.buildId.ifBlank { state.installedVersionName },
                                    ),
                                )
                            }
                            items(state.currentEntries, key = { it.id }) { entry ->
                                PatchHistoryEntryCard(
                                    entry = entry,
                                    languageTag = languageTag,
                                    isInstalledBuild = true,
                                    isModifiedWorktree = true,
                                )
                            }
                        }

                        PatchHistoryIdentityStatus.VERIFIED -> {
                            items(state.currentEntries, key = { it.id }) { entry ->
                                PatchHistoryEntryCard(
                                    entry = entry,
                                    languageTag = languageTag,
                                    isInstalledBuild = true,
                                    isModifiedWorktree = false,
                                )
                            }
                        }
                    }

                    if (state.otherEntries.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(DsSpacing.xsmall))
                            DsButton(
                                text = if (showOtherVersions) {
                                    stringResource(R.string.patch_history_hide_other_versions, state.otherEntries.size)
                                } else {
                                    stringResource(R.string.patch_history_show_other_versions, state.otherEntries.size)
                                },
                                onClick = { showOtherVersions = !showOtherVersions },
                                variant = DsButtonVariant.Outline,
                                size = DsButtonSize.Small,
                                icon = FeatherIcons.Layers,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        if (showOtherVersions) {
                            item {
                                Text(
                                    text = stringResource(R.string.patch_history_other_section_notice),
                                    style = DsType.small13,
                                    color = colors.labelTertiary,
                                )
                            }
                            items(state.otherEntries, key = { "other-${it.id}" }) { entry ->
                                PatchHistoryEntryCard(
                                    entry = entry,
                                    languageTag = languageTag,
                                    isInstalledBuild = false,
                                    isModifiedWorktree = false,
                                )
                            }
                        }
                    }

                    state.releasesUrl?.let { url ->
                        item {
                            DsCard {
                                Text(
                                    text = stringResource(R.string.patch_history_github_hint),
                                    style = DsType.small13,
                                    color = colors.labelTertiary,
                                )
                                DsButton(
                                    text = stringResource(R.string.patch_history_open_github),
                                    onClick = { runCatching { uriHandler.openUri(url) } },
                                    variant = DsButtonVariant.Ghost,
                                    size = DsButtonSize.Small,
                                    icon = FeatherIcons.ExternalLink,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(DsSpacing.large)) }
        }
    }
}

@Composable
private fun StatusMessageCard(title: String, body: String) {
    val colors = DsTheme.colors
    DsCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.small),
        ) {
            Icon(
                imageVector = FeatherIcons.Info,
                contentDescription = null,
                tint = colors.warnLabel,
            )
            Text(text = title, style = DsType.std14Strong, color = colors.labelPrimary)
        }
        Text(text = body, style = DsType.small13, color = colors.labelSecondary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PatchHistoryEntryCard(
    entry: PatchHistoryEntry,
    languageTag: String,
    isInstalledBuild: Boolean,
    isModifiedWorktree: Boolean,
) {
    val colors = DsTheme.colors
    val parsedStatus = PatchHistoryStatus.fromWire(entry.status)
    var detailsExpanded by rememberSaveable(entry.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DsShapes.block)
            .background(colors.bgLayer1)
            .border(1.dp, colors.borderL2, DsShapes.block)
            .padding(DsSpacing.comfortable),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.small),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.xsmall),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.xsmall),
        ) {
            DsPill(
                text = entry.status.uppercase(),
                warn = parsedStatus?.isWarning != false,
            )
            DsPill(text = stageLabel(entry.stage))
            if (!isInstalledBuild) {
                DsPill(
                    text = stringResource(R.string.patch_history_not_installed_badge),
                    warn = true,
                )
            } else if (isModifiedWorktree) {
                DsPill(
                    text = stringResource(R.string.patch_history_identity_dirty_badge),
                    warn = true,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val titleText = if (entry.versionCode != null) {
                "${entry.version} (${entry.versionCode})"
            } else {
                entry.version
            }
            Text(text = titleText, style = DsType.rowTitle, color = colors.labelPrimary)
            val meta = listOfNotNull(
                entry.date.takeIf { it.isNotBlank() },
                entry.candidateLabel.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(text = meta, style = DsType.small13, color = colors.labelTertiary)
            }
            if (entry.buildId.isNotBlank() || entry.distributions.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.patch_history_build_meta,
                        entry.buildId.ifBlank { "-" },
                        entry.distributions.joinToString(", ").ifBlank { "-" },
                    ),
                    style = DsType.small13,
                    color = colors.labelTertiary,
                )
            }
        }

        Text(
            text = PatchHistoryParser.localizedSummary(entry, languageTag),
            style = DsType.std14,
            color = colors.labelSecondary,
        )

        if (entry.added.isNotEmpty()) {
            BulletSection(stringResource(R.string.patch_history_added), entry.added)
        }
        if (entry.fixed.isNotEmpty()) {
            BulletSection(stringResource(R.string.patch_history_fixed), entry.fixed)
        }
        if (entry.changed.isNotEmpty()) {
            BulletSection(stringResource(R.string.patch_history_changed), entry.changed)
        }

        if (entry.impact.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.patch_history_impact),
                    style = DsType.std14Strong,
                    color = colors.labelPrimary,
                )
                Text(text = entry.impact, style = DsType.small13, color = colors.labelSecondary)
            }
        }

        if (entry.knownIssues.isNotEmpty()) {
            BulletSection(
                title = stringResource(R.string.patch_history_known_issues),
                items = entry.knownIssues,
                titleColor = colors.warnLabel,
            )
        }

        DsButton(
            text = stringResource(
                if (detailsExpanded) R.string.patch_history_hide_details
                else R.string.patch_history_show_details,
            ),
            onClick = { detailsExpanded = !detailsExpanded },
            variant = DsButtonVariant.Ghost,
            size = DsButtonSize.Small,
            icon = FeatherIcons.FileText,
        )

        if (detailsExpanded) {
            DsDivider()
            TestSection(entry.tests)
            EvidenceSection(entry.evidence)
            if (entry.artifacts.isNotEmpty()) {
                ArtifactSection(entry.artifacts)
            }
        }
    }
}

@Composable
private fun stageLabel(stage: String): String = when (PatchHistoryStage.fromWire(stage)) {
    PatchHistoryStage.COMMITTED -> stringResource(R.string.patch_history_stage_committed)
    PatchHistoryStage.PUSHED -> stringResource(R.string.patch_history_stage_pushed)
    PatchHistoryStage.TESTED -> stringResource(R.string.patch_history_stage_tested)
    PatchHistoryStage.RELEASED -> stringResource(R.string.patch_history_stage_released)
    null -> stage
}

@Composable
private fun BulletSection(
    title: String,
    items: List<String>,
    titleColor: androidx.compose.ui.graphics.Color = DsTheme.colors.labelPrimary,
) {
    val colors = DsTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = title, style = DsType.std14Strong, color = titleColor)
        items.forEach { item ->
            Text(
                text = "• $item",
                style = DsType.small13,
                color = colors.labelSecondary,
            )
        }
    }
}

@Composable
private fun TestSection(tests: PatchHistoryTests) {
    val colors = DsTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.patch_history_tests),
            style = DsType.std14Strong,
            color = colors.labelPrimary,
        )
        if (tests.passed.isNotEmpty()) {
            BulletSection(stringResource(R.string.patch_history_tests_passed), tests.passed)
        }
        if (tests.failed.isNotEmpty()) {
            BulletSection(
                stringResource(R.string.patch_history_tests_failed),
                tests.failed,
                titleColor = colors.error,
            )
        }
        if (tests.notRun.isNotEmpty()) {
            BulletSection(
                stringResource(R.string.patch_history_tests_not_run),
                tests.notRun,
                titleColor = colors.warnLabel,
            )
        }
        if (tests.blocked.isNotEmpty()) {
            BulletSection(
                stringResource(R.string.patch_history_tests_blocked),
                tests.blocked,
                titleColor = colors.warnLabel,
            )
        }
        if (tests.passed.isEmpty() && tests.failed.isEmpty() && tests.notRun.isEmpty() && tests.blocked.isEmpty()) {
            Text(
                text = stringResource(R.string.patch_history_tests_none),
                style = DsType.small13,
                color = colors.labelTertiary,
            )
        }
    }
}

@Composable
private fun EvidenceSection(evidence: PatchHistoryEvidence) {
    val colors = DsTheme.colors
    val lines = buildList {
        if (evidence.branch.isNotBlank()) add("Branch: ${evidence.branch}")
        if (evidence.baseCommit.isNotBlank()) add("Base SHA: ${evidence.baseCommit}")
        if (evidence.commits.isNotEmpty()) add("Commits: ${evidence.commits.joinToString(", ")}")
        if (evidence.ciRuns.isNotEmpty()) add("CI: ${evidence.ciRuns.joinToString(", ")}")
        if (evidence.issues.isNotEmpty()) add("Issues: ${evidence.issues.joinToString(", ")}")
        if (evidence.note.isNotBlank()) add(evidence.note)
    }
    if (lines.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = stringResource(R.string.patch_history_evidence),
            style = DsType.std14Strong,
            color = colors.labelPrimary,
        )
        lines.forEach { line ->
            Text(
                text = line,
                style = DsType.small13.copy(fontFamily = FontFamily.Monospace),
                color = colors.labelTertiary,
            )
        }
    }
}

@Composable
private fun ArtifactSection(artifacts: List<PatchHistoryArtifact>) {
    val colors = DsTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.patch_history_artifacts),
            style = DsType.std14Strong,
            color = colors.labelPrimary,
        )
        artifacts.forEach { artifact ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (artifact.target.isNotBlank()) "${artifact.name} (${artifact.target})" else artifact.name,
                    style = DsType.small13,
                    color = colors.labelSecondary,
                )
                if (artifact.sha256.isNotBlank()) {
                    Text(
                        text = "SHA-256: ${artifact.sha256}",
                        style = DsType.small13.copy(fontFamily = FontFamily.Monospace),
                        color = colors.labelTertiary,
                    )
                }
            }
        }
    }
}
