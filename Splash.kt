package com.rfm.stickermaker

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.pow
import kotlin.math.sin

private val LilitaFont = FontFamily(Font(R.font.lilita_one))
private val LETTER_COLORS = listOf(0xFF7C5CFF, 0xFFFF6A88, 0xFFF5A623, 0xFF2FCB8A, 0xFF3FA2FF, 0xFF7C5CFF, 0xFFFF6A88, 0xFF2FCB8A, 0xFFFFFFFF, 0xFFF5A623)
private val TILT = listOf(-6f, 5f, -4f, 6f, -5f, 4f, -6f, 5f, 0f, -5f)

private fun back(x: Float): Float { val c = 2.2f; return 1f + (c + 1f) * (x - 1f).pow(3) + c * (x - 1f).pow(2) }

/** Intro screen: the name "Stickers r" types out letter by letter. Tap to skip. */
@Composable
fun SplashScreen(onDone: () -> Unit) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        t.animateTo(4.2f, tween(4200, easing = LinearEasing))
        onDone()
    }
    val txt = "Stickers r"
    val time = t.value
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize()
            .background(Brush.radialGradient(listOf(Color.White, Color(0xFFF1ECFF), Color(0xFFE3DBFF))))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDone() },
            contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                txt.forEachIndexed { i, ch ->
                    val v = ((time - 0.5f - i * 0.2f) / 0.45f).coerceIn(0f, 1f)
                    val b = back(v)
                    val wobble = if (v >= 1f) sin(time * 2.2f + i) * TILT[i] * 0.4f else 0f
                    val s = if (ch == ' ') "\u00A0" else ch.toString()
                    Box(Modifier.graphicsLayer {
                        alpha = if (v > 0f) 1f else 0f
                        translationY = (1f - b) * -70.dp.toPx()
                        scaleX = 0.2f + 0.8f * b; scaleY = 0.2f + 0.8f * b
                        rotationZ = (1f - b) * TILT[i] * 4f + wobble
                    }) {
                        val base = TextStyle(fontFamily = LilitaFont, fontSize = 52.sp)
                        Text(s, Modifier.graphicsLayer { translationY = 6.dp.toPx() }, color = Color(0x553C1EA0), style = base.copy(drawStyle = Stroke(width = 22f, join = StrokeJoin.Round)))
                        Text(s, color = Color.White, style = base.copy(drawStyle = Stroke(width = 22f, join = StrokeJoin.Round)))
                        Text(s, color = Color(LETTER_COLORS[i]), style = base)
                    }
                }
                val end = 0.5f + txt.length * 0.2f + 0.5f
                val blink = (time * 3f).toInt() % 2 == 0
                if (time < end + 1.2f && blink) {
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.width(4.dp).height(46.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF7C5CFF)))
                }
            }
        }
    }
}
