/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import com.agupta07505.smartisland.ui.glass.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.agupta07505.smartisland.R
import com.agupta07505.smartisland.data.SmartIslandSettings
import com.agupta07505.smartisland.data.SmartIslandSettingsRepository
import com.agupta07505.smartisland.model.FloatingWindowMode
import com.agupta07505.smartisland.ui.search.searchAnchor
import com.agupta07505.smartisland.util.ShizukuManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch

/**
 * Floating window: a switch for the white pull handle on the expanded card (off removes the pill and its swipe
 * animation, and the Floating window swipe action), and a System / LMO Freeform choice for what opens the window.
 */
@Composable
fun FloatingWindowRow(
    settings: SmartIslandSettings,
    repository: SmartIslandSettingsRepository
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var bubbleReadiness by remember(context) { mutableStateOf(readBubbleReadiness(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) bubbleReadiness = readBubbleReadiness(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val selected = FloatingWindowMode.fromId(settings.floatingWindowMode).id
    val options = listOf(
        FloatingWindowMode.ID_SYSTEM to stringResource(R.string.floating_window_mode_system),
        FloatingWindowMode.ID_LMO to stringResource(R.string.floating_window_mode_lmo),
        FloatingWindowMode.ID_BUBBLE to stringResource(R.string.floating_window_mode_bubble)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .searchAnchor("gestures.floating_window")
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.floating_window_title),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.floating_window_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.floatingWindowEnabled,
                onCheckedChange = { scope.launch { repository.setFloatingWindowEnabled(it) } }
            )
        }
        if (settings.floatingWindowEnabled) {
            Text(
                text = stringResource(R.string.floating_window_mode_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                options.forEach { (id, label) ->
                    val isSelected = id == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { scope.launch { repository.setFloatingWindowMode(id) } }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Text(
                text = stringResource(
                    when (selected) {
                        FloatingWindowMode.ID_LMO -> R.string.floating_window_mode_lmo_desc
                        FloatingWindowMode.ID_BUBBLE -> R.string.floating_window_mode_bubble_desc
                        else -> R.string.floating_window_mode_system_desc
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (selected == FloatingWindowMode.ID_BUBBLE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(bubbleReadiness),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (bubbleReadiness == R.string.floating_window_bubble_ready)
                            MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    if (ShizukuManager.isBinderAvailable() && !ShizukuManager.hasPermission()) {
                        TextButton(onClick = { ShizukuManager.requestPermission() }) {
                            Text(stringResource(R.string.floating_window_bubble_grant))
                        }
                    }
                }
            }
        }
    }
}

private fun readBubbleReadiness(context: android.content.Context): Int = when {
    !ShizukuManager.isInstalled(context) || !ShizukuManager.isBinderAvailable() -> R.string.floating_window_bubble_shizuku_off
    !ShizukuManager.hasPermission() -> R.string.floating_window_bubble_permission_needed
    else -> R.string.floating_window_bubble_ready
}
