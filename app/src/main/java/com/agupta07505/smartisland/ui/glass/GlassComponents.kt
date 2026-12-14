/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

// Drop-in replacements for Material 3's Card and Switch: the screens import these, so every card picks up the glass
// edge and the glass switch colours.

@Composable
fun Card(
    modifier: Modifier = Modifier,
    shape: Shape = CardDefaults.shape,
    colors: CardColors = CardDefaults.cardColors(),
    elevation: CardElevation = CardDefaults.cardElevation(),
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (LocalLiquidGlass.current) {
        androidx.compose.material3.Card(
            modifier = modifier.glassEdge(shape, glass = true, dark = LocalGlassDark.current),
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = null,
            content = content
        )
    } else {
        androidx.compose.material3.Card(
            modifier = modifier,
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = border,
            content = content
        )
    }
}

@Composable
fun Card(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CardDefaults.shape,
    colors: CardColors = CardDefaults.cardColors(),
    elevation: CardElevation = CardDefaults.cardElevation(),
    border: BorderStroke? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    androidx.compose.material3.Card(
        onClick = onClick,
        modifier = modifier.glassEdge(shape, glass = LocalLiquidGlass.current, dark = LocalGlassDark.current),
        enabled = enabled,
        shape = shape,
        colors = colors,
        elevation = elevation,
        border = if (LocalLiquidGlass.current) null else border,
        interactionSource = interactionSource,
        content = content
    )
}

/** Switch colours of the glass theme: a white thumb on the accent track, and a faint glass track when off. */
@Composable
fun glassSwitchColors(): SwitchColors =
    if (LocalLiquidGlass.current) {
        SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White.copy(alpha = 0.96f),
            uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
            uncheckedBorderColor = MaterialTheme.colorScheme.outline
        )
    } else {
        SwitchDefaults.colors()
    }

/**
 * The app's switch, drawn in the HyperOS 4 style: a 52 x 32 pill whose track blends from the glass-grey of "off" into the
 * accent (with a soft sheen on the glass theme), and a white thumb that squashes wider while the finger is down and
 * rides a lightly bouncing spring to the other side. Every screen imports this one, so they all switch the same way.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    colors: SwitchColors = glassSwitchColors(),
    interactionSource: MutableInteractionSource? = null
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val glass = LocalLiquidGlass.current
    val scheme = MaterialTheme.colorScheme
    val animationsOff = com.agupta07505.smartisland.util.SystemAnimScale.animationsOff()
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (animationsOff) snap() else spring(dampingRatio = 0.64f, stiffness = 520f),
        label = "hyperSwitchProgress"
    )
    val squash by animateFloatAsState(
        targetValue = if (pressed && enabled) 1f else 0f,
        animationSpec = if (animationsOff) snap() else spring(dampingRatio = 0.7f, stiffness = 900f),
        label = "hyperSwitchSquash"
    )
    val share = progress.coerceIn(0f, 1f)
    val offTrack = if (glass) scheme.onSurface.copy(alpha = 0.16f) else scheme.surfaceContainerHighest
    val trackColor = lerp(offTrack, scheme.primary, share)
    val trackWidth = 52.dp
    val trackHeight = 32.dp
    val inset = 3.dp
    val thumbHeight = trackHeight - inset * 2
    val thumbWidth = thumbHeight + 6.dp * squash
    val thumbX = inset + (trackWidth - inset * 2 - thumbWidth) * progress

    Box(
        modifier = modifier
            .then(
                if (onCheckedChange != null) {
                    Modifier.toggleable(
                        value = checked,
                        enabled = enabled,
                        role = Role.Switch,
                        interactionSource = source,
                        indication = null,
                        onValueChange = onCheckedChange
                    )
                } else {
                    Modifier
                }
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .size(trackWidth, trackHeight)
            .clip(CircleShape)
            .background(trackColor)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (glass) 0.12f + 0.20f * share else 0.12f * share),
                        Color.Transparent
                    )
                )
            )
            .border(1.5.dp, scheme.outline.copy(alpha = 0.55f * (1f - share)), CircleShape)
            // Liquid-glass rim: a bright edge along the top of the track that fades down, on and off.
            .border(
                1.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = if (glass) 0.45f else 0f), Color.Transparent)),
                CircleShape
            )
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbX, y = inset)
                .size(width = thumbWidth, height = thumbHeight)
                .shadow(if (glass) 3.dp else 1.dp, CircleShape, clip = false)
                .background(
                    if (glass) Brush.verticalGradient(listOf(Color.White, Color(0xFFE9ECF2)))
                    else Brush.verticalGradient(listOf(Color.White, Color.White)),
                    CircleShape
                )
                .border(0.5.dp, Color.Black.copy(alpha = 0.10f), CircleShape)
        )
    }
}
