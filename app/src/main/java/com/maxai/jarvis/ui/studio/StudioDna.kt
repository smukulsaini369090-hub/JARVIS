package com.maxai.jarvis.ui.studio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxai.jarvis.ui.components.iosPressScale
import com.maxai.jarvis.ui.theme.MaxPalette
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MotionSpecs
import kotlinx.coroutines.delay

/**
 * Unified Studio DNA visual tokens matching SplashScreen.kt & JarvisAuthTheme.kt verbatim:
 * - Dark: Obsidian OLED (#000000) + Electric Violet & Champagne Gold orbs + Champagne top rim
 * - Light: Warm Alabaster (#F8F7F4) + Indigo & Sky orbs + Crisp Porcelain top rim
 */
@Immutable
data class MaxStudioTokens(
    val isDark: Boolean,
    val background: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val cardSurface: Color,
    val sheetSurface: Color,
    val well: Color,
    val wellFocused: Color,
    val pillActive: Color,
    val borderSubtle: Color,
    val borderTopSpecular: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentStart: Color,
    val accentEnd: Color,
    val ctaText: Color,
    val cardShadow: Color,
    val userBubbleBg: Color,
    val userBubbleText: Color,
    val markStart: Color,
    val markEnd: Color,
    val cardRadius: Dp,
    val wellRadius: Dp,
    val ctaRadius: Dp
)

val DarkStudioTokens = MaxStudioTokens(
    isDark = true,
    background = MaxPalette.StudioDarkBg,
    orbPrimary = MaxPalette.StudioDarkOrbPrimary,
    orbSecondary = MaxPalette.StudioDarkOrbSecondary,
    cardSurface = MaxPalette.StudioDarkCard,
    sheetSurface = MaxPalette.StudioDarkSheet,
    well = MaxPalette.StudioDarkWell,
    wellFocused = MaxPalette.StudioDarkWellFocused,
    pillActive = MaxPalette.StudioDarkPillActive,
    borderSubtle = MaxPalette.StudioDarkBorder,
    borderTopSpecular = MaxPalette.StudioDarkRimTop,
    textPrimary = MaxPalette.Paper000,
    textSecondary = MaxPalette.StudioDarkTextSecondary,
    textMuted = MaxPalette.StudioDarkTextMuted,
    accentStart = MaxPalette.StudioDarkAccentStart,
    accentEnd = MaxPalette.StudioDarkAccentEnd,
    ctaText = MaxPalette.StudioDarkCtaText,
    cardShadow = Color.Transparent,
    userBubbleBg = MaxPalette.StudioDarkUserBubble,
    userBubbleText = MaxPalette.Paper000,
    markStart = MaxPalette.StudioDarkAccentStart,
    markEnd = MaxPalette.StudioDarkAccentEnd,
    cardRadius = 24.dp,
    wellRadius = 14.dp,
    ctaRadius = 16.dp
)

val LightStudioTokens = MaxStudioTokens(
    isDark = false,
    background = MaxPalette.StudioLightBg,
    orbPrimary = MaxPalette.StudioLightOrbPrimary,
    orbSecondary = MaxPalette.StudioLightOrbSecondary,
    cardSurface = MaxPalette.StudioLightCard,
    sheetSurface = MaxPalette.StudioLightSheet,
    well = MaxPalette.StudioLightWell,
    wellFocused = MaxPalette.StudioLightWellFocused,
    pillActive = MaxPalette.StudioLightPillActive,
    borderSubtle = MaxPalette.StudioLightBorder,
    borderTopSpecular = MaxPalette.StudioLightRimTop,
    textPrimary = MaxPalette.StudioLightInkPrimary,
    textSecondary = MaxPalette.StudioLightInkSecondary,
    textMuted = MaxPalette.StudioLightInkMuted,
    accentStart = MaxPalette.StudioLightAccentStart,
    accentEnd = MaxPalette.StudioLightAccentEnd,
    ctaText = MaxPalette.StudioLightCtaText,
    cardShadow = MaxPalette.StudioLightShadow,
    userBubbleBg = MaxPalette.StudioLightAccentStart,
    userBubbleText = MaxPalette.Paper000,
    markStart = MaxPalette.StudioSplashIndigo,
    markEnd = MaxPalette.StudioSplashSky,
    cardRadius = 28.dp,
    wellRadius = 16.dp,
    ctaRadius = 18.dp
)

@Composable
fun rememberStudioTokens(): MaxStudioTokens {
    val isDark = MaxTheme.colors.isDark
    return if (isDark) DarkStudioTokens else LightStudioTokens
}

/**
 * Exact dual ambient radial orb backdrop from JarvisAuthScreen.kt (cached in drawWithCache,
 * zero per-frame allocations, quieted smoothly for long-form reading when [subtle] is true).
 */
@Composable
fun StudioAmbientBackdrop(
    modifier: Modifier = Modifier,
    subtle: Boolean = false
) {
    val s = rememberStudioTokens()
    val alphaMul = if (subtle) 0.58f else 1f
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(s.background)
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val primaryCenter = Offset(size.width * 0.14f, size.height * 0.10f)
                    val primaryRadius = (size.width * 0.88f).coerceAtLeast(1f)
                    val secondaryCenter = Offset(size.width * 0.90f, size.height * 0.84f)
                    val secondaryRadius = (size.width * 0.82f).coerceAtLeast(1f)
                    val primaryOrb = Brush.radialGradient(
                        colors = listOf(s.orbPrimary.copy(alpha = s.orbPrimary.alpha * alphaMul), Color.Transparent),
                        center = primaryCenter,
                        radius = primaryRadius
                    )
                    val secondaryOrb = Brush.radialGradient(
                        colors = listOf(s.orbSecondary.copy(alpha = s.orbSecondary.alpha * alphaMul), Color.Transparent),
                        center = secondaryCenter,
                        radius = secondaryRadius
                    )
                    onDrawBehind {
                        drawCircle(brush = primaryOrb, radius = primaryRadius, center = primaryCenter)
                        drawCircle(brush = secondaryOrb, radius = secondaryRadius, center = secondaryCenter)
                    }
                }
        )
    }
}

/**
 * Signature Studio elevated glass container:
 * 0.75dp subtle hairline + 1dp top vertical specular gradient rim (Champagne in dark, Porcelain in light).
 */
@Composable
fun Modifier.studioGlassSurface(
    tokens: MaxStudioTokens,
    cornerRadius: Dp = tokens.cardRadius,
    containerColor: Color = tokens.cardSurface,
    activeRim: Boolean = false,
    borderWidth: Dp = 0.75.dp
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    val rimTop = if (activeRim) tokens.accentEnd.copy(alpha = if (tokens.isDark) 0.55f else 0.45f) else tokens.borderTopSpecular
    val rimBrush = Brush.verticalGradient(listOf(rimTop, Color.Transparent))
    val baseBorder = if (activeRim) tokens.accentStart.copy(alpha = 0.35f) else tokens.borderSubtle
    return this
        .then(
            if (!tokens.isDark) {
                Modifier.shadow(
                    elevation = 14.dp,
                    shape = shape,
                    ambientColor = tokens.cardShadow,
                    spotColor = tokens.cardShadow
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(containerColor, shape)
        .border(width = borderWidth, color = baseBorder, shape = shape)
        .border(width = 1.dp, brush = rimBrush, shape = shape)
}

@Composable
fun StudioGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp? = null,
    activeRim: Boolean = false,
    contentPadding: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val s = rememberStudioTokens()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .studioGlassSurface(
                tokens = s,
                cornerRadius = cornerRadius ?: s.cardRadius,
                activeRim = activeRim
            )
            .padding(contentPadding),
        content = content
    )
}

/**
 * Exact M + Neural Spark brand mark from SplashScreen.kt inside a frosted Studio glass tile.
 */
@Composable
fun StudioBrandMarkTile(
    tileSize: Dp = 44.dp,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier
) {
    val s = rememberStudioTokens()
    val strokeGrad = remember(s.markStart, s.markEnd) {
        Brush.linearGradient(listOf(s.markStart, s.markEnd))
    }
    Box(
        modifier = modifier
            .size(tileSize)
            .studioGlassSurface(
                tokens = s,
                cornerRadius = cornerRadius,
                containerColor = if (s.isDark) s.wellFocused else s.cardSurface
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(tileSize * 0.56f)) {
            val sx = size.width / 48f
            val sy = size.height / 48f
            val mPath = Path().apply {
                moveTo(10f * sx, 35f * sy)
                lineTo(10f * sx, 14.5f * sy)
                cubicTo(10f * sx, 13.4f * sy, 11.3f * sx, 12.8f * sy, 12.1f * sx, 13.5f * sy)
                lineTo(24f * sx, 24.5f * sy)
                lineTo(35.9f * sx, 13.5f * sy)
                cubicTo(36.7f * sx, 12.8f * sy, 38f * sx, 13.4f * sy, 38f * sx, 14.5f * sy)
                lineTo(38f * sx, 35f * sy)
            }
            drawPath(
                path = mPath,
                brush = strokeGrad,
                style = Stroke(width = 4.2f * sx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawCircle(
                brush = strokeGrad,
                radius = 3.0f * sx,
                center = Offset(24f * sx, 11f * sy)
            )
        }
    }
}

/**
 * Tiny M + Neural Spark inline badge used beside MAX AI replies in Chat.
 */
@Composable
fun StudioMiniMark(modifier: Modifier = Modifier) {
    val s = rememberStudioTokens()
    val strokeGrad = remember(s.markStart, s.markEnd) {
        Brush.linearGradient(listOf(s.markStart, s.markEnd))
    }
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (s.isDark) s.wellFocused else s.well)
            .border(0.75.dp, s.borderSubtle, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(14.dp)) {
            val sx = size.width / 48f
            val sy = size.height / 48f
            val mPath = Path().apply {
                moveTo(10f * sx, 35f * sy)
                lineTo(10f * sx, 14.5f * sy)
                cubicTo(10f * sx, 13.4f * sy, 11.3f * sx, 12.8f * sy, 12.1f * sx, 13.5f * sy)
                lineTo(24f * sx, 24.5f * sy)
                lineTo(35.9f * sx, 13.5f * sy)
                cubicTo(36.7f * sx, 12.8f * sy, 38f * sx, 13.4f * sy, 38f * sx, 14.5f * sy)
                lineTo(38f * sx, 35f * sy)
            }
            drawPath(
                path = mPath,
                brush = strokeGrad,
                style = Stroke(width = 5.0f * sx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawCircle(brush = strokeGrad, radius = 3.4f * sx, center = Offset(24f * sx, 10.5f * sy))
        }
    }
}

/**
 * Exact gradient CTA button matching JarvisAuthScreen.kt (`Violet -> Champagne` dark / `Indigo -> Sky` light).
 */
@Composable
fun StudioGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val s = rememberStudioTokens()
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(s.ctaRadius)
    val grad = remember(s.accentStart, s.accentEnd) {
        Brush.horizontalGradient(listOf(s.accentStart, s.accentEnd))
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .iosPressScale(source, enabled = enabled)
            .clip(shape)
            .then(
                if (enabled) Modifier.background(grad, shape)
                else Modifier.background(s.well, shape)
            )
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) s.ctaText else s.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) s.ctaText else s.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clean Studio Search Pill built on `inputWell` (zero loud borders).
 */
@Composable
fun StudioSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val s = rememberStudioTokens()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(s.wellRadius)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(s.well, shape)
            .border(0.75.dp, s.borderSubtle, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = s.textMuted,
            modifier = Modifier.size(18.dp)
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = s.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                    }
                ),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = s.textPrimary),
                cursorBrush = SolidColor(s.accentEnd),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.Close, "Clear search", tint = s.textSecondary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * Subtle floating top bar for Studio screens (single frosted pill with Champagne/Porcelain top rim).
 */
@Composable
fun StudioTopPillBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val s = rememberStudioTokens()
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .studioGlassSurface(tokens = s, cornerRadius = 28.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBack()
                    },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(s.well)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = s.textPrimary, modifier = Modifier.size(19.dp))
                }
            } else {
                Spacer(Modifier.width(4.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = s.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = s.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
    }
}

@Composable
fun StudioDivider(startInset: Dp = 64.dp, modifier: Modifier = Modifier) {
    val s = rememberStudioTokens()
    HorizontalDivider(
        modifier = modifier.padding(start = startInset),
        thickness = 0.75.dp,
        color = s.borderSubtle
    )
}

@Composable
fun StudioSectionLabel(text: String, modifier: Modifier = Modifier) {
    val s = rememberStudioTokens()
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = s.textMuted,
        modifier = modifier
            .padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 6.dp)
            .semantics { heading() }
    )
}

/**
 * Calm GPU-only staggered fade + lift entrance matching SplashScreen & JarvisAuthScreen polish.
 */
@Composable
fun StudioReveal(
    delayMillis: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reducedMotion = MaxTheme.reducedMotion
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion, delayMillis) {
        if (reducedMotion) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        if (delayMillis > 0) delay(delayMillis.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 280, easing = MotionSpecs.EnterEasing)
        )
    }
    Box(
        modifier = modifier.graphicsLayer {
            val v = progress.value
            alpha = v
            translationY = (1f - v) * 14.dp.toPx()
        }
    ) {
        content()
    }
}
