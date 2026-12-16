package com.labteto.dshmobile.distribution

import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The github distribution used to advertise GitHub Sponsors at
 * `github.com/sponsors/deepseek-harness-uncensored-id`, a page this fork does not own: it answers
 * 404, and `openUri` is wrapped in `runCatching`, so tapping the row in Settings > About opened
 * nothing and said nothing. The row is gone until the fork has a page of its own.
 *
 * The assertion is on the constant rather than on pixels because the decision is one value: point
 * [SPONSOR_URL] at a page this fork actually owns and the row comes back unchanged. Re-enabling a
 * dead link has to fail here first, where the reason is written down.
 */
class SupportSettingsRowsTest {

    @Test
    fun theGithubDistributionAdvertisesNoSponsorPageItDoesNotOwn() {
        assertNull(
            "SPONSOR_URL is set again. The previous value, " +
                "github.com/sponsors/deepseek-harness-uncensored-id, answers 404 for this fork and " +
                "openUri fails silently, so the row opens nothing. Set it only to a sponsor page " +
                "this fork actually owns.",
            SPONSOR_URL,
        )
    }
}
