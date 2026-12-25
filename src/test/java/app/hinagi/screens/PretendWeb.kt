/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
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
import app.hinagi.ui.PageFrame
import mozilla.components.ui.icons.R as iconsR

/** A page of a magazine that does not exist. */
internal class Article(
    val magazine: String,
    val title: String,
    val paragraphs: List<String>,
    val picture: DrawScope.() -> Unit,
)

internal val ferry =
    Article(
        "COAST",
        "The first ferry still leaves at the same hour",
        listOf(
            "Most of the people waiting at the pier know each other. Before opening the stall, the tea seller holds " +
                "every glass up to the light; the gulls are at least as punctual.",
            "At ten past six the ropes come off. Nobody looks at a clock. The engine finds its note, and the town " +
                "behind it turns into a row of lights.",
            "On the way across, the captain names the houses that have changed colour since spring. There are fewer " +
                "every year.",
        ),
        DrawScope::ferryAtDawn,
    )

internal val pier =
    Article(
        "HARBOUR",
        "The old pier opens again",
        listOf(
            "For nine winters it stood behind a fence. Now it has new boards, the same railings and a bench that " +
                "faces the wrong way, towards the town.",
            "Whoever sits there in the evening sees the windows light up one by one.",
            "The hut at the far end sells soup and fishing line. It closes when the soup is gone, which is usually " +
                "before the fishing starts.",
            "The last boards came from a boat that no longer goes out. Under the bench, half of its name can still " +
                "be read.",
            "Open every day from sunrise until the lamp goes on.",
        ),
        DrawScope::pierByDay,
    )

/** [article], laid out as the browser does it. */
@Composable
internal fun PretendPage(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    article: Article = ferry,
    hasFrame: Boolean = true,
) {
    val isDark = LocalLook.current.isDark
    val ink = if (isDark) Color(0xFFE9E6E1) else Color(0xFF22201D)
    val serif = FontFamily.Serif
    Box(modifier.background(if (isDark) Color(0xFF1B1A19) else Color(0xFFFDFCFA))) {
        // It goes on below the edge of the screen.
        val space = Modifier.fillMaxHeight().widthIn(max = 680.dp).padding(start = 20.dp, end = 20.dp, top = 20.dp)
        Column(space.align(Alignment.TopCenter)) {
            Text(
                article.magazine,
                color = ink,
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                article.title,
                color = ink,
                style =
                    TextStyle(fontSize = 27.sp, lineHeight = 33.sp, fontFamily = serif, fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(16.dp))
            Canvas(Modifier.fillMaxWidth().aspectRatio(1.72f).clip(RoundedCornerShape(4.dp))) { article.picture(this) }
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                article.paragraphs.forEach {
                    Text(
                        it,
                        color = ink.copy(alpha = 0.84f),
                        style = TextStyle(fontSize = 16.sp, lineHeight = 25.sp, fontFamily = serif),
                    )
                }
            }
        }
        if (hasFrame) AndroidView({ PageFrame(it) }, Modifier.fillMaxSize()) { it.show(backdrop) }
    }
}

private fun DrawScope.ferryAtDawn() {
    val u = size.height
    val sea = u * 0.64f
    val sun = Offset(size.width * 0.72f, sea - u * 0.13f)
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFADDB0), Color(0xFFF3AA82), Color(0xFFDB7F8C)), endY = sea))
    drawCircle(Color(0x33FFF5DC), u * 0.27f, sun)
    drawCircle(Color(0xFFFFF5DC), u * 0.15f, sun)
    drawPath(
        Path().apply {
            moveTo(0f, sea)
            lineTo(0f, sea - u * 0.17f)
            cubicTo(u * 0.3f, sea - u * 0.27f, u * 0.5f, sea - u * 0.05f, u * 0.86f, sea - u * 0.09f)
            quadraticTo(u * 1.06f, sea - u * 0.09f, u * 1.24f, sea)
            close()
        },
        Color(0xFFC0708A),
    )
    drawRect(Brush.verticalGradient(listOf(Color(0xFFA5668B), Color(0xFF2D4469)), sea, u), Offset(0f, sea))
    repeat(6) {
        val y = sea + u * (0.035f + 0.055f * it)
        val half = u * (0.15f - 0.018f * it)
        val light = Color(0xFFFFE6BE).copy(alpha = 0.85f - 0.12f * it)
        drawLine(light, Offset(sun.x - half, y), Offset(sun.x + half, y), u * 0.014f, StrokeCap.Round)
    }
    translate(size.width * 0.14f, sea + u * 0.07f) {
        val ink = Color(0xFF2B2E4B)
        drawPath(
            Path().apply {
                moveTo(0f, -u * 0.09f)
                lineTo(u * 0.66f, -u * 0.09f)
                lineTo(u * 0.58f, 0f)
                lineTo(u * 0.07f, 0f)
                close()
            },
            ink,
        )
        drawRect(ink, Offset(u * 0.08f, -u * 0.155f), Size(u * 0.46f, u * 0.07f))
        drawRect(ink, Offset(u * 0.15f, -u * 0.215f), Size(u * 0.3f, u * 0.065f))
        drawRect(ink, Offset(u * 0.25f, -u * 0.29f), Size(u * 0.075f, u * 0.08f))
        drawRect(Color(0xFFE2694A), Offset(u * 0.25f, -u * 0.27f), Size(u * 0.075f, u * 0.025f))
        val lamp = Color(0xFFFFE0A8)
        repeat(9) { drawCircle(lamp, u * 0.011f, Offset(u * (0.12f + 0.0475f * it), -u * 0.122f)) }
        repeat(6) { drawCircle(lamp, u * 0.011f, Offset(u * (0.18f + 0.0475f * it), -u * 0.184f)) }
    }
    gull(Offset(size.width * 0.46f, u * 0.2f), u * 0.05f)
    gull(Offset(size.width * 0.54f, u * 0.13f), u * 0.035f)
    gull(Offset(size.width * 0.38f, u * 0.11f), u * 0.03f)
}

private fun DrawScope.gull(at: Offset, wing: Float) =
    drawPath(
        Path().apply {
            moveTo(at.x - wing, at.y)
            quadraticTo(at.x - wing * 0.5f, at.y - wing * 0.7f, at.x, at.y)
            quadraticTo(at.x + wing * 0.5f, at.y - wing * 0.7f, at.x + wing, at.y)
        },
        Color(0xFF5B3F5E),
        style = Stroke(wing * 0.16f, cap = StrokeCap.Round),
    )

private fun DrawScope.pierByDay() {
    val u = size.height
    val sea = u * 0.6f
    val deck = sea - u * 0.05f
    val end = size.width * 0.72f
    val wood = Color(0xFF7D4E3C)
    drawRect(Brush.verticalGradient(listOf(Color(0xFFB5DDE4), Color(0xFFF4F0DC)), endY = sea))
    drawRect(Brush.verticalGradient(listOf(Color(0xFF78C2BA), Color(0xFF26748A)), sea, u), Offset(0f, sea))
    // A boat far out
    translate(size.width * 0.86f, sea) {
        drawPath(
            Path().apply {
                moveTo(0f, -u * 0.2f)
                lineTo(u * 0.1f, -u * 0.035f)
                lineTo(0f, -u * 0.035f)
                close()
            },
            Color(0xFFFFFBF0),
        )
        drawLine(wood, Offset(-u * 0.06f, -u * 0.012f), Offset(u * 0.09f, -u * 0.012f), u * 0.025f, StrokeCap.Round)
    }
    for (x in generateSequence(u * 0.08f) { it + u * 0.2f }.takeWhile { it < end }) {
        drawRect(Color(0xFF5F392D), Offset(x, deck), Size(u * 0.026f, u * 0.3f))
        drawLine(wood, Offset(x + u * 0.013f, deck), Offset(x + u * 0.013f, deck - u * 0.1f), u * 0.012f)
    }
    drawLine(wood, Offset(0f, deck - u * 0.1f), Offset(end, deck - u * 0.1f), u * 0.012f)
    drawRect(wood, Offset(0f, deck), Size(end, u * 0.04f))
    translate(end - u * 0.5f, deck) {
        drawRect(Color(0xFFFFF9EC), Offset(0f, -u * 0.22f), Size(u * 0.36f, u * 0.22f))
        drawRect(Color(0xFF2F7F90), Offset(u * 0.05f, -u * 0.16f), Size(u * 0.08f, u * 0.16f))
        drawRect(Color(0xFFF1C56B), Offset(u * 0.19f, -u * 0.16f), Size(u * 0.12f, u * 0.075f))
        drawPath(
            Path().apply {
                moveTo(-u * 0.04f, -u * 0.21f)
                lineTo(u * 0.18f, -u * 0.36f)
                lineTo(u * 0.4f, -u * 0.21f)
                close()
            },
            Color(0xFFDB6A4E),
        )
    }
    listOf(0.12f to 0.78f, 0.4f to 0.9f, 0.68f to 0.76f, 0.88f to 0.88f).forEach { (x, y) ->
        val start = Offset(size.width * x, u * y)
        drawLine(Color(0x66FFFFFF), start, start + Offset(u * 0.13f, 0f), u * 0.012f, StrokeCap.Round)
    }
}

private class Mark(val color: Color, @get:DrawableRes val sign: Int)

private val marks =
    mapOf(
        "music" to Mark(Color(0xFFD2435F), iconsR.drawable.mozac_ic_audio_wave_24),
        "photos" to Mark(Color(0xFF2B8C80), iconsR.drawable.mozac_ic_image_24),
        "notes" to Mark(Color(0xFFDD931A), iconsR.drawable.mozac_ic_edit_24),
        "map" to Mark(Color(0xFF3A6CD2), iconsR.drawable.mozac_ic_location_24),
        "weather" to Mark(Color(0xFF3D97D6), iconsR.drawable.mozac_ic_sun_fill_24),
        "radio" to Mark(Color(0xFF6A49B6), iconsR.drawable.mozac_ic_microphone_24),
    )

/** The icon of a site that does not exist: a sign, or else its first letter. */
@Composable
internal fun PretendIcon(url: String, size: Dp) {
    val label = siteLabel(url)
    val mark = marks[label.substringBefore('.')]
    val color = mark?.color ?: Color.hsl((label.hashCode() and 0xffff) % 360f, 0.5f, 0.42f)
    Box(Modifier.size(size).background(color, RoundedCornerShape(size / 4)), contentAlignment = Alignment.Center) {
        if (mark != null) {
            Icon(painterResource(mark.sign), contentDescription = null, Modifier.size(size * 0.7f), tint = Color.White)
        } else {
            val fontSize = with(LocalDensity.current) { (size * 0.58f).toSp() }
            Text(
                label.first().uppercase(),
                color = Color.White,
                style = TextStyle(fontSize = fontSize, fontWeight = FontWeight.Bold),
            )
        }
    }
}
