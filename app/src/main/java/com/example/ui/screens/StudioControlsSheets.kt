package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ColorSwatch
import com.example.model.CvParameters
import kotlin.math.roundToInt

private val CURATED_PIGMENT_HEXES = listOf(
    "#D9533F", "#E87A5D", "#F4A261", "#F5CB42", "#E9C46A", "#C68B50",
    "#8D5524", "#D64545", "#E57399", "#9C92C4", "#6B5B95", "#2E547E",
    "#216180", "#4A90D9", "#8FC1E3", "#62B6CB", "#247B73", "#1F857D",
    "#4EA87E", "#70AE77", "#A3C962", "#EAE4D7", "#8B93A3", "#2A2E38"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CvTuneBottomSheet(
    params: CvParameters,
    regionCount: Int,
    onUpdate: (CvParameters, Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var localThreshold by remember(params.inkThresholdOffset) { mutableStateOf(params.inkThresholdOffset) }
    var localOpacity by remember(params.fillOpacity) { mutableStateOf(params.fillOpacity) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Computer Vision Settings",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$regionCount enclosed regions detected",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("cv_reset_button")
                ) {
                    Text(stringResource(R.string.action_reset))
                }
            }

            // Ink Threshold Slider (re-segments on release)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Ink Line Sensitivity", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${(localThreshold * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Text(
                    text = "Lower values pick up fainter pencil/print lines; higher reduces shadows.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = localThreshold,
                    onValueChange = { localThreshold = it },
                    onValueChangeFinished = {
                        onUpdate(params.copy(inkThresholdOffset = localThreshold), true)
                    },
                    valueRange = 0.06f..0.28f,
                    modifier = Modifier.testTag("cv_threshold_slider")
                )
            }

            // Morphological Gap Closing Radius
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Gap Sealing (Morphological Close)", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Off", 1 to "Standard", 2 to "Strong").forEach { (radius, label) ->
                        FilterChip(
                            selected = params.gapCloseRadius == radius,
                            onClick = {
                                if (params.gapCloseRadius != radius) {
                                    onUpdate(params.copy(gapCloseRadius = radius), true)
                                }
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("cv_gap_chip_$radius")
                        )
                    }
                }
            }

            // Paint Opacity
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Paint Opacity", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${(localOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Slider(
                    value = localOpacity,
                    onValueChange = { localOpacity = it },
                    onValueChangeFinished = {
                        onUpdate(params.copy(fillOpacity = localOpacity), false)
                    },
                    valueRange = 0.45f..1.0f,
                    modifier = Modifier.testTag("cv_opacity_slider")
                )
            }

            // Toggles
            CvToggleRow(
                title = "Preserve ink outlines",
                subtitle = "Keep dark border lines crisp over painted regions",
                checked = params.preserveInkLines,
                onCheckedChange = { onUpdate(params.copy(preserveInkLines = it), false) }
            )
            CvToggleRow(
                title = "Hide printed numbers",
                subtitle = "Erase small isolated digits inside painted shapes",
                checked = params.hidePrintedNumbers,
                onCheckedChange = { onUpdate(params.copy(hidePrintedNumbers = it), false) }
            )
            CvToggleRow(
                title = "Show detected number pins",
                subtitle = "Display seed positions matched by vision analysis",
                checked = params.showRegionPins,
                onCheckedChange = { onUpdate(params.copy(showRegionPins = it), false) }
            )

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("cv_done_button")
            ) {
                Text("Done")
            }
        }
    }
}

@Composable
private fun CvToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun SwatchEditorDialog(
    swatch: ColorSwatch,
    onApply: (Int, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(swatch) { mutableStateOf(swatch.name) }
    var hex by remember(swatch) { mutableStateOf(swatch.hexColor) }
    val previewColor = Color(ColorSwatch.parseSafeColor(hex))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(previewColor)
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                )
                Text(
                    text = "Edit Color #${swatch.number}",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Color Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("swatch_name_input")
                )
                OutlinedTextField(
                    value = hex,
                    onValueChange = { hex = it.take(7) },
                    label = { Text("Hex Code") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("swatch_hex_input")
                )
                Text(
                    text = "Quick Gouache Swatches",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                ) {
                    items(CURATED_PIGMENT_HEXES) { presetHex ->
                        val isSelected = hex.equals(presetHex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(ColorSwatch.parseSafeColor(presetHex)))
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0x33000000),
                                    shape = CircleShape
                                )
                                .clickable { hex = presetHex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(swatch.number, name, hex) },
                modifier = Modifier.testTag("swatch_apply_button")
            ) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
