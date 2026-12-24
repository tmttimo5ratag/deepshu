package com.labteto.dshmobile.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import com.labteto.dshmobile.BuildConfig
import java.io.File

/**
 * Keep what this window shows out of screenshots, screen recordings, the recents thumbnail and
 * autofill, for as long as the calling composable is on screen.
 *
 * `FLAG_SECURE` goes on the window the caller is drawn in (a [DsFullScreenDialog] page is its own
 * window) and on the activity behind it, whose thumbnail the recents screen would otherwise show.
 * Each flag is taken off again only if this call put it there. The page's views are also excluded
 * from autofill, so a key typed there is never offered to an autofill service to remember.
 *
 * Debug builds only: the flag can be switched off for evidence screenshots by creating the file
 * `files/debug-allow-capture` in the app's own storage (`adb shell run-as <package> touch ...`).
 */
@Composable
fun SecureContent() {
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(view) {
        val windows = listOfNotNull(view.dsDialogWindow(), context.findActivity()?.window).distinct()
        val allowCapture = BuildConfig.DEBUG && File(context.filesDir, "debug-allow-capture").exists()
        val flagged = if (allowCapture) emptyList() else windows.filter { it.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE == 0 }
        flagged.forEach { it.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        val root = view.rootView
        val autofill = root.importantForAutofill
        root.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        onDispose {
            flagged.forEach { it.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            root.importantForAutofill = autofill
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The text toolbar for a secret field: paste and select-all stay, copy and cut are gone, so the
 * app never puts a key on the clipboard, where clipboard history and other apps could read it.
 *
 * This alone is not enough: it only removes the copy/cut callbacks from *the toolbar menu*. A
 * keyboard Ctrl+C never reaches the toolbar — the text field writes the selection straight to
 * [androidx.compose.ui.platform.LocalClipboard] — so a key field needs [NoCopyClipboard] as well.
 */
class NoCopyTextToolbar(private val delegate: TextToolbar) : TextToolbar {
    override val status: TextToolbarStatus get() = delegate.status

    override fun hide() = delegate.hide()

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) = delegate.showMenu(rect, null, onPasteRequested, null, onSelectAllRequested)
}

/**
 * The clipboard for a secret field: reads pass through, writes are dropped.
 *
 * Every copy path in a text field — the platform context menu, the legacy toolbar menu, the
 * Ctrl+C shortcut and `TextFieldSelectionState`'s own copy both funnel into
 * [androidx.compose.ui.platform.Clipboard.setClipEntry]. Guarding that one call closes all of
 * them at once, without disabling selection, so paste (a read) keeps working.
 */
class NoCopyClipboard(private val delegate: Clipboard) : Clipboard {
    override suspend fun getClipEntry(): ClipEntry? = delegate.getClipEntry()

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        // Dropped on purpose: a key must never reach clipboard history or another app.
    }

    override val nativeClipboard: android.content.ClipboardManager get() = delegate.nativeClipboard
}

/**
 * Put [content] behind a clipboard that refuses writes, for as long as it is on screen. Use
 * together with [NoCopyTextToolbar] to protect a field that holds a credential.
 */
@Composable
fun NoCopyClipboardProvider(content: @Composable () -> Unit) {
    val clipboard = LocalClipboard.current
    val safeClipboard = remember(clipboard) { NoCopyClipboard(clipboard) }
    CompositionLocalProvider(LocalClipboard provides safeClipboard, content = content)
}
