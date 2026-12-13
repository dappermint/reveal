package com.hilight.studio

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

enum class DeviceProfile(
    val label: String,
    @StringRes val labelRes: Int? = null,
    val hasHiLight: Boolean = true,
) {
    PRO_XL("Pixel 11 Pro XL"),
    PRO("Pixel 11 Pro"),
    FOLD("Pixel 11 Pro Fold"),
    BASE("Pixel 11", hasHiLight = false),
    GENERIC("this device", labelRes = R.string.device_generic);

    companion object {
        fun detect(model: String = Build.MODEL): DeviceProfile =
            entries.firstOrNull { it != GENERIC && it.label.equals(model.trim(), ignoreCase = true) } ?: GENERIC
    }
}

@Composable
fun rememberDeviceProfile(): DeviceProfile = remember { DeviceProfile.detect() }

private data class FinishColors(val top: Color, val bottom: Color, val rim: Color)

private val PixelFinish.colors: FinishColors get() = when (this) {
    PixelFinish.CANYON -> FinishColors(Color(0xFFFFBBAA), Color(0xFFFBA997), Color(0xFFF6DAC2))
    PixelFinish.OLIVE -> FinishColors(Color(0xFFACAF97), Color(0xFF9DA188), Color(0xFFE3DBC8))
    PixelFinish.FOG -> FinishColors(Color(0xFFE1E9E3), Color(0xFFDBE4DE), Color(0xFFE5E5E5))
    PixelFinish.OBSIDIAN -> FinishColors(Color(0xFF4D5250), Color(0xFF434846), Color(0xFF8F9191))
}

private val PixelFinish.label get() = when (this) {
    PixelFinish.CANYON -> "Canyon"
    PixelFinish.OLIVE -> "Olive"
    PixelFinish.FOG -> "Fog"
    PixelFinish.OBSIDIAN -> "Obsidian"
}

@Composable
private fun FinishDot(finish: PixelFinish) {
    Canvas(Modifier.size(18.dp)) {
        drawCircle(finish.colors.top)
        drawCircle(Color.Black.copy(alpha = .18f), style = Stroke(1.dp.toPx()))
    }
}

@Composable
private fun FinishPicker(
    profile: DeviceProfile,
    detected: PixelFinish?,
    selected: PixelFinish?,
    onChange: (PixelFinish?) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val finish = selected ?: detected
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.preview_choose_finish)) { open = true },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(profile.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            finish?.let { FinishDot(it) }
            Text(finish?.label ?: stringResource(R.string.preview_colour),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.preview_choose_finish)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                Text(
                    if (detected == null) stringResource(R.string.preview_finish_unknown)
                    else stringResource(R.string.preview_finish_detected, detected.label)
                )
                (listOf(null) + PixelFinish.entries).forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .selectable(selected = option == selected, role = Role.RadioButton) {
                                onChange(option)
                                open = false
                            },
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Text(option?.label ?: stringResource(R.string.preview_match_phone), Modifier.weight(1f))
                        option?.let { FinishDot(it) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { open = false }) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
fun DeviceHero(
    pattern: Pattern,
    cfg: Ambient,
    active: Boolean,
    profile: DeviceProfile,
    detected: PixelFinish?,
) {
    val supportsFinish = profile == DeviceProfile.PRO_XL || profile == DeviceProfile.PRO
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("reveal_preview", Context.MODE_PRIVATE) }
    fun storedFinish(key: String): PixelFinish? {
        val stored = prefs.getString(key, null)
        return PixelFinish.entries.firstOrNull { it.name == stored }
    }
    val detectedKey = "detected_" + profile.name
    var selected by remember(prefs, profile) { mutableStateOf(storedFinish(profile.name)) }
    var previous by remember(prefs, profile) { mutableStateOf(storedFinish(detectedKey)) }
    // Keep the last local match while the helper is offline, independently of a manual choice.
    LaunchedEffect(profile, detected) {
        if (supportsFinish && detected != null && detected != previous) {
            previous = detected
            prefs.edit { putString(detectedKey, detected.name) }
        }
    }
    val automatic = detected ?: previous
    if (supportsFinish) {
        FinishPicker(profile, automatic, selected) {
            selected = it
            prefs.edit { putString(profile.name, selected?.name) }
        }
    }
    val finish = if (supportsFinish) selected ?: automatic else null
    val palette = (finish ?: PixelFinish.OBSIDIAN).colors
    val modelName = profile.labelRes?.let { stringResource(it) } ?: profile.label
    val doing = when {
        !profile.hasHiLight -> stringResource(R.string.hero_no_array)
        !active -> stringResource(R.string.hero_array_off)
        else -> stringResource(R.string.hero_showing, stringResource(pattern.labelRes))
    }
    val description = stringResource(R.string.hero_description, modelName, doing)
    val stage = MaterialTheme.colorScheme.surfaceContainerHigh
    val wash = MaterialTheme.colorScheme.secondaryContainer
    val line = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = .55f)
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .semantics { contentDescription = description },
    ) {
        val geometry = Modifier.fillMaxWidth().height((maxWidth * .69f).coerceAtMost(264.dp))
        Canvas(geometry.graphicsLayer().background(Brush.verticalGradient(listOf(wash, stage)))) {
            val layout = phonePreview(size, profile)
            val (left, top) = layout.body.topLeft
            val w = layout.body.width
            drawPhone(layout.body, palette)
            if (profile == DeviceProfile.FOLD) drawFoldBlock(left, top, w, palette)
            else drawCameraBar(left, top, w, palette, profile)
            if (profile.hasHiLight) drawDetail(layout, line, palette)
        }
        if (active && profile.hasHiLight) {
            val frame = rememberLedFrame(pattern, cfg)
            Canvas(geometry) {
                val layout = phonePreview(size, profile)
                drawHiLightDisc(frame, layout.flash, layout.body.width * profile.flash.radius)
                drawSegments(layout, frame)
            }
        }
    }
}

internal data class PhonePreview(
    val body: Rect,
    val flash: Offset,
    val detail: Offset,
    val radius: Float,
)

internal fun phonePreview(size: Size, profile: DeviceProfile): PhonePreview {
    val aspect = if (profile == DeviceProfile.FOLD) 2.05f else 2.12f
    // Fit the complete back and the optional enlarged light diagram, including margins.
    val span = if (profile.hasHiLight) 2.75f else 1f
    val w = minOf(size.width / (span + .44f), size.height / (aspect + .36f))
    val x = (size.width - span * w) / 2
    val y = (size.height - w * aspect) / 2
    return PhonePreview(
        Rect(Offset(x, y), Size(w, w * aspect)),
        Offset(x + w * profile.flash.x, y + w * profile.flash.y),
        Offset(x + w * 2.125f, size.height / 2),
        w * .625f,
    )
}

// The phone shows the blended light. The larger diagram shows each channel separately.
private fun DrawScope.drawDetail(layout: PhonePreview, line: Color, colors: FinishColors) {
    val c = layout.detail
    val r = layout.radius
    val mark = r * .145f
    val start = layout.flash + Offset(mark, 0f)
    val end = c - Offset(r * .795f, r * .595f)
    val bend = Offset(maxOf(start.x, end.x - (end.y - start.y)), start.y)
    drawPath(Path().apply {
        moveTo(start.x, start.y)
        lineTo(bend.x, bend.y)
        lineTo(end.x, end.y)
    }, line, style = Stroke(r * .022f, join = StrokeJoin.Round))
    drawCircle(Color.White, mark, layout.flash, style = Stroke(r * .023f))
    drawCircle(Brush.linearGradient(listOf(colors.rim, Color.White, colors.bottom),
        c - Offset(r, r), c + Offset(r, r)), r, c)
    drawCircle(Color(0xFF141418), r * .95f, c)
    drawSegments(layout)
    drawFlash(c, r * .425f)
}

private fun DrawScope.drawSegments(layout: PhonePreview, frame: IntArray? = null) {
    val r = layout.radius
    val radius = .707f * r
    val origin = layout.detail - Offset(radius, radius)
    val bounds = Size(radius * 2, radius * 2)
    repeat(LED_COUNT) { index ->
        val argb = frame?.getOrNull(index) ?: 0
        if (frame != null && (argb and 0xffffff) == 0) return@repeat
        val color = if (frame == null) Color(0xFF47484E) else Color(argb or 0xFF000000.toInt())
        drawArc(color, -102f + index * 45f, 24f, false, origin, bounds,
            style = Stroke(r * .177f, cap = StrokeCap.Round))
    }
}

// Dimensions in body widths, measured from the straight-on Google Store product renders.
// Pixel 11 Pro XL spans x=166..346, starts at y=65 and has a 15 px diffuser at (311,126).
internal data class Flash(val x: Float, val y: Float, val radius: Float)
internal val DeviceProfile.flash: Flash get() = when (this) {
    DeviceProfile.FOLD -> Flash(.19f, .19f, .041f)
    DeviceProfile.PRO -> Flash(.798f, .355f, .044f)
    DeviceProfile.BASE -> Flash(.798f, .347f, .044f)
    else -> Flash(.806f, .339f, .042f)
}

private fun DrawScope.drawPhone(body: Rect, colors: FinishColors) {
    val (x, y) = body.topLeft
    val w = body.width
    val corner = w * .16f
    val edge = w * .007f
    val inset = w * .018f
    val seam = lerp(colors.bottom, Color.Black, .2f)
    drawRoundRect(seam, Offset(x - edge, y + w * .61f), Size(edge * 2, w * .15f), CornerRadius(edge))
    drawRoundRect(seam, Offset(x - edge, y + w * .85f), Size(edge * 2, w * .28f), CornerRadius(edge))
    drawRoundRect(Color.Black.copy(alpha = .62f), body.topLeft, body.size, CornerRadius(corner))
    val rim = body.deflate(edge)
    drawRoundRect(
        Brush.horizontalGradient(listOf(colors.rim, Color.White, colors.rim, colors.rim, Color.White, colors.rim),
            startX = x, endX = x + w),
        rim.topLeft, rim.size, CornerRadius(corner - edge),
    )
    drawRect(seam, Offset(x + w * .38f, y), Size(w * .015f, inset))
    for (band in listOf(.325f, 1.78f)) {
        drawRect(seam, Offset(x, y + w * band), Size(w, w * .015f))
    }
    val glass = body.deflate(inset)
    drawRoundRect(
        Brush.verticalGradient(listOf(colors.top, colors.bottom, lerp(colors.bottom, Color.Black, .24f)),
            startY = y, endY = body.bottom),
        glass.topLeft, glass.size, CornerRadius(corner - inset),
    )
    val mark = colors.rim.copy(alpha = .85f)
    val radius = w * .077f
    val bar = w * .032f
    drawArc(mark, 0f, 314f, false, body.center - Offset(radius, radius),
        Size(radius * 2, radius * 2), style = Stroke(bar))
    drawLine(mark, body.center, body.center + Offset(radius + bar / 2, 0f), strokeWidth = bar)
}

private fun DrawScope.drawCameraBar(x: Float, y: Float, w: Float, colors: FinishColors, profile: DeviceProfile) {
    val flash = profile.flash
    val cy = y + w * flash.y
    val r = w * when (profile) {
        DeviceProfile.PRO -> .17f
        DeviceProfile.BASE -> .166f
        else -> .159f
    }
    val l = x + w * .046f
    val width = w * .908f
    val edge = w * .011f
    drawCameraShadow(l, cy - r, width, 2 * r, r)
    drawRoundRect(
        Brush.verticalGradient(listOf(colors.rim, lerp(colors.rim, Color.White, .28f),
            lerp(colors.rim, Color.Black, .22f), colors.rim), cy - r, cy + r),
        Offset(l, cy - r), Size(width, r * 2), CornerRadius(r),
    )
    drawRoundRect(Color(0xFF050505), Offset(l + edge, cy - r + edge),
        Size(width - 2 * edge, (r - edge) * 2), CornerRadius(r - edge))
    drawLens(Offset(x + .20f * w, cy), .052f * w)
    drawLens(Offset(x + .405f * w, cy), (if (profile == DeviceProfile.BASE) .054f else .081f) * w)
    drawLens(Offset(x + .60f * w, cy), .058f * w)
    drawCircle(Color(0xFF101010), .012f * w, Offset(x + w * .715f, cy))
    drawCircle(Color(0xFF0B0B0B), .01f * w, Offset(x + w * .73f, cy - r * .6f))
    drawFlash(Offset(x + w * flash.x, cy), w * flash.radius)
}

private fun DrawScope.drawCameraShadow(x: Float, y: Float, w: Float, h: Float, corner: Float) {
    repeat(7) { i ->
        val spread = h * .012f * i
        drawRoundRect(Color.Black.copy(alpha = .045f),
            Offset(x - spread, y + .065f * h - spread), Size(w + 2 * spread, h + 2 * spread),
            CornerRadius(corner + spread))
    }
}

/** Closed Pro Fold. Two stacked windows with the diffuser in the upper left. */
private fun DrawScope.drawFoldBlock(x: Float, y: Float, w: Float, colors: FinishColors) {
    val l = x + w * .055f
    val t = y + w * .055f
    drawCameraShadow(l, t, w * .56f, w * .49f, w * .14f)
    drawRoundRect(colors.bottom, Offset(l, t), Size(w * .56f, w * .49f), CornerRadius(w * .14f))
    for (cy in listOf(.19f, .42f)) {
        drawRoundRect(Color(0xFF040404), Offset(x + w * .08f, y + w * (cy - .105f)),
            Size(w * .51f, w * .21f), CornerRadius(w * .105f))
    }
    drawLens(Offset(x + .48f * w, y + .19f * w), .048f * w)
    drawLens(Offset(x + .19f * w, y + .42f * w), .062f * w)
    drawLens(Offset(x + .38f * w, y + .42f * w), .046f * w)
    val flash = DeviceProfile.FOLD.flash
    drawFlash(Offset(x + w * flash.x, y + w * flash.y), w * flash.radius)
}

private fun DrawScope.drawLens(center: Offset, r: Float) {
    drawCircle(Brush.linearGradient(listOf(Color(0xFF070707), Color(0xFF151515)),
        center - Offset(r, r), center + Offset(r, r)), r, center)
    drawCircle(Color(0xFF040406), r * .84f, center)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF19203D), Color(0xFF090C18), Color(0xFF030304)),
        center + Offset(-r * .14f, r * .11f), r * .78f), r * .77f, center)
    drawCircle(Color(0xFF372855).copy(alpha = .62f), r * .23f, center + Offset(r * .19f, -r * .2f))
    drawCircle(Color(0xFF293870).copy(alpha = .47f), r * .14f, center - Offset(r * .2f, r * .14f))
}

private fun DrawScope.drawFlash(center: Offset, radius: Float) {
    drawCircle(Brush.linearGradient(listOf(Color(0xFFF3F2F0), Color(0xFFCACACA)),
        center - Offset(radius, radius), center + Offset(radius, radius)), radius, center)
}

// The eight colours mix behind the single white flash diffuser.
private fun DrawScope.drawHiLightDisc(colors: IntArray, center: Offset, radius: Float) {
    if (colors.isEmpty()) return
    val n = colors.size
    var red = 0f
    var green = 0f
    var blue = 0f
    for (argb in colors) {
        val color = Color(argb)
        red += color.red
        green += color.green
        blue += color.blue
    }
    val peak = maxOf(red, green, blue)
    if (peak < .01f) return
    val tint = Color(red / peak, green / peak, blue / peak)
    val glow = (peak / n).coerceIn(0f, 1f)
    drawCircle(
        Brush.radialGradient(listOf(tint.copy(alpha = glow * .8f), tint.copy(alpha = 0f)), center, radius * 2f),
        radius * 2f, center,
    )
    clipPath(Path().apply { addOval(Rect(center = center, radius = radius)) }) {
        drawCircle(tint.copy(alpha = .9f * glow), radius, center)
        colors.forEachIndexed { i, argb ->
            val color = Color(argb)
            val level = maxOf(color.red, color.green, color.blue)
            if (level < .01f) return@forEachIndexed
            val angle = (i.toFloat() / n - .25f) * 2 * Math.PI.toFloat()
            val pos = center + Offset(cos(angle), sin(angle)) * (radius * .59f)
            drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = level), color.copy(alpha = 0f)), pos, radius),
                radius, pos,
            )
        }
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = .26f * glow), Color.Transparent), center, radius),
            radius, center,
        )
    }
}

@Composable
fun rememberLedFrame(pattern: Pattern, cfg: Ambient, active: Boolean = true): IntArray {
    val owner = LocalLifecycleOwner.current
    val dark = remember { IntArray(LED_COUNT) { 0xFF000000.toInt() } }
    if (!active || pattern == Pattern.OFF) return dark
    val frame by produceState(dark, pattern, cfg, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (!ValueAnimator.areAnimatorsEnabled() || pattern in listOf(Pattern.SOLID, Pattern.CUSTOM, Pattern.GRADIENT)) {
                value = Renderer.frame(pattern, cfg.speedMs / 20L, cfg)
                return@repeatOnLifecycle
            }
            val start = SystemClock.elapsedRealtime()
            while (true) {
                value = Renderer.frame(pattern, SystemClock.elapsedRealtime() - start, cfg)
                delay(33)
            }
        }
    }
    return frame
}

/** Compact strip used on rule cards: an abstraction of the array, one dot per addressable LED. */
@Composable
fun LedStrip(
    pattern: Pattern,
    cfg: Ambient,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    heightDp: Int = 40,
) {
    val frame = rememberLedFrame(pattern, cfg, active)
    val patternName = stringResource(pattern.labelRes)
    val label = if (active) stringResource(R.string.hero_strip_preview, patternName)
    else stringResource(R.string.hero_strip_off, patternName)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .semantics { contentDescription = label },
    ) {
        val n = frame.size
        val gap = size.width / (n * 3.2f)
        val d = (size.width - gap * (n - 1)) / n
        val r = minOf(d, size.height) / 2.6f
        for (i in 0 until n) {
            val c = Color(frame[i])
            val cx = i * (d + gap) + d / 2f
            val cyc = size.height / 2f
            val lum = (c.red + c.green + c.blue) / 3f
            if (lum > 0.02f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(c.copy(alpha = 0.45f * lum), Color.Transparent),
                        center = Offset(cx, cyc),
                        radius = r * 3.4f,
                    ),
                    radius = r * 3.4f,
                    center = Offset(cx, cyc),
                )
            }
            drawCircle(Color.Black.copy(alpha = 0.14f), radius = r * 1.2f, center = Offset(cx, cyc))
            drawCircle(c, radius = r, center = Offset(cx, cyc))
        }
    }
}
