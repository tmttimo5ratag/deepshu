package com.labteto.dshmobile.distribution

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.DsRowItem

/**
 * The sponsor page this distribution used to point at answers 404: the fork does not own
 * `github.com/sponsors/deepseek-harness-uncensored-id`, and `openUri` fails silently, so the row
 * opened nothing at all. It is null rather than deleted so the decision stays in one place: point
 * this at a page this fork actually owns and the row comes back unchanged. Donations are not
 * redirected to any other party, and the sponsor row string stays in every locale.
 */
internal val SPONSOR_URL: String? = null

/**
 * Settings, About: a link to GitHub Sponsors, the only way money reaches the project from this
 * distribution. No billing here; the Google Play distribution has a tip jar in the same place.
 *
 * Draws nothing while [SPONSOR_URL] is null, which is the current state of this fork.
 */
@Composable
fun SupportSettingsRows() {
    val url = SPONSOR_URL
    if (url != null) {
        val uriHandler = LocalUriHandler.current
        DsRowItem(
            title = stringResource(R.string.support_sponsor_row),
            showChevron = true,
            onClick = { runCatching { uriHandler.openUri(url) } },
        )
    }
}
