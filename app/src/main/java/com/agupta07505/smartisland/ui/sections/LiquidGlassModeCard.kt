/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.agupta07505.smartisland.R
import com.agupta07505.smartisland.data.GLASS_STYLE_ICE
import com.agupta07505.smartisland.data.IslandNavSettings
import com.agupta07505.smartisland.data.GLASS_STYLE_SOFT
import com.agupta07505.smartisland.data.SmartIslandSettings
import com.agupta07505.smartisland.data.SmartIslandSettingsRepository
import com.agupta07505.smartisland.model.GlassLevel
import com.agupta07505.smartisland.ui.components.CollapsibleCard
import com.agupta07505.smartisland.ui.glass.IslandGlassStyle
import com.agupta07505.smartisland.ui.glass.Switch
import com.agupta07505.smartisland.ui.glass.islandGlassTint
import kotlinx.coroutines.launch

/**
 * Settings → Liquid Glass mode: the switch, the two glass styles of the guide (Suave / Hielo) and the frost
 * regulator (0 = transparent, 1 = frosted). Everything is saved as it changes, there is no Apply button.
 */
@Composable
fun LiquidGlassModeCard(
    settings: SmartIslandSettings,
    repository: SmartIslandSettingsRepository
) {
    val scope = rememberCoroutineScope()
    val navSettings by repository.navSettings.collectAsState(initial = IslandNavSettings())
    val level = GlassLevel.fromId(navSettings.glassLevel)
    var amount by remember(settings.hyperOsGlassAmount) { mutableFloatStateOf(settings.hyperOsGlassAmount) }
    val style = if (settings.hyperOsGlassStyle == GLASS_STYLE_ICE) GLASS_STYLE_ICE else GLASS_STYLE_SOFT

    CollapsibleCard(
        title = stringResource(R.string.liquid_glass_mode_title),
        stateKey = "settings_liquid_glass_mode",
        summary = stringResource(R.string.liquid_glass_mode_summary),
        icon = Icons.Rounded.BlurOn,
        initiallyExpanded = false
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.liquid_glass_enable_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.liquid_glass_enable_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.hyperOsLiquidGlassEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { repository.setHyperOsLiquidGlassEnabled(enabled) }
                    }
                )
            }

            Text(
                text = stringResource(R.string.liquid_glass_style_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GlassStyleOption(
                    label = stringResource(R.string.liquid_glass_style_soft),
                    style = IslandGlassStyle.Soft,
                    selected = style == GLASS_STYLE_SOFT,
                    modifier = Modifier.weight(1f)
                ) {
                    scope.launch { repository.setHyperOsGlassStyle(GLASS_STYLE_SOFT) }
                }
                GlassStyleOption(
                    label = stringResource(R.string.liquid_glass_style_ice),
                    style = IslandGlassStyle.Ice,
                    selected = style == GLASS_STYLE_ICE,
                    modifier = Modifier.weight(1f)
                ) {
                    scope.launch { repository.setHyperOsGlassStyle(GLASS_STYLE_ICE) }
                }
            }

            Text(
                text = stringResource(R.string.liquid_glass_level_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GlassLevelOption(
                    label = stringResource(R.string.liquid_glass_level_basic),
                    selected = level == GlassLevel.Basic,
                    modifier = Modifier.weight(1f)
                ) {
                    scope.launch { repository.setGlassLevel(GlassLevel.Basic.id) }
                }
                GlassLevelOption(
                    label = stringResource(R.string.liquid_glass_level_medium),
                    selected = level == GlassLevel.Medium,
                    modifier = Modifier.weight(1f)
                ) {
                    scope.launch { repository.setGlassLevel(GlassLevel.Medium.id) }
                }
                GlassLevelOption(
                    label = stringResource(R.string.liquid_glass_level_high),
                    selected = level == GlassLevel.High,
                    modifier = Modifier.weight(1f)
                ) {
                    scope.launch { repository.setGlassLevel(GlassLevel.High.id) }
                }
            }
            Text(
                text = stringResource(
                    when (level) {
                        GlassLevel.Basic -> R.string.liquid_glass_level_basic_desc
                        GlassLevel.Medium -> R.string.liquid_glass_level_medium_desc
                        GlassLevel.High -> R.string.liquid_glass_level_high_desc
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (level == GlassLevel.High && android.os.Build.VERSION.SDK_INT < 33) {
                Text(
                    text = stringResource(R.string.liquid_glass_level_high_needs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = stringResource(R.string.liquid_glass_amount_title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            // The iPhone-style regulator: transparent on the left, frosted on the right, saved when the finger lifts.
            Slider(
                value = amount,
                onValueChange = { amount = it.coerceIn(0f, 1f) },
                onValueChangeFinished = { scope.launch { repository.setHyperOsGlassAmount(amount) } },
                valueRange = 0f..1f,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.liquid_glass_clear),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.liquid_glass_frosted),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun GlassLevelOption(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun GlassStyleOption(
    label: String,
    style: IslandGlassStyle,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val swatch = islandGlassTint(style, dark = false)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .then(
                        if (selected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        else Modifier
                    )
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
