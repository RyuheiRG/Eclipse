package com.ryuhei.eclipse.ui.dimmer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ryuhei.eclipse.R
import com.ryuhei.eclipse.dimmer.DimmerState
import kotlin.math.roundToInt

private const val PRESET_READ_OPACITY = 0.30f
private const val PRESET_READ_WARMTH = 0.25f
private const val PRESET_NIGHT_OPACITY = 0.55f
private const val PRESET_NIGHT_WARMTH = 0.45f
private const val PRESET_TOTAL_OPACITY = DimmerState.MAX_OPACITY
private const val PRESET_TOTAL_WARMTH = 0.30f

@Composable
fun DimmerControlScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val factory = remember(context) { DimmerViewModel.Factory(context) }
    val viewModel: DimmerViewModel = viewModel(factory = factory)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StatusCard(
                state = uiState,
                onToggleService = { viewModel.toggleService(context) },
                onTogglePause = { viewModel.togglePause() }
            )

            PresetsCard(
                onApplyPreset = { opacity, warmth ->
                    viewModel.applyPreset(opacity, warmth, context)
                }
            )

            SlidersCard(
                state = uiState,
                onBrightnessChange = viewModel::onSystemBrightnessChange,
                onOpacityChange = viewModel::onOpacityChange,
                onWarmthChange = viewModel::onWarmthChange
            )

            Text(
                text = stringResource(R.string.permissions_footer),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun StatusCard(
    state: DimmerUiState,
    onToggleService: () -> Unit,
    onTogglePause: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.dimmer_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(state = state)
            }

            Button(
                onClick = onToggleService,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = stringResource(
                        if (state.isActive) R.string.dimmer_stop
                        else R.string.dimmer_start
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (state.isActive) {
                OutlinedButton(
                    onClick = onTogglePause,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (state.isPaused) R.string.dimmer_resume
                            else R.string.dimmer_pause
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(state: DimmerUiState) {
    val (labelRes, accent) = when {
        !state.isActive -> R.string.dimmer_status_off to MaterialTheme.colorScheme.onSurfaceVariant
        state.isPaused -> R.string.dimmer_status_paused to MaterialTheme.colorScheme.primary
        else -> R.string.dimmer_status_active to MaterialTheme.colorScheme.tertiary
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(color = accent, shape = CircleShape)
            )
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
    }
}

@Composable
private fun PresetsCard(onApplyPreset: (Float, Float) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.presets_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PresetButton(
                    label = stringResource(R.string.preset_read),
                    modifier = Modifier.weight(1f),
                    onClick = { onApplyPreset(PRESET_READ_OPACITY, PRESET_READ_WARMTH) }
                )
                PresetButton(
                    label = stringResource(R.string.preset_night),
                    modifier = Modifier.weight(1f),
                    onClick = { onApplyPreset(PRESET_NIGHT_OPACITY, PRESET_NIGHT_WARMTH) }
                )
                PresetButton(
                    label = stringResource(R.string.preset_total),
                    modifier = Modifier.weight(1f),
                    onClick = { onApplyPreset(PRESET_TOTAL_OPACITY, PRESET_TOTAL_WARMTH) }
                )
            }
        }
    }
}

@Composable
private fun PresetButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SlidersCard(
    state: DimmerUiState,
    onBrightnessChange: (Int) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onWarmthChange: (Float) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = stringResource(R.string.sliders_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            val brightnessPercent = (state.hardwareBrightness / 255f * 100f).roundToInt()
            SliderRow(
                label = stringResource(R.string.slider_brightness_label),
                percentage = brightnessPercent,
                value = state.hardwareBrightness / 255f,
                valueRange = 0f..1f,
                contentDescription = stringResource(R.string.slider_brightness_description),
                onValueChange = { value ->
                    onBrightnessChange((value * 255f).roundToInt())
                }
            )

            if (state.autoBrightnessOverridden && !state.isAutoBrightnessEnabled) {
                Text(
                    text = stringResource(R.string.brightness_auto_overridden_notice),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            val filterPercent = (state.opacity * 100f).roundToInt()
            SliderRow(
                label = stringResource(R.string.slider_filter_label),
                percentage = filterPercent,
                value = state.opacity.coerceIn(0f, DimmerState.MAX_OPACITY),
                valueRange = 0f..DimmerState.MAX_OPACITY,
                contentDescription = stringResource(R.string.slider_filter_description),
                onValueChange = onOpacityChange
            )

            val warmthPercent = (state.warmth * 100f).roundToInt()
            SliderRow(
                label = stringResource(R.string.slider_warmth_label),
                percentage = warmthPercent,
                value = state.warmth.coerceIn(0f, 1f),
                valueRange = 0f..1f,
                contentDescription = stringResource(R.string.slider_warmth_description),
                onValueChange = onWarmthChange
            )
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    percentage: Int,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    contentDescription: String,
    onValueChange: (Float) -> Unit
) {
    val percentageText = stringResource(R.string.percentage_format, percentage)

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = percentageText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics {
                    this.contentDescription = contentDescription
                    stateDescription = percentageText
                }
        )
    }
}
