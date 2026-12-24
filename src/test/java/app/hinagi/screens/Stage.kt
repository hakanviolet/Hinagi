/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.hinagi.sidebar.siteLabel
import app.hinagi.ui.Backdrop
import app.hinagi.ui.LocalLook
import app.hinagi.ui.LocalSiteIcon
import app.hinagi.ui.Look
import app.hinagi.ui.PageFrame
import app.hinagi.ui.HinagiTheme
import app.hinagi.ui.Sizes
import app.hinagi.ui.Type
import java.io.File

/** Shows [content] in front of a backdrop the size of the whole window, under a pretend status bar. */
internal fun ComposeContentTestRule.stage(look: Look, content: @Composable BoxScope.(Backdrop) -> Unit) {
    setContent {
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
                    Modifier.fillMaxSize().drawBehind {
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
}

/** Saves what is on screen, for people to look at. Does nothing more, so it never fails. */
internal fun ComposeContentTestRule.shoot(name: String, node: SemanticsNodeInteraction? = null) {
    val folder = System.getProperty("hinagi.screens") ?: return
    waitForIdle()
    val bitmap = (node ?: onRoot()).captureToImage().asAndroidBitmap()
    File(folder).mkdirs()
    File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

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
        Box(Modifier.size(20.dp, 10.dp).background(look.ink, RoundedCornerShape(3.dp)))
    }
    Box(
        Modifier.align(Alignment.BottomCenter)
            .padding(bottom = 6.dp)
            .size(120.dp, 4.dp)
            .background(look.ink.copy(alpha = 0.7f), CircleShape)
    )
}

/** A page of a pretend magazine, laid out as the browser does it. */
@Composable
internal fun PretendPage(backdrop: Backdrop, modifier: Modifier = Modifier, hasFrame: Boolean = true) {
    val isDark = LocalLook.current.isDark
    val ink = if (isDark) Color(0xFFE9E6E1) else Color(0xFF22201D)
    val serif = FontFamily.Serif
    Box(modifier) {
        Column(Modifier.fillMaxSize().background(if (isDark) Color(0xFF1B1A19) else Color(0xFFFDFCFA)).padding(20.dp)) {
            Text("KIYI", color = ink, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp))
            Spacer(Modifier.height(18.dp))
            Text(
                "Sabahın ilk vapuru hâlâ aynı saatte kalkıyor",
                color = ink,
                style = TextStyle(fontSize = 27.sp, lineHeight = 33.sp, fontFamily = serif, fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFF2B98A), Color(0xFFD77C67), Color(0xFF35506B))))
            )
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    Text(
                        "İskelede bekleyenlerin çoğu birbirini tanıyor. Çaycı, tezgâhını açmadan önce bardakları " +
                            "tek tek ışığa tutuyor; martılar da en az onun kadar dakik.",
                        color = ink.copy(alpha = 0.84f),
                        style = TextStyle(fontSize = 16.sp, lineHeight = 25.sp, fontFamily = serif),
                    )
                }
            }
        }
        if (hasFrame) AndroidView({ PageFrame(it) }, Modifier.fillMaxSize()) { it.show(backdrop) }
    }
}

@Composable
private fun PretendIcon(url: String, size: Dp) {
    val label = siteLabel(url)
    val hue = (label.hashCode() and 0xffff) % 360f
    Box(
        Modifier.size(size).background(Color.hsl(hue, 0.55f, 0.5f), RoundedCornerShape(size / 4)),
        contentAlignment = Alignment.Center,
    ) {
        val fontSize = with(LocalDensity.current) { (size * 0.58f).toSp() }
        Text(label.first().uppercase(), color = Color.White, style = TextStyle(fontSize = fontSize, fontWeight = FontWeight.Bold))
    }
}

internal val pageSpace = Modifier.padding(start = Sizes.pageMargin, end = Sizes.pageMargin, top = STATUS_BAR)
