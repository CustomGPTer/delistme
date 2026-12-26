// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.ui.opening

import android.graphics.Bitmap
import android.graphics.Paint
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.delay
import uk.jj.removal.R
import uk.jj.removal.ui.theme.Backdrop
import uk.jj.removal.ui.theme.Manrope
import uk.jj.removal.ui.theme.P
import uk.jj.removal.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

const val OPENING_MS = 2000f
private const val YOU = 4

// Invented names. Their address lines are drawn as plain bars, so nothing real is ever shown.
private val NAMES = listOf("A. Bennett", "R. Okafor", "L. Novak", "S. Walker", "", "M. Singh", "T. Hughes", "C. Moreau", "J. Fraser")

private fun ramp(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun out(f: Float) = 1f - (1f - f).pow(3)
private fun inOut(f: Float) = if (f < 0.5f) 4 * f * f * f else 1 - (-2 * f + 2).pow(3) / 2

/** Your name lifts off the list, breaks into light, and becomes the app's name. Tap to skip. */
@Composable
fun OpeningScreen(ready: Boolean, onFinished: () -> Unit) {
    val context = LocalContext.current
    val still = remember { runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
    val time = remember { Animatable(if (still) OPENING_MS else 0f) }
    var played by remember { mutableStateOf(false) }
    val done by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) { if (still) delay(600) else { time.animateTo(OPENING_MS, tween(OPENING_MS.toInt(), easing = LinearEasing)); delay(180) }; played = true }
    LaunchedEffect(played, ready) { if (played && ready) done() }
    val label = stringResource(R.string.opening_description, stringResource(R.string.app_name))
    Backdrop(Modifier.clickable(remember { MutableInteractionSource() }, null) { played = true }) { OpeningCanvas({ time.value }, Modifier.fillMaxSize().semantics { contentDescription = label }) }
}

private class Spark(val from: Offset, val to: Offset, val delay: Float, val swing: Float, val r: Float)
private class Scene(val size: Size, val rowW: Float, val rowH: Float, val gap: Float, val top: Float, val sparks: List<Spark>)

/** The drawing on its own, driven by [time] from 0 to [OPENING_MS]. */
@Composable
fun OpeningCanvas(time: () -> Float, modifier: Modifier = Modifier) {
    // One line each and no room to wrap, so these words stop growing at 1.3 times. The largest text sizes ran them off both sides.
    val d = LocalDensity.current; val fit = Density(d.density, minOf(d.fontScale, 1.3f)); val fonts = LocalFontFamilyResolver.current; val direction = LocalLayoutDirection.current
    val p = P; val context = LocalContext.current; val measurer = remember(fit, fonts, direction) { TextMeasurer(fonts, fit, direction, 64) }
    val name = stringResource(R.string.app_name); val tag = stringResource(R.string.tagline); val foot = stringResource(R.string.opening_footer); val you = stringResource(R.string.opening_you)
    val word = remember(name, measurer) { measurer.measure(name, TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 50.sp, letterSpacing = (-1.2).sp)) }
    val tagText = remember(tag, measurer) { measurer.measure(tag, TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)) }
    val footText = remember(foot, measurer) { measurer.measure(foot, TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 2.2.sp)) }
    val rows = remember(you, measurer) { NAMES.mapIndexed { i, n -> measurer.measure(if (i == YOU) you else n, TextStyle(fontFamily = Manrope, fontWeight = if (i == YOU) FontWeight.ExtraBold else FontWeight.SemiBold, fontSize = 15.sp)) } }
    val face = remember { ResourcesCompat.getFont(context, R.font.manrope_extrabold) }
    val holder = remember { arrayOfNulls<Scene>(1) }

    Canvas(modifier) {
        val t = time(); val w = size.width; val mid = size.height * 0.43f
        val wordPos = Offset((w - word.size.width) / 2f, mid - word.size.height / 2f)
        val scene = holder[0]?.takeIf { it.size == size } ?: run {
            val rw = min(w * 0.80f, 420.dp.toPx()); val rh = 46.dp.toPx(); val gap = 10.dp.toPx(); val top = mid - rh / 2 - YOU * (rh + gap)
            // Sample the letters themselves, so the sparks land exactly on the app's name whatever it is.
            val bmp = Bitmap.createBitmap(word.size.width.coerceAtLeast(1), word.size.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(bmp).drawText(name, 0f, word.firstBaseline, Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = with(fit) { 50.sp.toPx() }; letterSpacing = -1.2f / 50f; color = android.graphics.Color.WHITE })
            val rnd = Random(11); val pts = ArrayList<Offset>(); val step = (2.6f * density).toInt().coerceAtLeast(3)
            for (y in 0 until bmp.height step step) for (x in 0 until bmp.width step step) if (bmp.getPixel(x, y) ushr 24 > 120) pts += Offset(x.toFloat(), y.toFloat())
            bmp.recycle()
            val left = (w - rw) / 2f
            Scene(size, rw, rh, gap, top, pts.shuffled(rnd).take(900).map { Spark(Offset(left + rnd.nextFloat() * rw, mid - 16.dp.toPx() - rh / 2 + rnd.nextFloat() * rh), wordPos + it, rnd.nextFloat() * 260f, (rnd.nextFloat() - 0.5f) * 220.dp.toPx(), (0.9f + rnd.nextFloat() * 1.1f) * density) })
        }.also { holder[0] = it }

        val left = (w - scene.rowW) / 2f
        val leave = ramp(t, 640f, 1080f)
        val focus = out(ramp(t, 330f, 620f)); val lift = inOut(ramp(t, 540f, 900f)); val gone = ramp(t, 860f, 1080f)

        // Everyone else on the list
        NAMES.indices.filter { it != YOU }.forEach { i ->
            val a = out(ramp(t, i * 28f, 260f + i * 28f)) * (1f - inOut(leave)) * (1f - 0.17f * abs(i - YOU)).coerceAtLeast(0.2f) * (1f - 0.35f * focus)
            if (a > 0.01f) row(p, left, scene.top + i * (scene.rowH + scene.gap) + (1 - out(ramp(t, i * 28f, 300f + i * 28f))) * 26.dp.toPx() + leave * leave * (if (i < YOU) -30 else 30).dp.toPx(), scene, a, rows[i], 0f, i)
        }
        // You
        val a = out(ramp(t, YOU * 28f, 260f + YOU * 28f)) * (1f - gone)
        if (a > 0.01f) {
            val y = mid - scene.rowH / 2 - lift * 16.dp.toPx() + (1 - out(ramp(t, YOU * 28f, 300f + YOU * 28f))) * 26.dp.toPx()
            val c = Offset(w / 2, y + scene.rowH / 2)
            drawCircle(Brush.radialGradient(listOf(p.mint.copy(alpha = 0.34f * focus * a), Color.Transparent), c, scene.rowW * 0.62f), scene.rowW * 0.62f, c)
            row(p, left - lift * 7.dp.toPx(), y, scene, a, rows[YOU], focus, YOU, grow = lift * 7.dp.toPx())
        }
        // Light, travelling from your row to the app's name
        val settle = ramp(t, 1480f, 1700f)
        val glow = out(ramp(t, 1000f, 1500f)) * 0.30f
        if (glow > 0f) { val c = Offset(w / 2, mid); val r = scene.rowW * 0.75f; drawCircle(Brush.radialGradient(listOf(p.mint.copy(alpha = glow), Color.Transparent), c, r), r, c) }
        if (t > 850f && settle < 1f) scene.sparks.forEach { s ->
            val f = ramp(t, 850f + s.delay, 1330f + s.delay * 0.7f); if (f <= 0f) return@forEach
            val e = inOut(f); val bend = sin(e * PI.toFloat()) * s.swing
            drawCircle(lerp(p.mint, p.text, e * 0.6f), s.r * (1.25f - 0.25f * e), Offset(s.from.x + (s.to.x - s.from.x) * e, s.from.y + (s.to.y - s.from.y) * e + bend), alpha = (1f - settle) * min(1f, f * 6f))
        }
        val wordIn = ramp(t, 1440f, 1660f)
        if (wordIn > 0f) {
            drawText(word, p.text, wordPos, alpha = wordIn)
            val sweep = ramp(t, 1560f, 1980f)
            if (sweep in 0.01f..0.99f) { val x = w * (sweep * 1.4f - 0.2f); drawText(word, Brush.linearGradient(0f to Color.Transparent, 0.5f to p.mint, 1f to Color.Transparent, start = Offset(x - 60.dp.toPx() - wordPos.x, 0f), end = Offset(x + 60.dp.toPx() - wordPos.x, 30.dp.toPx())), wordPos) }
        }
        // The mark: the list, with your line gone
        val mark = ramp(t, 1380f, 1720f)
        if (mark > 0f) mark(p, Offset(w / 2, wordPos.y - 44.dp.toPx()), 74.dp.toPx(), mark)
        val tagIn = out(ramp(t, 1600f, 1880f))
        if (tagIn > 0f) drawText(tagText, p.muted, Offset((w - tagText.size.width) / 2f, wordPos.y + word.size.height + 8.dp.toPx() + (1 - tagIn) * 10.dp.toPx()), alpha = tagIn)
        val footIn = ramp(t, 1660f, 1960f)
        if (footIn > 0f) drawText(footText, p.faint, Offset((w - footText.size.width) / 2f, size.height - footText.size.height - 56.dp.toPx()), alpha = footIn)
    }
}

private fun DrawScope.row(p: Palette, x: Float, y: Float, s: Scene, a: Float, name: androidx.compose.ui.text.TextLayoutResult, hot: Float, i: Int, grow: Float = 0f) {
    val w = s.rowW + grow * 2; val h = s.rowH; val r = CornerRadius(15.dp.toPx()); val c = lerp(p.text, p.mint, hot)
    drawRoundRect(lerp(if (p.dark) Color.White else p.text, p.mint, hot), Offset(x, y), Size(w, h), r, alpha = a * (0.055f + 0.11f * hot))
    drawRoundRect(c, Offset(x, y), Size(w, h), r, style = Stroke(1.dp.toPx()), alpha = a * (0.13f + 0.5f * hot))
    val av = 13.dp.toPx(); val cx = x + 24.dp.toPx(); val cy = y + h / 2
    drawCircle(lerp(p.peri, p.mint, hot), av, Offset(cx, cy), alpha = a * (0.30f + 0.4f * hot))
    val tx = cx + av + 12.dp.toPx()
    drawText(name, c, Offset(tx, cy - name.size.height / 2f), alpha = a * (0.78f + 0.22f * hot))
    val bar = 6.dp.toPx(); val end = x + w - 16.dp.toPx(); val len = (78 + (i * 37) % 46).dp.toPx()
    drawRoundRect(c, Offset(end - len, cy - bar - 2.5f.dp.toPx()), Size(len, bar), CornerRadius(bar / 2), alpha = a * 0.24f)
    drawRoundRect(c, Offset(end - len * 0.62f, cy + 2.5f.dp.toPx()), Size(len * 0.62f, bar), CornerRadius(bar / 2), alpha = a * 0.15f)
}

/** Four lines of a list. The third has lifted away and is breaking into light. Also used in the app's header. */
fun DrawScope.mark(p: Palette, c: Offset, s: Float, f: Float = 1f) {
    val u = s / 60f; val h = 6.2f * u; val x0 = c.x - 25 * u; val y0 = c.y - 22 * u; val r = CornerRadius(h / 2)
    listOf(Triple(0f, 0f, 42f), Triple(0f, 12.4f, 27f), Triple(0f, 37.2f, 42f)).forEachIndexed { i, (x, y, w) -> val g = out(ramp(f, i * 0.12f, 0.6f + i * 0.12f)); drawRoundRect(p.text, Offset(x0 + x * u, y0 + y * u), Size(w * u * g, h), r, alpha = 0.42f * g) }
    val g = out(ramp(f, 0.3f, 0.9f))
    drawRoundRect(p.mint, Offset(x0 + 3 * u, y0 + 23.4f * u), Size(28 * u * g, h), r, alpha = g)
    listOf(floatArrayOf(36f, 24.4f, 2.6f, 1f), floatArrayOf(42f, 20.4f, 2.1f, .9f), floatArrayOf(40.6f, 27.6f, 1.7f, .75f), floatArrayOf(47.2f, 15.6f, 1.7f, .75f), floatArrayOf(47f, 22.8f, 1.35f, .6f), floatArrayOf(52.2f, 10.6f, 1.25f, .5f), floatArrayOf(53f, 17.6f, 1f, .42f)).forEachIndexed { i, d ->
        val k = out(ramp(f, 0.45f + i * 0.05f, 0.75f + i * 0.05f)); drawCircle(p.mint, d[2] * u * k, Offset(x0 + d[0] * u, y0 + d[1] * u), alpha = d[3] * k) }
}
