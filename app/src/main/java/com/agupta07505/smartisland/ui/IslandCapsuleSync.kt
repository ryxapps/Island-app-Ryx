package com.agupta07505.smartisland.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import com.agupta07505.smartisland.data.SmartIslandSettings
import com.agupta07505.smartisland.ui.glass.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.agupta07505.smartisland.model.nextAppGroupIndex
import com.agupta07505.smartisland.model.nextSiblingIndex
import com.agupta07505.smartisland.util.HapticKind
import com.agupta07505.smartisland.util.HapticStrength
import com.agupta07505.smartisland.util.IslandHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The top capsule of an open card. Dragging it sideways moves only the capsule and changes the shared activity
 * (left = previous, right = next). A change made elsewhere flashes its rim. Vertical gestures are not claimed.
 */
internal fun Modifier.capsuleSync(
    cb: IslandCallbacks,
    ui: IslandInteractionState,
    onPageSelected: (Int) -> Unit
): Modifier = composed {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    val select by rememberUpdatedState(onPageSelected)
    val ownChange = remember { booleanArrayOf(false) }
    val key = cb.currentNotifications.getOrNull(cb.currentSelectedIndex)?.key

    LaunchedEffect(key) {
        if (cb.currentExpanded && !ownChange[0]) {
            flash.snapTo(0.7f)
            flash.animateTo(0f, tween(450))
        }
        ownChange[0] = false
    }

    graphicsLayer {
        translationX = drag.value
        val stretch = (abs(drag.value) / (40.dp.toPx())).coerceIn(0f, 1f)
        scaleX = 1f + 0.08f * stretch
        scaleY = 1f - 0.04f * stretch
    }.drawWithContent {
        drawContent()
        val light = maxOf(flash.value, (abs(drag.value) / 60.dp.toPx()).coerceAtMost(0.5f))
        if (light > 0f) {
            drawOutline(
                CircleShape.createOutline(size, layoutDirection, this),
                Color.White.copy(alpha = light),
                style = Stroke(1.5.dp.toPx())
            )
        }
    }.pointerInput(Unit) {
        var total = 0f
        val settle = { scope.launch { drag.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 380f)) } }
        detectHorizontalDragGestures(
            onDragStart = { total = 0f; ui.userTouched() },
            onDragCancel = { settle() },
            onDragEnd = {
                val cards = cb.currentNotifications
                val current = cb.currentSelectedIndex
                val forward = total > 0f
                var target = nextAppGroupIndex(cards, current, forward)
                if (target < 0) target = nextSiblingIndex(cards, current, forward)
                if (cb.currentExpanded && abs(total) > 28.dp.toPx() && target >= 0) {
                    ownChange[0] = true
                    IslandHaptics.play(context, HapticStrength.fromId(cb.currentSettings.hapticStrength), HapticKind.Merge)
                    scope.launch {
                        // The card stays put: its pager jumps without sliding and the content fades in.
                        ui.cardSwipeSnap = true
                        ui.syncFade.snapTo(0f)
                        select(target)
                        ui.syncFade.animateTo(1f, tween(280))
                        delay(60)
                        ui.cardSwipeSnap = false
                    }
                }
                settle()
            }
        ) { change, amount ->
            if (!cb.currentExpanded) return@detectHorizontalDragGestures
            change.consume()
            total += amount
            val limit = 28.dp.toPx()
            scope.launch { drag.snapTo((total * 0.5f).coerceIn(-limit, limit)) }
        }
    }
}

/** Soft fade and blur of the card's content after the capsule changed the activity. */
internal fun androidx.compose.ui.graphics.GraphicsLayerScope.syncBlur(progress: Float) {
    if (Build.VERSION.SDK_INT >= 31 && progress < 0.98f) {
        val radius = (1f - progress) * 10.dp.toPx() + 0.1f
        renderEffect = androidx.compose.ui.graphics.BlurEffect(radius, radius)
    } else {
        renderEffect = null
    }
}

/** The island on top of an open card (portrait). Sits in the strip above the card; the card does not move. */
@Composable
internal fun SyncCapsule(
    settings: SmartIslandSettings,
    layout: IslandLayout,
    cb: IslandCallbacks,
    ui: IslandInteractionState,
    onPageSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = cb.currentNotifications.getOrNull(cb.currentSelectedIndex) ?: return
    val dark = !com.agupta07505.smartisland.ui.expanded.LocalIslandPalette.current.isLight
    val shape = CircleShape
    Box(
        modifier = modifier
            .graphicsLayer {
                translationX = layout.collapsedMainOffset.toPx()
                translationY = ((layout.yOffset.toPx() - ISLAND_CAPSULE_HEIGHT_DP.dp.toPx()) / 2f).coerceAtLeast(0f)
                alpha = layout.expandedAlpha
            }
            .requiredWidth(layout.mainWidth)
            .height(ISLAND_CAPSULE_HEIGHT_DP.dp)
            .capsuleSync(cb, ui, onPageSelected)
            .clip(shape)
            .then(
                if (settings.islandGlassEnabled) Modifier.islandLiquidGlass(
                    shape = { shape },
                    dark = dark,
                    style = islandGlassStyle(settings.hyperOsGlassStyle),
                    amount = settings.hyperOsGlassAmount,
                    surfaceAlpha = settings.opacity,
                    expandedFraction = { 1f }
                ) else Modifier.background(layout.pillBackgroundColor.copy(alpha = settings.opacity))
            )
            // Same as tapping the pill's spot before: closes the island.
            .clickable(remember { MutableInteractionSource() }, indication = null) {
                ui.userTouched()
                cb.currentOnToggle()
            },
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.animation.Crossfade(active, label = "capsuleActivity") { activity ->
            IslandCollapsedContent(
                mode = activity.mode,
                notification = activity,
                collapsedAlpha = 1f,
                settings = settings,
                notificationCount = cb.currentNotifications.size,
                // The activity on screen goes first in the counter's icons.
                appNotifications = listOf(activity) + cb.currentNotifications.filter { it.key != activity.key }
            )
        }
    }
}
