/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.screens

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import app.hinagi.ui.Backdrop
import app.hinagi.ui.HinagiTheme
import app.hinagi.ui.LocalLook
import app.hinagi.ui.LocalSiteIcon
import app.hinagi.ui.Look
import app.hinagi.ui.Sizes
import app.hinagi.ui.Type
import java.io.File

/** Shows [content] on a pretend phone as large as the window. */
internal fun ComposeContentTestRule.stage(look: Look, content: @Composable BoxScope.(Backdrop) -> Unit) =
    setContent { Phone(look, Modifier.fillMaxSize(), content) }

/** The screen of a phone: [content] in front of a backdrop, under a pretend status bar. */
@Composable
internal fun Phone(look: Look, modifier: Modifier, content: @Composable BoxScope.(Backdrop) -> Unit) {
    HinagiTheme(look) {
        CompositionLocalProvider(LocalSiteIcon provides { url, size, _ -> PretendIcon(url, size) }) {
            val density = LocalDensity.current.density
            val backdrop = remember {
                Backdrop(density).apply {
                    show(look.field, look.tone)
                    edge = look.scheme.hairline
                }
            }
            Box(
                modifier.testTag(PHONE).clipToBounds().drawBehind {
                    backdrop.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                    drawIntoCanvas { backdrop.draw(it.nativeCanvas) }
                }
            ) {
                content(backdrop)
                StatusBar()
            }
        }
    }
}

/** Saves what is on screen, for people to look at. Does nothing more, so it never fails. */
internal fun ComposeContentTestRule.shoot(name: String, node: SemanticsNodeInteraction? = null) =
    save("$name.png", Bitmap.CompressFormat.PNG) { (node ?: onRoot()).captureToImage().asAndroidBitmap() }

/** Saves the phones on screen for the README, cut out along the round corners of their screens. */
internal fun ComposeContentTestRule.present(name: String) =
    save("$name.webp", Bitmap.CompressFormat.WEBP_LOSSY) {
        val screen = onRoot().captureToImage().asAndroidBitmap()
        val corner = with(density) { 28.dp.toPx() }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = BitmapShader(screen, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        createBitmap(screen.width, screen.height).applyCanvas {
            onAllNodesWithTag(PHONE).fetchSemanticsNodes().forEach {
                drawRoundRect(it.boundsInRoot.toAndroidRectF(), corner, corner, paint)
            }
        }
    }

private fun ComposeContentTestRule.save(file: String, format: Bitmap.CompressFormat, picture: () -> Bitmap) {
    val folder = System.getProperty("hinagi.screens") ?: return
    waitForIdle()
    File(folder).mkdirs()
    File(folder, file).outputStream().use { picture().compress(format, 82, it) }
}

private const val PHONE = "phone"
internal val STATUS_BAR = 28.dp
internal val GESTURE_BAR = 18.dp

@Composable
private fun BoxScope.StatusBar() {
    val look = LocalLook.current
    Row(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().height(STATUS_BAR).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("09:41", color = look.ink, style = Type.label)
        Spacer(Modifier.weight(1f))
        Canvas(Modifier.size(42.dp, 11.dp)) {
            val high = size.height
            drawArc(look.ink, 225f, 90f, useCenter = true, Offset(-high * 0.2f, 0f), Size(high * 2, high * 2))
            val battery = Offset(size.width - high * 1.7f, 0f)
            val corner = CornerRadius(high * 0.3f)
            drawRoundRect(look.ink.copy(alpha = 0.35f), battery, Size(high * 1.7f, high), corner)
            drawRoundRect(look.ink, battery, Size(high * 1.3f, high), corner)
        }
    }
    Box(
        Modifier.align(Alignment.BottomCenter)
            .padding(bottom = 6.dp)
            .size(120.dp, 4.dp)
            .background(look.ink.copy(alpha = 0.7f), CircleShape)
    )
}

internal val pageSpace = Modifier.padding(start = Sizes.pageMargin, end = Sizes.pageMargin, top = STATUS_BAR)
