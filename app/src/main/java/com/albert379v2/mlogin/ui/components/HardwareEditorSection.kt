package com.albert379v2.mlogin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.albert379v2.mlogin.data.CanvasMode
import com.albert379v2.mlogin.data.DevicePreset
import com.albert379v2.mlogin.data.HardwareRules
import com.albert379v2.mlogin.data.SignalMode
import com.albert379v2.mlogin.data.WebglMetaMode
import com.albert379v2.mlogin.ui.theme.AmberProxy
import com.albert379v2.mlogin.ui.theme.ChromeBlue
import com.albert379v2.mlogin.ui.theme.CyberTeal
import com.albert379v2.mlogin.ui.theme.ElevatedContainer
import com.albert379v2.mlogin.ui.theme.HairlineBorder
import com.albert379v2.mlogin.ui.theme.HighestContainer
import com.albert379v2.mlogin.ui.theme.ObsidianBg
import com.albert379v2.mlogin.ui.theme.SlateTextMuted
import com.albert379v2.mlogin.ui.theme.SlateTextPrimary
import com.albert379v2.mlogin.ui.theme.SlateTextSecondary

/**
 * GoLogin-style Hardware section limited to APIs that genuinely exist in
 * Firefox / GeckoView for Android (no deviceMemory, userAgentData, battery,
 * network info, or WebGPU toggles).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HardwareEditorSection(
    devicePreset: DevicePreset,
    antiFingerprint: Boolean,
    fingerprintSeed: Int,
    canvasMode: CanvasMode,
    webglImageMode: SignalMode,
    webglMetaMode: WebglMetaMode,
    audioMode: SignalMode,
    cpuCoresOverride: Int,
    customWebglVendor: String,
    customWebglRenderer: String,
    screenWidthOverride: Int,
    screenHeightOverride: Int,
    pixelRatioOverride: Float,
    onCanvasModeChange: (CanvasMode) -> Unit,
    onWebglImageModeChange: (SignalMode) -> Unit,
    onWebglMetaModeChange: (WebglMetaMode) -> Unit,
    onAudioModeChange: (SignalMode) -> Unit,
    onCpuCoresChange: (Int) -> Unit,
    onCustomWebglVendorChange: (String) -> Unit,
    onCustomWebglRendererChange: (String) -> Unit,
    onScreenOptionChange: (width: Int, height: Int, ratio: Float) -> Unit,
    onRegenerateSeed: () -> Unit
) {
    val active = antiFingerprint && devicePreset != DevicePreset.NATIVE
    val effectiveCpu = if (cpuCoresOverride > 0) cpuCoresOverride else devicePreset.hardwareConcurrency
    val effectiveVendor = if (webglMetaMode == WebglMetaMode.REAL) {
        "Nativo del dispositivo"
    } else {
        customWebglVendor.trim().ifEmpty { devicePreset.webglVendor }.ifEmpty { "Nativo" }
    }
    val effectiveRenderer = if (webglMetaMode == WebglMetaMode.REAL) {
        "Nativo del dispositivo"
    } else {
        HardwareRules.formatFirefoxRenderer(
            customWebglRenderer.trim().ifEmpty { devicePreset.webglRenderer }
        ).ifEmpty { "Nativo" }
    }
    val effectiveScreen = when {
        HardwareRules.isRealScreen(screenWidthOverride, screenHeightOverride, pixelRatioOverride) ->
            "Nativa del dispositivo"
        screenWidthOverride > 0 && screenHeightOverride > 0 && pixelRatioOverride > 0f ->
            "${screenWidthOverride}×${screenHeightOverride} @ ${pixelRatioOverride}"
        devicePreset.screenWidth > 0 && devicePreset.screenHeight > 0 ->
            "${devicePreset.screenWidth}×${devicePreset.screenHeight} @ ${devicePreset.pixelRatio}"
        else -> "Nativa del dispositivo"
    }
    val selectedScreenId = HardwareRules.selectedScreenOptionId(
        screenWidthOverride,
        screenHeightOverride,
        pixelRatioOverride
    )

    if (!active) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = ObsidianBg,
            border = BorderStroke(1.dp, AmberProxy.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (devicePreset == DevicePreset.NATIVE) {
                    "Con el preset Nativo se usa el hardware real de Firefox. Elige un modelo en Navegador para aplicar estos ajustes."
                } else {
                    "La protección de huella está apagada en Navegador: estos valores se guardan pero no se aplican hasta activarla."
                },
                style = MaterialTheme.typography.bodySmall,
                color = AmberProxy,
                modifier = Modifier.padding(12.dp)
            )
        }
    }

    // Live hardware summary
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = ObsidianBg,
        border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.8f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = CyberTeal,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Perfil de hardware efectivo",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberTeal
                )
            }
            Text(
                text = "CPU: ${if (effectiveCpu > 0) "$effectiveCpu núcleos" else "Nativa"} · Pantalla: $effectiveScreen",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextPrimary
            )
            Text(
                text = if (webglMetaMode == WebglMetaMode.REAL) {
                    "WebGL: Nativo del dispositivo"
                } else {
                    "WebGL: $effectiveVendor · $effectiveRenderer"
                },
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    // Canvas mode
    Text("Canvas", style = MaterialTheme.typography.labelMedium, color = SlateTextPrimary)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CanvasMode.entries.forEach { mode ->
            FilterChip(
                selected = canvasMode == mode,
                onClick = { onCanvasModeChange(mode) },
                label = { Text(mode.displayName, style = MaterialTheme.typography.labelSmall) },
                colors = hardwareChipColors(selectedAccent = if (mode == CanvasMode.REAL) CyberTeal else ChromeBlue),
                modifier = Modifier.testTag("hw_canvas_${mode.name.lowercase()}")
            )
        }
    }
    Text(
        text = "Recomendado: Real. El ruido artificial en Canvas suele ser más fácil de detectar en Android.",
        style = MaterialTheme.typography.labelSmall,
        color = SlateTextMuted
    )

    HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))

    // WebGL image mode
    Text("WebGL imagen", style = MaterialTheme.typography.labelMedium, color = SlateTextPrimary)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SignalMode.entries.forEach { mode ->
            FilterChip(
                selected = webglImageMode == mode,
                onClick = { onWebglImageModeChange(mode) },
                label = { Text(mode.displayName, style = MaterialTheme.typography.labelSmall) },
                colors = hardwareChipColors(selectedAccent = if (mode == SignalMode.REAL) CyberTeal else ChromeBlue),
                modifier = Modifier.testTag("hw_webgl_image_${mode.name.lowercase()}")
            )
        }
    }

    // WebGL metadata mode
    Text("WebGL metadata (Vendor / Renderer)", style = MaterialTheme.typography.labelMedium, color = SlateTextPrimary)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        WebglMetaMode.entries.forEach { mode ->
            FilterChip(
                selected = webglMetaMode == mode,
                onClick = { onWebglMetaModeChange(mode) },
                label = { Text(mode.displayName, style = MaterialTheme.typography.labelSmall) },
                colors = hardwareChipColors(selectedAccent = if (mode == WebglMetaMode.REAL) CyberTeal else ChromeBlue),
                modifier = Modifier.testTag("hw_webgl_meta_${mode.name.lowercase()}")
            )
        }
    }
    if (webglMetaMode == WebglMetaMode.MASK) {
        Text(
            text = "Firefox reporta «, or similar» en RENDERER y UNMASKED_RENDERER_WEBGL; MLogin lo sincroniza automáticamente en ambos.",
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextMuted
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HardwareRules.GPU_PRESETS.forEach { (vendor, renderer) ->
                AssistChip(
                    onClick = {
                        onCustomWebglVendorChange(vendor)
                        onCustomWebglRendererChange(renderer)
                    },
                    label = { Text(renderer, style = MaterialTheme.typography.labelSmall) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = ElevatedContainer,
                        labelColor = SlateTextSecondary
                    )
                )
            }
        }
        OutlinedTextField(
            value = customWebglVendor,
            onValueChange = onCustomWebglVendorChange,
            label = { Text("Vendor personalizado (vacío = ${devicePreset.webglVendor.ifEmpty { "preset" }})") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hw_webgl_vendor_input")
        )
        OutlinedTextField(
            value = customWebglRenderer,
            onValueChange = onCustomWebglRendererChange,
            label = { Text("Renderer personalizado (vacío = ${devicePreset.webglRenderer.ifEmpty { "preset" }})") },
            singleLine = true,
            supportingText = {
                if (customWebglRenderer.isNotBlank()) {
                    Text(
                        "Se enviará como: ${HardwareRules.formatFirefoxRenderer(customWebglRenderer)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hw_webgl_renderer_input")
        )
    }

    HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))

    // Audio mode
    Text("Audio (AudioBuffer)", style = MaterialTheme.typography.labelMedium, color = SlateTextPrimary)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SignalMode.entries.forEach { mode ->
            FilterChip(
                selected = audioMode == mode,
                onClick = { onAudioModeChange(mode) },
                label = { Text(mode.displayName, style = MaterialTheme.typography.labelSmall) },
                colors = hardwareChipColors(selectedAccent = if (mode == SignalMode.REAL) CyberTeal else ChromeBlue),
                modifier = Modifier.testTag("hw_audio_${mode.name.lowercase()}")
            )
        }
    }

    // CPU cores
    Text("Núcleos de CPU", style = MaterialTheme.typography.labelMedium, color = SlateTextPrimary)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        HardwareRules.CPU_OPTIONS.forEach { cores ->
            val label = if (cores == 0) {
                "Preset (${if (devicePreset.hardwareConcurrency > 0) devicePreset.hardwareConcurrency else "real"})"
            } else {
                "$cores"
            }
            FilterChip(
                selected = cpuCoresOverride == cores,
                onClick = { onCpuCoresChange(cores) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                colors = hardwareChipColors(selectedAccent = ChromeBlue),
                modifier = Modifier.testTag("hw_cpu_$cores")
            )
        }
    }

    // Screen resolution & DPR
    Text("Resolución y DPR", style = MaterialTheme.typography.labelMedium, color = SlateTextPrimary)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        HardwareRules.SCREEN_OPTIONS.forEach { opt ->
            FilterChip(
                selected = selectedScreenId == opt.id,
                onClick = { onScreenOptionChange(opt.width, opt.height, opt.pixelRatio) },
                label = { Text(opt.label, style = MaterialTheme.typography.labelSmall) },
                colors = hardwareChipColors(selectedAccent = ChromeBlue),
                modifier = Modifier.testTag("hw_screen_${opt.id}")
            )
        }
    }

    HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))

    // Seed regeneration
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Semilla de ruido: #$fingerprintSeed",
                style = MaterialTheme.typography.labelMedium,
                color = SlateTextPrimary
            )
            Text(
                text = "Afecta solo a Canvas, WebGL imagen o Audio en modo Ruido",
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextMuted
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
            onClick = onRegenerateSeed,
            modifier = Modifier.testTag("hw_regenerate_seed_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = CyberTeal,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Nueva", color = SlateTextPrimary)
        }
    }

    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Solo parámetros compatibles con Firefox Android (se omiten RAM/deviceMemory, userAgentData, batería, red y WebGPU porque no existen en Gecko).",
        style = MaterialTheme.typography.labelSmall,
        color = SlateTextMuted
    )
}

@Composable
private fun hardwareChipColors(selectedAccent: androidx.compose.ui.graphics.Color) =
    FilterChipDefaults.filterChipColors(
        containerColor = HighestContainer,
        labelColor = SlateTextSecondary,
        selectedContainerColor = selectedAccent.copy(alpha = 0.2f),
        selectedLabelColor = selectedAccent
    )
