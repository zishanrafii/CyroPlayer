package com.rafi.cyroplayer.ui.components

import android.media.audiofx.PresetReverb
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rafi.cyroplayer.ui.player.PlayerViewModel

private val reverbPresets = listOf(
    "None" to PresetReverb.PRESET_NONE,
    "Small room" to PresetReverb.PRESET_SMALLROOM,
    "Medium room" to PresetReverb.PRESET_MEDIUMROOM,
    "Large room" to PresetReverb.PRESET_LARGEROOM,
    "Medium hall" to PresetReverb.PRESET_MEDIUMHALL,
    "Large hall" to PresetReverb.PRESET_LARGEHALL,
    "Plate" to PresetReverb.PRESET_PLATE
)

/** Full DSP control sheet: 10/20-band equalizer with presets, bass boost, virtualizer,
 * reverb, and volume boost — all backed by real android.media.audiofx effects. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    onDismiss: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val effects by viewModel.effectsState.collectAsState()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Equalizer", style = MaterialTheme.typography.titleLarge)
                Switch(
                    checked = effects.equalizerEnabled,
                    onCheckedChange = { viewModel.setEqualizerEnabled(it) }
                )
            }

            if (!effects.ready) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Could not initialize audio effects on this device.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(24.dp))
                return@Column
            }

            Spacer(Modifier.height(8.dp))

            // Presets row
            LazyRowPresets(
                presets = effects.presets,
                selectedIndex = effects.currentPresetIndex,
                onSelect = { viewModel.applyEqualizerPreset(it) }
            )

            Spacer(Modifier.height(16.dp))

            // Band sliders, side by side — each Slider is rotated -90° into a vertical fader.
            Row(
                modifier = Modifier.fillMaxWidth().height(220.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                effects.bands.forEach { band ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxHeight().width(40.dp)
                    ) {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Slider(
                                value = band.levelMillibel.toFloat(),
                                valueRange = band.minLevelMillibel.toFloat()..band.maxLevelMillibel.toFloat(),
                                onValueChange = { viewModel.setBandLevel(band.index, it.toInt()) },
                                modifier = Modifier
                                    .width(180.dp)
                                    .rotate(-90f)
                            )
                        }
                        Text(
                            if (band.frequencyHz >= 1000) "${band.frequencyHz / 1000}k" else "${band.frequencyHz}",
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))

            // Bass boost
            EffectToggleRow(
                title = "Bass boost",
                enabled = effects.bassBoostEnabled,
                strength = effects.bassBoostStrength,
                onEnabledChange = { viewModel.setBassBoost(it, effects.bassBoostStrength) },
                onStrengthChange = { viewModel.setBassBoost(effects.bassBoostEnabled, it) }
            )

            // Virtualizer
            EffectToggleRow(
                title = "Virtualizer (3D sound)",
                enabled = effects.virtualizerEnabled,
                strength = effects.virtualizerStrength,
                onEnabledChange = { viewModel.setVirtualizer(it, effects.virtualizerStrength) },
                onStrengthChange = { viewModel.setVirtualizer(effects.virtualizerEnabled, it) }
            )

            Spacer(Modifier.height(8.dp))
            Text("Reverb", style = MaterialTheme.typography.titleMedium)
            Column {
                reverbPresets.forEach { (label, value) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RadioButton(
                            selected = effects.reverbPreset.toInt() == value.toInt(),
                            onClick = { viewModel.setReverbPreset(value) }
                        )
                        Text(label)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Volume boost", style = MaterialTheme.typography.titleMedium)
            Slider(
                value = effects.volumeBoostMillibel.toFloat(),
                valueRange = 0f..2000f,
                onValueChange = { viewModel.setVolumeBoost(it.toInt()) }
            )
            Text(
                "+${effects.volumeBoostMillibel / 100} dB",
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun EffectToggleRow(
    title: String,
    enabled: Boolean,
    strength: Int,
    onEnabledChange: (Boolean) -> Unit,
    onStrengthChange: (Int) -> Unit
) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Switch(checked = enabled, onCheckedChange = onEnabledChange)
        }
        Slider(
            value = strength.toFloat(),
            valueRange = 0f..1000f,
            enabled = enabled,
            onValueChange = { onStrengthChange(it.toInt()) }
        )
    }
}

@Composable
private fun LazyRowPresets(presets: List<String>, selectedIndex: Short, onSelect: (Short) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(presets) { index, name ->
            FilterChip(
                selected = selectedIndex.toInt() == index,
                onClick = { onSelect(index.toShort()) },
                label = { Text(name) }
            )
        }
    }
}
