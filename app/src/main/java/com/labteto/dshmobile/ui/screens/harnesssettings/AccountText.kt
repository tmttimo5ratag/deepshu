package com.labteto.dshmobile.ui.screens.harnesssettings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import com.labteto.dshmobile.core.account.AccountNotice
import java.time.Instant
import java.time.OffsetDateTime

/**
 * The notices still worth showing at [now]. The server's expiry is checked again when the notice
 * is drawn, as the harness's own client does: a notice that has run out is not shown, and one
 * whose timestamp cannot be read is not taken for expired. An empty expiry never expires.
 */
internal fun liveNotices(notices: List<AccountNotice>, now: Instant): List<AccountNotice> =
    notices.filter { notice ->
        val expires = parseInstant(notice.expiresAt)
        notice.expiresAt.isEmpty() || expires == null || expires.isAfter(now)
    }

private fun parseInstant(text: String): Instant? {
    if (text.isEmpty()) return null
    return runCatching { Instant.parse(text) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(text).toInstant() }.getOrNull()
}

/**
 * Platform-independent payload passed to [SensitiveClipboardWriter] so [copySensitive] can be
 * exercised in JVM unit tests without an Android runtime.
 */
internal data class SensitiveClipRequest(
    val label: String,
    val text: String,
    val extras: Map<String, Boolean>,
)

/** Seam for writing a sensitive clip; returns `false` when no clipboard is available or the write fails. */
internal fun interface SensitiveClipboardWriter {
    fun write(request: SensitiveClipRequest): Boolean
}

/**
 * Put [text] on the clipboard marked as sensitive, so Android 13 and newer keep it out of the
 * clipboard preview and the keyboard's suggestions. The sign-in link carries a one-time code, which is
 * why it goes through here and not through the plain text copy the rest of the app uses.
 *
 * Returns `true` only when the clipboard service accepted the clip, and `false` if the service is
 * absent or rejects the write.
 */
internal fun copySensitive(context: Context, label: String, text: String): Boolean =
    copySensitive(label, text, androidSensitiveClipboardWriter(context))

internal fun copySensitive(
    label: String,
    text: String,
    writer: SensitiveClipboardWriter?,
): Boolean {
    if (writer == null) return false
    val request = SensitiveClipRequest(
        label = label,
        text = text,
        extras = mapOf(IS_SENSITIVE to true),
    )
    return runCatching { writer.write(request) }.getOrDefault(false)
}

private fun androidSensitiveClipboardWriter(context: Context): SensitiveClipboardWriter? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    return SensitiveClipboardWriter { request ->
        val clip = ClipData.newPlainText(request.label, request.text)
        clip.description.extras = PersistableBundle().apply {
            request.extras.forEach { (key, value) -> putBoolean(key, value) }
        }
        clipboard.setPrimaryClip(clip)
        true
    }
}

/** `ClipDescription.EXTRA_IS_SENSITIVE`, spelled out so it also compiles for the older platforms that ignore it. */
internal const val IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
