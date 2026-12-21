package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.AppSettings
import com.example.model.EqConstants
import com.example.model.EqPresetModel
import com.example.ui.theme.LocalNeonAccents
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
    settings: AppSettings,
    presets: List<EqPresetModel>,
    onToggleEq: (Boolean) -> Unit,
    onUpdateBand: (Int, Float) -> Unit,
    onUpdateDsp: (preampDb: Float, bassBoost: Float, stereoWidth: Float) -> Unit,
    onApplyPreset: (EqPresetModel) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Row with Master Power Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Equalizador 10 Bandas",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "DSP Biquad 64-bit • Preset: ${settings.activePresetName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = accents.glowPrimary
                )
            }
            Switch(
                checked = settings.eqEnabled,
                onCheckedChange = onToggleEq,
                modifier = Modifier.testTag("eq_master_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = accents.glowPrimary
                )
            )
        }

        // Smooth Bezier Frequency Response Curve Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, accents.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CURVA DE RESPOSTA (31Hz — 16kHz)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (settings.eqEnabled) "DSP ATIVO" else "BYPASS",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.eqEnabled) accents.glowPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                FrequencyResponseCurveCanvas(
                    gainsDb = settings.eqBandsDb,
                    enabled = settings.eqEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                )
            }
        }

        // Presets Carousel + Save / Reset Buttons
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Presets de Áudio",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { onApplyPreset(EqConstants.BUILT_IN_PRESETS.first()) },
                        modifier = Modifier.testTag("eq_reset_flat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Resetar para Flat",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Flat")
                    }
                    Button(
                        onClick = { showSaveDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.glowPrimary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("eq_save_preset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = "Salvar preset personalizado",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Salvar", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(presets, key = { "${it.isBuiltIn}_${it.id}_${it.name}" }) { preset ->
                    val isSelected = settings.activePresetName == preset.name
                    FilterChip(
                        selected = isSelected,
                        onClick = { onApplyPreset(preset) },
                        label = {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        trailingIcon = if (!preset.isBuiltIn) {
                            {
                                IconButton(
                                    onClick = { onDeleteCustomPreset(preset.id) },
                                    modifier = Modifier.testTag("delete_preset_${preset.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Excluir preset ${preset.name}",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.glowPrimary.copy(alpha = 0.22f),
                            selectedLabelColor = accents.glowPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            selectedBorderColor = accents.glowPrimary
                        ),
                        modifier = Modifier.testTag("eq_preset_${preset.name}")
                    )
                }
            }
        }

        // 10-Band Vertical Faders Studio Rack
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    for (i in 0 until 10) {
                        val gain = settings.eqBandsDb.getOrElse(i) { 0f }
                        VerticalNeonBandFader(
                            label = EqConstants.BAND_LABELS[i],
                            gainDb = gain,
                            enabled = settings.eqEnabled,
                            onGainChange = { newGain -> onUpdateBand(i, newGain) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }

        // Audiophile DSP Enhancements (Pre-Amp, Bass Boost, Stereo Width)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.SurroundSound,
                        contentDescription = null,
                        tint = accents.glowPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Estágio DSP & Palco Sonoro",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                DspSliderRow(
                    title = "Pré-Amplificador (Ganho)",
                    valueLabel = String.format(Locale.getDefault(), "%+.1f dB", settings.eqPreampDb),
                    value = settings.eqPreampDb,
                    valueRange = -12f..12f,
                    enabled = settings.eqEnabled,
                    onValueChange = { onUpdateDsp(it, settings.bassBoost, settings.stereoWidth) }
                )

                DspSliderRow(
                    title = "Reforço de Graves (Sub-Bass)",
                    valueLabel = "${(settings.bassBoost * 100).roundToInt()}%",
                    value = settings.bassBoost,
                    valueRange = 0f..1f,
                    enabled = settings.eqEnabled,
                    onValueChange = { onUpdateDsp(settings.eqPreampDb, it, settings.stereoWidth) }
                )

                DspSliderRow(
                    title = "Espacialização Estéreo 3D",
                    valueLabel = "${(settings.stereoWidth * 100).roundToInt()}%",
                    value = settings.stereoWidth,
                    valueRange = 0f..1f,
                    enabled = settings.eqEnabled,
                    onValueChange = { onUpdateDsp(settings.eqPreampDb, settings.bassBoost, it) }
                )
            }
        }

        Spacer(modifier = Modifier.height(84.dp))
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Salvar Preset Personalizado") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Salve a curva atual de 10 bandas e os ajustes DSP para reutilizar em qualquer música.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = presetNameInput,
                        onValueChange = { presetNameInput = it },
                        label = { Text("Nome do Preset") },
                        placeholder = { Text("Ex: Fone Over-Ear Hi-Fi") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("preset_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (presetNameInput.isNotBlank()) {
                            onSaveCustomPreset(presetNameInput)
                            presetNameInput = ""
                            showSaveDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_save_preset_button")
                ) {
                    Text("Salvar Preset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun FrequencyResponseCurveCanvas(
    gainsDb: List<Float>,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    val primary = if (enabled) accents.glowPrimary else MaterialTheme.colorScheme.outline
    val secondary = if (enabled) accents.glowSecondary else MaterialTheme.colorScheme.outline
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        // Subtle dB reference gridlines (+12, +6, 0, -6, -12)
        for (step in -2..2) {
            val y = midY + (step / 2f) * (h * 0.42f)
            drawLine(
                color = if (step == 0) primary.copy(alpha = 0.25f) else gridColor.copy(alpha = 0.5f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (step == 0) 1.2.dp.toPx() else 0.7.dp.toPx()
            )
        }

        val points = (0 until 10).map { i ->
            val x = (i.toFloat() / 9f) * w
            val gain = gainsDb.getOrElse(i) { 0f }
            val normalized = (gain / EqConstants.MAX_GAIN_DB).coerceIn(-1f, 1f)
            val y = midY - normalized * (h * 0.42f)
            Offset(x, y)
        }

        val strokePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(strokePath)
            lineTo(w, midY)
            lineTo(0f, midY)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    primary.copy(alpha = 0.32f),
                    secondary.copy(alpha = 0.06f)
                )
            )
        )

        drawPath(
            path = strokePath,
            brush = Brush.horizontalGradient(listOf(primary, secondary, primary)),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )

        points.forEach { pt ->
            drawCircle(
                color = primary.copy(alpha = 0.3f),
                radius = 6.dp.toPx(),
                center = pt
            )
            drawCircle(
                color = secondary,
                radius = 3.dp.toPx(),
                center = pt
            )
        }
    }
}

@Composable
private fun VerticalNeonBandFader(
    label: String,
    gainDb: Float,
    enabled: Boolean,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    val activeColor = if (enabled) accents.glowPrimary else MaterialTheme.colorScheme.outline
    val secondaryColor = if (enabled) accents.glowSecondary else MaterialTheme.colorScheme.outline
    val trackBg = MaterialTheme.colorScheme.surfaceVariant
    var trackHeightPx by remember { mutableStateOf(1f) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 1.dp)
    ) {
        Text(
            text = String.format(Locale.getDefault(), "%+.0f", gainDb),
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled && kotlin.math.abs(gainDb) > 0.4f) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val frac = (1f - (change.position.y / trackHeightPx)).coerceIn(0f, 1f)
                            val mappedDb = EqConstants.MIN_GAIN_DB + frac * (EqConstants.MAX_GAIN_DB - EqConstants.MIN_GAIN_DB)
                            val snapped = (mappedDb * 2f).roundToInt() / 2f
                            onGainChange(snapped)
                        }
                    )
                }
                .testTag("eq_band_$label")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val trackW = 4.dp.toPx()
                val topPad = 8.dp.toPx()
                val bottomPad = 8.dp.toPx()
                val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val zeroY = topPad + usableH / 2f

                // Track background
                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset(centerX - trackW / 2f, topPad),
                    size = Size(trackW, usableH),
                    cornerRadius = CornerRadius(trackW, trackW)
                )

                val norm = ((gainDb - EqConstants.MIN_GAIN_DB) /
                    (EqConstants.MAX_GAIN_DB - EqConstants.MIN_GAIN_DB)).coerceIn(0f, 1f)
                val thumbY = topPad + (1f - norm) * usableH

                // Active neon segment from 0dB center line to thumb
                val segTop = minOf(zeroY, thumbY)
                val segHeight = kotlin.math.abs(thumbY - zeroY).coerceAtLeast(2.dp.toPx())
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(secondaryColor, activeColor)),
                    topLeft = Offset(centerX - trackW / 2f, segTop),
                    size = Size(trackW, segHeight),
                    cornerRadius = CornerRadius(trackW, trackW)
                )

                // Thumb glow + core
                drawCircle(
                    color = activeColor.copy(alpha = 0.30f),
                    radius = 10.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
                drawCircle(
                    color = activeColor,
                    radius = 5.5.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun DspSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    val accents = LocalNeonAccents.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) accents.glowPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = accents.glowPrimary,
                activeTrackColor = accents.glowPrimary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}
