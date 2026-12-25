/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewTreeObserver.OnPreDrawListener
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * Puts [content] over the whole window, even over the bars of the system.
 *
 * That takes the outermost view of the window, which newer versions of Android pass on when they create an activity
 * anew. The next one must not find anything there. Compose would leave its recomposer, stopped by then, and every view
 * of the next activity would try to use it. So this layer brings its own, and goes when its activity does.
 *
 * @param beforeDraw Runs before each frame of the window.
 */
internal fun ComponentActivity.addLayer(beforeDraw: () -> Unit, content: @Composable () -> Unit): ComposeView {
    val decor = window.decorView as ViewGroup
    val layer = ComposeView(this)
    layer.setParentCompositionContext(layer.createLifecycleAwareWindowRecomposer(lifecycle = lifecycle))
    layer.setContent(content)
    decor.addView(layer, MATCH_PARENT, MATCH_PARENT)
    val listener = OnPreDrawListener {
        beforeDraw()
        true
    }
    decor.viewTreeObserver.addOnPreDrawListener(listener)
    lifecycle.addObserver(
        object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                decor.viewTreeObserver.removeOnPreDrawListener(listener)
                decor.removeView(layer)
            }
        }
    )
    return layer
}
