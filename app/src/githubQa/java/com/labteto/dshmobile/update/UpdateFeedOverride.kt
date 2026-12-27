package com.labteto.dshmobile.update

import android.content.Context

/**
 * QA side-by-side builds keep the release no-op update feed override (`null`) so QA APKs
 * (`com.deepshu.mobile.qa`) do not mutate or override updater sources via local debug files.
 */
internal object UpdateFeedOverride {
    @Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
    fun read(context: Context): UpdateFeed? = null
}
