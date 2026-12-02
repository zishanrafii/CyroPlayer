package com.rafi.cyroplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Curated accent presets — spans warm/cool/neutral so every named theme has a few
 *  accents that stay readable against it, without requiring a full HSV wheel. */
private val presetAccents = listOf(
    0xFFE8A33D, 0xFFD4AF37, 0xFFFF2E9A, 0xFF00E5FF, 0xFF8FD8FF, 0xFF3A6B69,
    0xFFB5533C, 0xFF6C63FF, 0xFF4CAF50, 0xFFFF5252, 0xFFFFFFFF, 0xFF9C27B0
)

/**
 * Lets the user pick a custom accent color: a preset grid for one-tap choices, plus a
 * hex field for anything more specific. [onColorSelected] receives ARGB as a Long
 * (0xFFRRGGBB form) ready to hand to UserPreferencesRepository.setCustomAccent, or null
 * if the user taps "Use theme default" to clear the override.
 */
@Composable
fun ColorPickerDialog(
    currentArgb: Long?,
    onDismiss: () -> Unit,
    onColorSelected: (Long?) -> Unit
) {
    var hexInput by remember { mutableStateOf(currentArgb?.let { String.format("%06X", it and 0xFFFFFF) } ?: "") }
    var hexError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose accent color") },
        text = {
            Column {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    modifier = Modifier.height(120.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(presetAccents) { argb ->
                        val selected = currentArgb == argb
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.3f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    hexInput = String.format("%06X", argb and 0xFFFFFF)
                                    onColorSelected(argb)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.Black)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = {
                        hexInput = it.uppercase().filter { c -> c.isDigit() || c in 'A'..'F' }.take(6)
                        hexError = false
                    },
                    label = { Text("HEX (for example, E8A33D)") },
                    leadingIcon = { Text("#") },
                    isError = hexError,
                    supportingText = if (hexError) {
                        { Text("Enter a valid 6-digit HEX code.") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (hexInput.length == 6) {
                    val argb = 0xFF000000L or hexInput.toLong(16)
                    onColorSelected(argb)
                    onDismiss()
                } else {
                    hexError = true
                }
            }) { Text("Apply") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onColorSelected(null); onDismiss() }) { Text("Use theme default") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
