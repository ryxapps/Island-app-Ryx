/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui.sections

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agupta07505.smartisland.R
import com.agupta07505.smartisland.util.GestureSensitivity
import com.agupta07505.smartisland.util.PillSwipeDirection

@Composable
fun GestureDiagnosticsCard(sensitivityId: String) {
    val sensitivity = GestureSensitivity.fromId(sensitivityId)
    var dragStart by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var dragEnd by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var lastDirection by remember { mutableStateOf<PillSwipeDirection?>(null) }
    var hasResult by remember { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val thresholdPx = with(density) { sensitivity.scaled(50f).dp.toPx() }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.gesture_diagnostics_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.gesture_diagnostics_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .pointerInput(sensitivity, thresholdPx) {
                        detectDragGestures(
                            onDragStart = {
                                dragStart = it
                                dragEnd = it
                                hasResult = false
                            },
                            onDrag = { change, _ ->
                                dragEnd = change.position
                                change.consume()
                            },
                            onDragEnd = {
                                val direction = sensitivity.pillSwipe(
                                    dx = dragEnd.x - dragStart.x,
                                    dy = dragEnd.y - dragStart.y,
                                    threshold = thresholdPx
                                )
                                lastDirection = direction
                                hasResult = true
                            },
                            onDragCancel = {
                                lastDirection = null
                                hasResult = true
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when {
                        !hasResult -> stringResource(R.string.gesture_diagnostics_try)
                        lastDirection == null -> stringResource(R.string.gesture_diagnostics_no_swipe)
                        else -> stringResource(
                            when (lastDirection) {
                                PillSwipeDirection.Left -> R.string.gesture_diagnostics_left
                                PillSwipeDirection.Right -> R.string.gesture_diagnostics_right
                                PillSwipeDirection.Up -> R.string.gesture_diagnostics_up
                                PillSwipeDirection.Down -> R.string.gesture_diagnostics_down
                                null -> R.string.gesture_diagnostics_no_swipe
                            }
                        )
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
