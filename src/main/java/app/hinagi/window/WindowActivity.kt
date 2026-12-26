/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */
package app.hinagi.window

import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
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
        fun open(from: Context, start: Windows.Start) =
            from.startActivity(
                Intent(from, WindowActivity::class.java)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
                            Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                            Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
                    )
                    .putExtra(TAB, start.tabId)
                    .putExtra(SPACE, start.spaceId)
                    .putExtra(PRIVATE_BROWSING_MODE, start.isPrivate)
            )
    }
}

/** The window this context is in, null in custom tabs and outside of windows. */
val Context.browserWindow: BrowserWindow?
    get() {
        var context: Context? = this
        while (context is ContextWrapper && context !is HomeActivity) context = context.baseContext
        return (context as? HomeActivity)?.browserWindow
    }

/** Brings one of the app's own tasks before the others. */
fun Context.moveToFront(taskId: Int) {
    val tasks = getSystemService<ActivityManager>()?.appTasks.orEmpty()
    // A task that has been closed in the meantime cannot say who it is.
    tasks.firstOrNull { runCatching { it.taskInfo.id() }.getOrNull() == taskId }?.moveToFront()
}

@Suppress("DEPRECATION") private fun ActivityManager.RecentTaskInfo.id() = persistentId
