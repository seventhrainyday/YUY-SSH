package com.yuy.ssh.ui.glass

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yuy.ssh.ui.theme.AppThemeSpec
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Glass material system (5B): reusable tokens + components, so pages never hand-roll alpha. */
val LocalGlassEnabled = compositionLocalOf { false }
val LocalGlassDim = compositionLocalOf { false } // "降低透明度": more opaque, less see-through
val LocalDarkScheme = compositionLocalOf { true }
val LocalAppTheme = compositionLocalOf<AppThemeSpec?> { null }
val LocalHazeState = compositionLocalOf<HazeState?> { null }
val LocalWallpaperUri = compositionLocalOf<String?> { null }

object Glass {
    /** Squircle-ish glass corner radius. */
    val corner: Dp = 26.dp
    val pill: Shape = RoundedCornerShape(percent = 50)

    /** Card/surface tint: translucent white on light, translucent dark on dark. */
    fun surfaceTint(dark: Boolean, dim: Boolean): Color = when {
        dark && !dim -> Color.White.copy(alpha = 0.075f)
        dark && dim -> Color.White.copy(alpha = 0.17f)
        // 1.7.5: light-theme cards were near-opaque white ("白得发飘") → drop opacity
        !dark && !dim -> Color.White.copy(alpha = 0.42f)
        else -> Color.White.copy(alpha = 0.68f)
    }

    fun borderBrush(dark: Boolean): Brush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (dark) 0.52f else 0.95f),
            Color.White.copy(alpha = 0.04f),
            Color.White.copy(alpha = if (dark) 0.22f else 0.45f),
        ),
    )

    fun highlight(dark: Boolean): Brush = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (dark) 0.22f else 0.65f), Color.Transparent),
    )

    /**
     * Shadow tokens (1.8.2). Light theme is near-flat: separation comes from the 1dp primary border
     * and the background gradient, not from a projection — alpha ~1/3 of the old value, smaller
     * blur, ambient ≈ 0 so only the directional (spot) shadow beneath the card remains.
     * Dark theme keeps the previous soft shadow. Glass off → the lightest single hairline shadow.
     */
    data class ShadowToken(val elevation: Dp, val ambient: Float, val spot: Float)

    val shadowCardDark = ShadowToken(8.dp, 0.16f, 0.22f)
    val shadowBarDark = ShadowToken(12.dp, 0.18f, 0.24f)
    val shadowBadgeDark = ShadowToken(4.dp, 0.10f, 0.14f)
    val shadowCardLight = ShadowToken(2.5.dp, 0.05f, 0.075f)
    val shadowBarLight = ShadowToken(3.dp, 0.055f, 0.08f)
    val shadowBadgeLight = ShadowToken(1.5.dp, 0.03f, 0.045f)
    val shadowOff = ShadowToken(1.dp, 0.02f, 0.035f)

    /** Shared shadow for every framed surface: terminal panel, host/settings cards, bars, FAB, badges. */
    @Composable
    fun shadowFor(shape: Shape, kind: ShadowKind = ShadowKind.Card): Modifier {
        val dark = LocalDarkScheme.current
        val enabled = LocalGlassEnabled.current
        val t = when {
            dark -> when (kind) {
                ShadowKind.Card -> shadowCardDark
                ShadowKind.Bar -> shadowBarDark
                ShadowKind.Badge -> shadowBadgeDark
            }
            !enabled -> shadowOff
            else -> when (kind) {
                ShadowKind.Card -> shadowCardLight
                ShadowKind.Bar -> shadowBarLight
                ShadowKind.Badge -> shadowBadgeLight
            }
        }
        return Modifier.shadow(
            elevation = t.elevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = t.ambient),
            spotColor = Color.Black.copy(alpha = t.spot),
        )
    }
}

enum class ShadowKind { Card, Bar, Badge }

/** Wallpaper: mesh-like gradient + soft light blobs (+ optional user image, auto-dimmed). */
@Composable
fun GlassBackground(
    spec: AppThemeSpec,
    imageUri: String?,
    modifier: Modifier = Modifier,
) {
    val haze = LocalHazeState.current
    val dark = LocalDarkScheme.current
    val enabled = LocalGlassEnabled.current
    val ctx = LocalContext.current
    val base = MaterialTheme.colorScheme.background

    val bitmap by produceState<ImageBitmap?>(initialValue = null, imageUri) {
        value = if (imageUri.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            runCatching {
                ctx.contentResolver.openInputStream(Uri.parse(imageUri))?.use { input ->
                    BitmapFactory.decodeStream(input)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }

    Box(
        modifier
            .then(if (haze != null && enabled) Modifier.hazeSource(haze) else Modifier)
            .background(base),
    ) {
        val stops = if (dark) spec.wallpaper else spec.wallpaperLight
        if (enabled && stops.isNotEmpty()) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(stops),
                )
            )
            // soft light blobs
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = if (dark) 0.14f else 0.45f), Color.Transparent),
                        center = Offset(w * 0.2f, h * 0.16f),
                        radius = w * 0.55f,
                    ),
                    radius = w * 0.55f,
                    center = Offset(w * 0.2f, h * 0.16f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(stops.last().copy(alpha = 0.55f), Color.Transparent),
                        center = Offset(w * 0.85f, h * 0.8f),
                        radius = w * 0.6f,
                    ),
                    radius = w * 0.6f,
                    center = Offset(w * 0.85f, h * 0.8f),
                )
                if (dark) {
                    // deep glow blobs: teal (left) + blue-purple (right) for depth
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF2FE3B8).copy(alpha = 0.20f), Color.Transparent),
                            center = Offset(w * 0.12f, h * 0.62f),
                            radius = w * 0.62f,
                        ),
                        radius = w * 0.62f,
                        center = Offset(w * 0.12f, h * 0.62f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF6C5CE7).copy(alpha = 0.30f), Color.Transparent),
                            center = Offset(w * 0.9f, h * 0.3f),
                            radius = w * 0.7f,
                        ),
                        radius = w * 0.7f,
                        center = Offset(w * 0.9f, h * 0.3f),
                    )
                }
            }
        }
        if (enabled && bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // auto dim (dark themes) / lighten (light themes) so foreground stays readable
            Box(
                Modifier.fillMaxSize().background(
                    if (dark) Color.Black.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.42f)
                )
            )
        }
    }
}

/** Glass card: translucent tint + 1dp gradient border + inner top highlight + soft shadow. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Glass.corner),
    content: @Composable BoxScope.() -> Unit,
) {
    val enabled = LocalGlassEnabled.current
    val dim = LocalGlassDim.current
    val dark = LocalDarkScheme.current
    val cs = MaterialTheme.colorScheme

    if (!enabled) {
        Box(modifier.then(Glass.shadowFor(shape)).clip(shape).background(cs.surface), content = content)
        return
    }
    Box(
        modifier
            .then(Glass.shadowFor(shape))
            .clip(shape)
            .background(Glass.surfaceTint(dark, dim))
            .border(1.dp, Glass.borderBrush(dark), shape)
            .then(if (!dark) Modifier.border(1.dp, cs.primary.copy(alpha = 0.22f), shape) else Modifier),
    ) {
        Box(
            Modifier.fillMaxWidth().height(1.dp)
                .padding(horizontal = 14.dp)
                .background(Glass.highlight(dark)),
        )
        content()
    }
}

/** Glass bar (top bars / floating capsule nav bar): real backdrop blur via Haze when available. */
@Composable
fun GlassBar(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Glass.corner),
    content: @Composable BoxScope.() -> Unit,
) {
    val enabled = LocalGlassEnabled.current
    val dim = LocalGlassDim.current
    val dark = LocalDarkScheme.current
    val haze = LocalHazeState.current
    val cs = MaterialTheme.colorScheme

    if (!enabled) {
        Box(modifier.then(Glass.shadowFor(shape, ShadowKind.Bar)).clip(shape).background(cs.surface), content = content)
        return
    }
    val tintColor = if (dark) Color(0xFF10161C) else Color.White
    val alpha = when {
        dim -> if (dark) 0.90f else 0.96f
        else -> if (dark) 0.60f else 0.70f
    }
    var m = modifier
        .then(Glass.shadowFor(shape, ShadowKind.Bar))
        .clip(shape)
    m = if (haze != null) {
        m.hazeEffect(
            state = haze,
            style = HazeStyle(
                backgroundColor = tintColor.copy(alpha = alpha),
                tint = HazeTint(tintColor.copy(alpha = 0.15f)),
                blurRadius = if (dim) 12.dp else 24.dp,
                noiseFactor = 0f,
            ),
        )
    } else {
        m.background(tintColor.copy(alpha = alpha))
    }
    Box(
        m.border(1.dp, Glass.borderBrush(dark), shape),
        content = content,
    )
}

/** Glass chip (filter chips, keyboard-bar keys, small buttons). */
@Composable
fun GlassChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = Glass.pill,
    content: @Composable () -> Unit,
) {
    val enabled = LocalGlassEnabled.current
    val dim = LocalGlassDim.current
    val dark = LocalDarkScheme.current
    val cs = MaterialTheme.colorScheme
    val m = if (!enabled) {
        modifier.clip(shape).background(if (selected) cs.primary else cs.surface)
    } else {
        val borderBrush: Brush = if (selected) {
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.5f), Color.Transparent))
        } else {
            Glass.borderBrush(dark)
        }
        modifier
            .clip(shape)
            .background(
                if (selected) cs.primary.copy(alpha = if (dark) 0.80f else 0.88f)
                else Glass.surfaceTint(dark, dim)
            )
            .border(1.dp, borderBrush, shape)
    }
    Box(m.then(Modifier.clickableNoRipple(onClick)).padding(horizontal = 12.dp, vertical = 6.dp)) {
        content()
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)

/** Gradient squircle badge for host avatars / tool icons (coloured gradient + inner highlight). */
@Composable
fun GradientBadge(
    colors: List<Color>,
    size: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(percent = 30)
    Box(
        modifier
            .size(size)
            .then(Glass.shadowFor(shape, ShadowKind.Badge))
            .clip(shape)
            .background(Brush.linearGradient(colors))
            .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent)), shape),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
fun GlassDivider() {
    val dark = LocalDarkScheme.current
    Box(
        Modifier.fillMaxWidth().height(1.dp).background(
            Brush.horizontalGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = if (dark) 0.14f else 0.5f), Color.Transparent)
            )
        )
    )
}

@Composable
fun GradientPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val shape = Glass.pill
    Box(
        modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(cs.primary, cs.tertiary)))
            .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.6f), Color.Transparent)), shape)
            .then(Modifier.clickableNoRipple(onClick))
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(text, color = cs.onPrimary, style = MaterialTheme.typography.labelLarge)
    }
}
