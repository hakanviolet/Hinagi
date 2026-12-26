/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */
package app.hinagi.window

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import androidx.core.content.getSystemService
import org.mozilla.fenix.HomeActivity

/**
 * Every window after the first one.
 *
 * There can only be one [HomeActivity], because it is where Android takes everything that comes from other apps.
 */
class WindowActivity : HomeActivity() {
    val start
        get() =
            Windows.Start(
                tabId = intent.getStringExtra(TAB),
                spaceId = intent.getStringExtra(SPACE),
                isPrivate = intent.getBooleanExtra(PRIVATE_BROWSING_MODE, false),
            )

    companion object {
        private const val TAB = "app.hinagi.window.TAB"
        private const val SPACE = "app.hinagi.window.SPACE"

        /** Opens another window, next to this one if there is room. */
        fun open(from: Activity, start: Windows.Start) =
            from.startActivity(
                Intent(from, WindowActivity::class.java)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
                            Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                            Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
                    )
                    .putExtra(TAB, start.tabId)
                    .putExtra(SPACE, start.spaceId)
                    .putExtra(PRIVATE_BROWSING_MODE, start.isPrivate),
                from.placeForAnother()?.let { ActivityOptions.makeBasic().setLaunchBounds(it).toBundle() },
            )
    }
}

/** Where to put another window, null if it is not for the app to decide. */
private fun Activity.placeForAnother(): Rect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !isInMultiWindowMode) return null
    val step = (STEP * resources.displayMetrics.density).toInt()
    return placeNextTo(windowManager.currentWindowMetrics.bounds, windowManager.maximumWindowMetrics.bounds, step)
}

private const val STEP = 32

/**
 * A place for a window as large as the one at [bounds]: beside it if there is room, and otherwise over it, moved by
 * [step] so that both can be seen. Null in split screen, where a window fills the [screen] in one direction.
 */
internal fun placeNextTo(bounds: Rect, screen: Rect, step: Int): Rect? {
    if (bounds.width() >= screen.width() || bounds.height() >= screen.height()) return null
    fun at(left: Int, top: Int) = Rect(left, top, left + bounds.width(), top + bounds.height())
    return when {
        bounds.right + bounds.width() <= screen.right -> at(bounds.right, bounds.top)
        bounds.left - bounds.width() >= screen.left -> at(bounds.left - bounds.width(), bounds.top)
        else -> {
            val left = if (bounds.right + step <= screen.right) bounds.left + step else screen.left
            val top = if (bounds.bottom + step <= screen.bottom) bounds.top + step else bounds.top
            at(left, top)
        }
    }
}

/** The window this context is in, null in custom tabs and outside of windows. */
val Context.browserWindow: BrowserWindow?
    get() {
        var context: Context? = this
        while (context is ContextWrapper && context !is HomeActivity) context = context.baseContext
        return (context as? HomeActivity)?.browserWindow
    }

/**
 * Brings the window with this task before the others.
 *
 * The app's own list of tasks could do so without a permission, but takes the home screen along, which hides every other
 * window.
 */
fun Context.moveToFront(taskId: Int) {
    getSystemService<ActivityManager>()?.moveTaskToFront(taskId, 0)
}
