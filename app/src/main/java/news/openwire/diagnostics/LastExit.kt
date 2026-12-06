// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build

/**
 * Why Editrove last stopped, as Android itself recorded it.
 *
 * Android keeps a short history of how each app's processes ended, and for a crash or an ANR it
 * keeps the stack trace with it. Reading it needs no permission and no crash handler of our own,
 * it never leaves the phone, and it is the app's own record of itself — so it breaks neither the
 * no-tracking rule nor the no-server one. It is here so that a crash someone hits in the world
 * can be read off their phone and fixed, instead of guessed at.
 */
object LastExit {

    data class Report(val reason: String, val at: Long, val detail: String?, val trace: String?)

    /** The most recent crash or ANR, if the system still has one. Android 11 and later. */
    fun lastFailure(context: Context): Report? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
        val history = runCatching { am.getHistoricalProcessExitReasons(context.packageName, 0, 20) }.getOrNull().orEmpty()
        val bad = history.firstOrNull {
            it.reason == ApplicationExitInfo.REASON_CRASH ||
                it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                it.reason == ApplicationExitInfo.REASON_ANR
        } ?: return null
        val trace = runCatching {
            bad.traceInputStream?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        return Report(
            reason = when (bad.reason) {
                ApplicationExitInfo.REASON_ANR -> "ANR"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native crash"
                else -> "Crash"
            },
            at = bad.timestamp,
            detail = bad.description,
            trace = trace?.takeIf { it.isNotBlank() },
        )
    }

    /** The report as text to copy out: what it was, when, and the stack. */
    fun asText(context: Context, r: Report): String = buildString {
        val v = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        appendLine("Editrove $v · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
        appendLine("${r.reason} at ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date(r.at))}")
        r.detail?.let { appendLine(it) }
        r.trace?.let { appendLine(); append(it) }
    }
}
