/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.agupta07505.smartisland.data.SmartIslandSettings
import com.agupta07505.smartisland.ui.glass.IslandGlassStyle
import com.agupta07505.smartisland.ui.glass.islandGlassTint
import com.agupta07505.smartisland.ui.glass.islandGlassTintAlpha

/*
 * The island shell's size, top inset, corner radius, shadow and surface read their animated values
 * INSIDE the layout / draw phase (these lambdas are state-observed there), not in composition. While the island grows or
 * shrinks the springs then only re-run layout and draw; IslandOverlayView and the card content are not recomposed for every
 * frame of the size animation. Every function keeps the maths of the modifier it replaces.
 */

/** HyperOS with Liquid Glass: the island is a pane of glass instead of a solid fill. */
internal val SmartIslandSettings.hyperOsGlass: Boolean
    get() = hyperOsIslandStyle && hyperOsLiquidGlassEnabled

/** The Liquid Glass switch controls the live island surface on every island design. */
internal val SmartIslandSettings.islandGlassEnabled: Boolean
    get() = hyperOsLiquidGlassEnabled

/** The island shape: all four corners `radiusPx`, or (notch mode, collapsed) square top corners. */
internal fun islandShellShape(radiusPx: Float, squareTop: Boolean): RoundedCornerShape {
    val r = CornerSize(radiusPx.coerceAtLeast(0f))
    return if (squareTop) {
        RoundedCornerShape(topStart = ZeroCornerSize, topEnd = ZeroCornerSize, bottomEnd = r, bottomStart = r)
    } else {
        RoundedCornerShape(topStart = r, topEnd = r, bottomEnd = r, bottomStart = r)
    }
}

/** Like `padding(top = ...)`, but the inset is read while measuring. [topPx] returns the inset in pixels (negative counts as 0). */
internal fun Modifier.islandTopInset(topPx: Density.() -> Int): Modifier = layout { measurable, constraints ->
    val top = topPx(this).coerceAtLeast(0)
    val minH = (constraints.minHeight - top).coerceAtLeast(0)
    val maxH = if (constraints.maxHeight == Constraints.Infinity) constraints.maxHeight
    else (constraints.maxHeight - top).coerceAtLeast(0)
    val placeable = measurable.measure(constraints.copy(minHeight = minH, maxHeight = maxH))
    val width = placeable.width.coerceIn(constraints.minWidth, constraints.maxWidth)
    val height = (placeable.height + top).coerceIn(constraints.minHeight, constraints.maxHeight)
    layout(width, height) { placeable.place(0, top) }
}

/** Like `width(w).height(h)`, but both are read while measuring, so the animation does not recompose. */
internal fun Modifier.islandAnimatedSize(width: () -> Dp, height: () -> Dp): Modifier = layout { measurable, constraints ->
    val w = width().roundToPx().coerceIn(constraints.minWidth, constraints.maxWidth)
    val h = height().roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
    val placeable = measurable.measure(Constraints.fixed(w, h))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** Like `clip(shape)`: a new shape per run of the layer block, so a radius change always re-resolves the outline. */
internal fun Modifier.islandShellClip(radius: () -> Dp, squareTop: Boolean): Modifier = graphicsLayer {
    shape = islandShellShape(radius().toPx(), squareTop)
    clip = true
}

/** Like `shadow(elevation, shape, clip = false, ambientColor = Black, spotColor = Black)`. */
internal fun Modifier.islandShellShadow(
    radius: () -> Dp,
    squareTop: Boolean,
    elevation: Dp,
    /** 0..1, read where it is drawn: the shadow follows the surface while that fades in (otherwise a bare shadow shows as a dark box). */
    strength: () -> Float = { 1f }
): Modifier = graphicsLayer {
    shadowElevation = elevation.toPx() * strength().coerceIn(0f, 1f)
    shape = islandShellShape(radius().toPx(), squareTop)
    clip = false
    ambientShadowColor = Color.Black
    spotShadowColor = Color.Black
}

/**
 * Like `background(brush or colour, shape, alpha)`: the outline comes from the same shape as the clip, built in the
 * draw block.
 */
internal fun Modifier.islandShellSurface(
    radius: () -> Dp,
    squareTop: Boolean,
    brush: Brush?,
    color: Color,
    alpha: () -> Float,
    /** The light look: the colour the island has when fully open. */
    expandedColor: Color? = null,
    expandedFraction: () -> Float = { 1f }
): Modifier = drawBehind {
    val a = alpha()
    val r = radius().toPx().coerceAtLeast(0f)
    val fraction = if (expandedColor != null) expandedFraction().coerceIn(0f, 1f) else 1f
    val base = if (expandedColor != null) androidx.compose.ui.graphics.lerp(color, expandedColor, fraction) else color
    // With a gradient the brush is drawn over the eased base colour and fades in with the expansion, so the open light island has no pop.
    val brushAlpha = if (expandedColor != null) a * fraction else a
    if (brush != null && expandedColor != null) {
        val fill = base.copy(alpha = base.alpha * a)
        if (!squareTop) drawRoundRect(fill, size = size, cornerRadius = CornerRadius(r, r))
        else drawSquareTopShell(r, fill, null, a)
    }
    if (!squareTop) {
        // The normal shell is a plain rounded rectangle, so it is drawn directly.
        val corner = CornerRadius(r, r)
        if (brush != null) drawRoundRect(brush, size = size, cornerRadius = corner, alpha = brushAlpha)
        else drawRoundRect(base.copy(alpha = base.alpha * a), size = size, cornerRadius = corner)
    } else {
        // Notch mode, collapsed: square top corners. One reused path (rewound each frame) instead of a new one.
        drawSquareTopShell(r, base.copy(alpha = base.alpha * a), brush, brushAlpha)
    }
}

internal const val ISLAND_GLASS_LIGHT_SURFACE_ALPHA = 0.40f
internal const val ISLAND_GLASS_DARK_SURFACE_ALPHA = 0.58f

internal fun islandGlassSurfaceAlpha(dark: Boolean): Float =
    if (dark) ISLAND_GLASS_DARK_SURFACE_ALPHA else ISLAND_GLASS_LIGHT_SURFACE_ALPHA

/** A lightweight glass finish shared by the collapsed pill and expanded card: translucency, a specular rim and sheen. */
internal fun Modifier.islandLiquidGlass(shape: Density.() -> Shape, dark: Boolean): Modifier = drawWithContent {
    drawContent()
    val outline = shape().createOutline(size, layoutDirection, this)
    drawOutline(
        outline,
        brush = if (dark) DarkIslandGlassRim else LightIslandGlassRim,
        style = Stroke(width = 1.dp.toPx())
    )
    drawOutline(
        outline,
        color = (if (dark) Color.White else Color.Black).copy(alpha = if (dark) 0.14f else 0.10f),
        style = Stroke(width = 0.6.dp.toPx())
    )
    drawOutline(outline, brush = IslandGlassSheen)
}

/**
 * The real Liquid Glass finish, built the way the guide describes it, layer by layer:
 *
 * 1. a tint that gives the pane its colour (Suave violet / Hielo ice blue), its opacity following the frost amount;
 * 2. a diagonal white gloss that fades out over the middle (the guide's 135deg gradient);
 * 3. the content, over the tint and the gloss;
 * 4. a specular rim: bright at the top left, almost gone in the middle, a softer highlight at the bottom right;
 * 5. a hairline inside the edge and a soft shade under the bottom edge, which read as the glass's thickness.
 *
 * [expandedFraction] is read while drawing (0 = pill, 1 = open card), so the tint can gain the guide's extra 0.12
 * as the island opens without recomposing anything.
 */
internal fun Modifier.islandLiquidGlass(
    shape: Density.() -> Shape,
    dark: Boolean,
    style: IslandGlassStyle,
    amount: Float,
    surfaceAlpha: Float = 1f,
    expandedFraction: () -> Float
): Modifier = drawWithContent {
    val paneAlpha = surfaceAlpha.coerceIn(0f, 1f)
    val outline = shape().createOutline(size, layoutDirection, this)
    // 1. Tint. The window itself is transparent, so what shows through is the real screen behind the island.
    drawOutline(
        outline,
        color = islandGlassTint(style, dark).copy(alpha = islandGlassTintAlpha(amount, expandedFraction()) * paneAlpha)
    )
    // 2. Diagonal gloss over the tint, under the content.
    drawOutline(
        outline,
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = (if (dark) 0.16f else 0.30f) * paneAlpha),
            0.45f to Color.White.copy(alpha = 0.03f * paneAlpha),
            1f to Color.White.copy(alpha = (if (dark) 0.10f else 0.16f) * paneAlpha),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    )
    drawContent()
    // 3. Specular rim, then the inner hairline of the pane.
    drawOutline(
        outline,
        brush = if (dark) DarkIslandGlassRim else LightIslandGlassRim,
        style = Stroke(width = 1.1.dp.toPx()),
        alpha = paneAlpha
    )
    drawOutline(
        outline,
        color = Color.White.copy(alpha = if (dark) 0.12f else 0.42f),
        style = Stroke(width = 0.6.dp.toPx()),
        alpha = paneAlpha
    )
    // 4. Thickness: the bottom edge shades off inside the pane.
    drawOutline(
        outline,
        brush = Brush.verticalGradient(
            0.72f to Color.Transparent,
            1f to Color.Black.copy(alpha = if (dark) 0.22f else 0.10f)
        ),
        style = Stroke(width = 1.6.dp.toPx()),
        alpha = paneAlpha
    )
}

private val DarkIslandGlassRim = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.62f),
    0.28f to Color(0xFFB8E8FF).copy(alpha = 0.20f),
    0.68f to Color.White.copy(alpha = 0.04f),
    1f to Color(0xFFE4C8FF).copy(alpha = 0.38f)
)

private val LightIslandGlassRim = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.92f),
    0.28f to Color(0xFFB6DDF8).copy(alpha = 0.36f),
    0.68f to Color.White.copy(alpha = 0.08f),
    1f to Color(0xFFD9C4F3).copy(alpha = 0.56f)
)

private val IslandGlassSheen = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.10f),
    0.14f to Color.White.copy(alpha = 0.035f),
    0.34f to Color.Transparent,
    1f to Color.Transparent
)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSquareTopShell(r: Float, fill: Color, brush: Brush?, brushAlpha: Float) {
    val path = squareTopPath.getOrSet { Path() }
    path.rewind()
    path.addRoundRect(
        RoundRect(
            rect = Rect(Offset.Zero, size),
            topLeft = CornerRadius.Zero, topRight = CornerRadius.Zero,
            bottomRight = CornerRadius(r, r), bottomLeft = CornerRadius(r, r)
        )
    )
    if (brush != null) drawPath(path, brush, alpha = brushAlpha) else drawPath(path, fill)
}

private val squareTopPath = ThreadLocal<Path>()

private inline fun <T : Any> ThreadLocal<T>.getOrSet(create: () -> T): T = get() ?: create().also { set(it) }

/**
 * The thin outline of the swipe-lock cue, drawn over the content in the shape [shape]. [cue] (0..1) is read at draw
 * time, so the fade never recomposes anything.
 */
internal fun Modifier.lockCueOutline(shape: Density.() -> Shape, cue: () -> Float, color: Color = Color.White): Modifier = drawWithContent {
    drawContent()
    val c = cue()
    if (c > 0.01f) {
        val cueOutline = shape().createOutline(size, layoutDirection, this)
        val cuePath = Path()
        when (cueOutline) {
            is Outline.Rectangle -> cuePath.addRect(cueOutline.rect)
            is Outline.Rounded -> cuePath.addRoundRect(cueOutline.roundRect)
            is Outline.Generic -> cuePath.addPath(cueOutline.path)
        }
        drawPath(
            path = cuePath,
            color = color.copy(alpha = LOCK_CUE_OUTLINE_ALPHA * c),
            style = Stroke(width = LOCK_CUE_OUTLINE_DP.dp.toPx() * 2f)
        )
    }
}
