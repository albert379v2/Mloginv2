package com.albert379v2.mlogin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.albert379v2.mlogin.browser.DetectedProxyExit
import com.albert379v2.mlogin.browser.IpQualityClient
import com.albert379v2.mlogin.data.ProxyConfig
import com.albert379v2.mlogin.data.ProxyType
import com.albert379v2.mlogin.ui.theme.AmberProxy
import com.albert379v2.mlogin.ui.theme.CoralAlert
import com.albert379v2.mlogin.ui.theme.CyberTeal
import com.albert379v2.mlogin.ui.theme.HairlineBorder
import com.albert379v2.mlogin.ui.theme.HighestContainer
import com.albert379v2.mlogin.ui.theme.MidnightSurface
import com.albert379v2.mlogin.ui.theme.ObsidianBg
import com.albert379v2.mlogin.ui.theme.SlateTextMuted
import com.albert379v2.mlogin.ui.theme.SlateTextPrimary
import com.albert379v2.mlogin.ui.theme.SlateTextSecondary
import kotlinx.coroutines.launch
import java.util.TimeZone
import kotlin.math.abs

data class TimezoneOption(
    val id: String,
    val displayName: String,
    val offsetLabel: String,
    val offsetMinutes: Int
) {
    val fullLabel: String get() = "$offsetLabel $displayName"
}

/**
 * Pure catalog helper for listing, formatting, sorting, and searching IANA
 * timezones with current UTC offsets (e.g. "-05:00 America, New York").
 */
object TimezoneCatalog {
    private val allowedRegions = setOf(
        "Africa", "America", "Antarctica", "Arctic",
        "Asia", "Atlantic", "Australia", "Europe",
        "Indian", "Pacific"
    )

    fun formatOffset(offsetMinutes: Int): String {
        val sign = if (offsetMinutes >= 0) "+" else "-"
        val total = abs(offsetMinutes)
        val hours = total / 60
        val minutes = total % 60
        return "%s%02d:%02d".format(sign, hours, minutes)
    }

    fun formatDisplayName(id: String): String =
        if (id == "UTC") {
            "UTC"
        } else {
            id.replace("/", ", ").replace("_", " ")
        }

    fun buildOptions(referenceTimeMs: Long = System.currentTimeMillis()): List<TimezoneOption> {
        val canonicalIds = TimeZone.getAvailableIDs()
            .asSequence()
            .filter { id ->
                id == "UTC" || (
                    id.contains('/') &&
                        id.substringBefore('/') in allowedRegions &&
                        !id.contains("SystemV") &&
                        !id.contains("Etc/")
                    )
            }
            .distinct()
            .toList()

        return canonicalIds.map { id ->
            val offsetMin = TimeZone.getTimeZone(id).getOffset(referenceTimeMs) / 60_000
            TimezoneOption(
                id = id,
                displayName = formatDisplayName(id),
                offsetLabel = formatOffset(offsetMin),
                offsetMinutes = offsetMin
            )
        }.sortedWith(
            compareBy<TimezoneOption> { it.offsetMinutes }
                .thenBy { it.displayName.lowercase() }
        )
    }

    fun filter(options: List<TimezoneOption>, rawQuery: String): List<TimezoneOption> {
        val query = rawQuery.trim()
        if (query.isEmpty()) return options
        return options.filter { opt ->
            opt.id.contains(query, ignoreCase = true) ||
                opt.displayName.contains(query, ignoreCase = true) ||
                opt.offsetLabel.contains(query, ignoreCase = true)
        }
    }

    fun formatSummary(
        timezoneId: String,
        referenceTimeMs: Long = System.currentTimeMillis()
    ): String {
        val trimmed = timezoneId.trim()
        if (trimmed.isEmpty()) return "Sistema (sin override)"
        val tz = TimeZone.getTimeZone(trimmed)
        // getTimeZone silently returns GMT for unknown IDs.
        if (tz.id == "GMT" && !trimmed.equals("GMT", ignoreCase = true) &&
            !trimmed.equals("UTC", ignoreCase = true)
        ) {
            return trimmed
        }
        val offsetMin = tz.getOffset(referenceTimeMs) / 60_000
        return "${formatOffset(offsetMin)} ${formatDisplayName(trimmed)}"
    }

    fun formatModeSummary(
        timezoneId: String,
        fromIp: Boolean,
        hasProxy: Boolean = false,
        referenceTimeMs: Long = System.currentTimeMillis()
    ): String {
        val trimmed = timezoneId.trim()
        return when {
            fromIp && trimmed.isNotEmpty() ->
                "Basada en IP · ${formatSummary(trimmed, referenceTimeMs)}"
            fromIp ->
                "Basada en IP · pendiente de detectar"
            trimmed.isEmpty() && hasProxy ->
                "Sin fijar (usa sistema · toca para detectar del proxy)"
            else -> formatSummary(trimmed, referenceTimeMs)
        }
    }
}

private enum class TimezoneMode { IP_BASED, CUSTOM }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimezonePickerSheet(
    currentTimezone: String,
    currentFromIp: Boolean,
    proxyConfig: ProxyConfig?,
    onDismiss: () -> Unit,
    onSave: (timezone: String, fromIp: Boolean) -> Unit,
    onDetectedFromIp: (DetectedProxyExit) -> String
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val allOptions = remember { TimezoneCatalog.buildOptions() }
    var mode by remember {
        mutableStateOf(
            if (currentFromIp) TimezoneMode.IP_BASED else TimezoneMode.CUSTOM
        )
    }
    var selectedTimezone by remember { mutableStateOf(currentTimezone) }
    var search by remember { mutableStateOf("") }
    var detecting by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackOk by remember { mutableStateOf(false) }

    val filtered = remember(allOptions, search) {
        TimezoneCatalog.filter(allOptions, search)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MidnightSurface,
        contentColor = SlateTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Zona horaria",
                style = MaterialTheme.typography.titleMedium,
                color = SlateTextPrimary
            )
            Text(
                text = "Define la zona horaria que verán los sitios web. En modo Basada en IP se sincronizará automáticamente al abrir el perfil (con proxy o VPN).",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )

            // Segmented mode toggle: Basada en IP | Personalizada
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianBg,
                border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val ipSelected = mode == TimezoneMode.IP_BASED
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (ipSelected) HighestContainer else ObsidianBg,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { mode = TimezoneMode.IP_BASED }
                            .testTag("tz_mode_ip_based")
                    ) {
                        Text(
                            text = "Basada en IP",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (ipSelected) SlateTextPrimary else SlateTextMuted,
                            fontWeight = if (ipSelected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(vertical = 12.dp, horizontal = 8.dp)
                        )
                    }
                    val customSelected = mode == TimezoneMode.CUSTOM
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (customSelected) HighestContainer else ObsidianBg,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { mode = TimezoneMode.CUSTOM }
                            .testTag("tz_mode_custom")
                    ) {
                        Text(
                            text = "Personalizada",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (customSelected) SlateTextPrimary else SlateTextMuted,
                            fontWeight = if (customSelected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(vertical = 12.dp, horizontal = 8.dp)
                        )
                    }
                }
            }

            if (mode == TimezoneMode.IP_BASED) {
                val hasValidProxy = proxyConfig != null &&
                    proxyConfig.type != ProxyType.DIRECT &&
                    proxyConfig.isConfigured
                val isDirectMode = proxyConfig != null &&
                    proxyConfig.type == ProxyType.DIRECT
                val canDetect = hasValidProxy || isDirectMode

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HighestContainer,
                    border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = if (canDetect) CyberTeal else AmberProxy,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = when {
                                    hasValidProxy -> "Proxy activo: ${proxyConfig.summaryLabel()}"
                                    isDirectMode -> "Modo Directo (detecta tu IP actual / VPN)"
                                    else -> "Proxy incompleto: completa host y puerto para detectar."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextPrimary
                            )
                        }
                        Text(
                            text = if (selectedTimezone.isBlank()) {
                                "Zona actual: pendiente de detectar al abrir el perfil"
                            } else {
                                "Zona actual: ${TimezoneCatalog.formatSummary(selectedTimezone)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = SlateTextSecondary
                        )
                        Text(
                            text = "Al abrir o iniciar el perfil, MLogin actualizará la zona horaria según la IP de salida de ese momento.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextMuted
                        )
                        if (canDetect) {
                            OutlinedButton(
                                onClick = {
                                    detecting = true
                                    feedback = null
                                    scope.launch {
                                        val res = if (hasValidProxy) {
                                            IpQualityClient.fetchExit(proxyConfig)
                                        } else {
                                            IpQualityClient.fetchExitDirect()
                                        }
                                        detecting = false
                                        res.fold(
                                            onSuccess = { detected ->
                                                if (detected.timezone.isNotBlank()) {
                                                    selectedTimezone = detected.timezone
                                                }
                                                feedbackOk = true
                                                feedback = onDetectedFromIp(detected)
                                            },
                                            onFailure = { err ->
                                                feedbackOk = false
                                                val sourceLabel = if (hasValidProxy) {
                                                    "No se pudo consultar la IP del proxy."
                                                } else {
                                                    "No se pudo consultar la IP actual."
                                                }
                                                feedback = (err.message ?: sourceLabel) +
                                                    " No se cambió la zona."
                                            }
                                        )
                                    }
                                },
                                enabled = !detecting,
                                border = BorderStroke(1.dp, CyberTeal.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tz_detect_from_proxy_button")
                            ) {
                                if (detecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = CyberTeal
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        if (hasValidProxy) "Detectando desde el proxy…" else "Detectando IP actual…",
                                        color = CyberTeal
                                    )
                                } else {
                                    Text(
                                        if (hasValidProxy) "Detectar zona desde el proxy" else "Detectar zona desde mi IP actual (VPN)",
                                        color = CyberTeal
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = {
                                onSave(selectedTimezone, true)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberTeal,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("tz_save_ip_based_button")
                        ) {
                            Text("Guardar basada en IP", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = {
                                onSave("", false)
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tz_use_system_button")
                        ) {
                            Text(
                                "Usar zona del sistema (sin override)",
                                color = SlateTextSecondary
                            )
                        }
                        feedback?.let { msg ->
                            val accent = if (feedbackOk) CyberTeal else CoralAlert
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (feedbackOk) {
                                        Icons.Rounded.Check
                                    } else {
                                        Icons.Rounded.ErrorOutline
                                    },
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accent
                                )
                            }
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Buscar ciudad, región o -05:00") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = SlateTextMuted
                        )
                    },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Limpiar búsqueda",
                                    tint = SlateTextMuted
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tz_search_input")
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = "Ninguna zona horaria coincide con \"$search\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextMuted,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered, key = { it.id }) { option ->
                            val selected = currentTimezone.trim()
                                .equals(option.id, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) {
                                    CyberTeal.copy(alpha = 0.14f)
                                } else {
                                    HighestContainer.copy(alpha = 0.6f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) {
                                        CyberTeal.copy(alpha = 0.6f)
                                    } else {
                                        HairlineBorder.copy(alpha = 0.35f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSave(option.id, false)
                                        onDismiss()
                                    }
                                    .testTag("tz_option_${option.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = option.offsetLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) CyberTeal else SlateTextSecondary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = option.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (selected) CyberTeal else SlateTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Seleccionada",
                                            tint = CyberTeal,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
