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
import androidx.compose.material.icons.rounded.Language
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.albert379v2.mlogin.browser.DetectedProxyExit
import com.albert379v2.mlogin.browser.IpQualityClient
import com.albert379v2.mlogin.data.ProfileLocale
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
import java.util.Locale

object LanguageRules {
    fun filter(rawQuery: String, source: List<ProfileLocale> = ProfileLocale.entries): List<ProfileLocale> {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return source
        return source.filter { loc ->
            loc.displayLabel.lowercase(Locale.ROOT).contains(q) ||
                loc.code.lowercase(Locale.ROOT).contains(q) ||
                loc.name.lowercase(Locale.ROOT).contains(q)
        }
    }

    fun formatSummary(locale: ProfileLocale, fromIp: Boolean): String =
        if (fromIp) {
            "Basado en IP · ${locale.code}"
        } else {
            "${locale.displayLabel} (${locale.code})"
        }
}

private enum class LanguageSheetMode { IP_BASED, CUSTOM }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePickerSheet(
    currentLocale: ProfileLocale,
    currentFromIp: Boolean,
    proxyConfig: ProxyConfig?,
    onDismiss: () -> Unit,
    onSave: (locale: ProfileLocale, fromIp: Boolean) -> Unit,
    onDetectedFromIp: (DetectedProxyExit) -> Pair<ProfileLocale?, String>
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val hasValidProxy = proxyConfig != null &&
        proxyConfig.type != ProxyType.DIRECT &&
        proxyConfig.isConfigured
    val isDirectMode = proxyConfig != null &&
        proxyConfig.type == ProxyType.DIRECT
    val canDetect = hasValidProxy || isDirectMode

    var mode by remember {
        mutableStateOf(if (currentFromIp) LanguageSheetMode.IP_BASED else LanguageSheetMode.CUSTOM)
    }
    var selectedLocale by remember { mutableStateOf(currentLocale) }
    var search by remember { mutableStateOf("") }
    var detecting by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackOk by remember { mutableStateOf(false) }

    val filtered = remember(search) { LanguageRules.filter(search) }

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
                text = "Idiomas",
                style = MaterialTheme.typography.titleMedium,
                color = SlateTextPrimary
            )
            Text(
                text = "Define el idioma y la cabecera Accept-Language que verán los sitios web. En modo Basado en IP se sincronizará automáticamente al abrir el perfil (con proxy o VPN).",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )

            // Segmented mode toggle: Basado en IP | Personalizado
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
                    val ipSelected = mode == LanguageSheetMode.IP_BASED
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (ipSelected) HighestContainer else ObsidianBg,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                mode = LanguageSheetMode.IP_BASED
                                feedback = null
                            }
                            .testTag("lang_mode_ip_based")
                    ) {
                        Text(
                            text = "Basado en IP",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (ipSelected) SlateTextPrimary else SlateTextMuted,
                            fontWeight = if (ipSelected) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 8.dp)
                        )
                    }
                    val customSelected = mode == LanguageSheetMode.CUSTOM
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (customSelected) HighestContainer else ObsidianBg,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                mode = LanguageSheetMode.CUSTOM
                                feedback = null
                            }
                            .testTag("lang_mode_custom")
                    ) {
                        Text(
                            text = "Personalizado",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (customSelected) SlateTextPrimary else SlateTextMuted,
                            fontWeight = if (customSelected) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 8.dp)
                        )
                    }
                }
            }

            if (mode == LanguageSheetMode.IP_BASED) {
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
                                imageVector = Icons.Rounded.Language,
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
                            text = "Idioma resuelto actual: ${selectedLocale.displayLabel} (${selectedLocale.code})",
                            style = MaterialTheme.typography.labelMedium,
                            color = SlateTextSecondary
                        )
                        Text(
                            text = "Al abrir o iniciar el perfil, MLogin actualizará el idioma automáticamente según la IP de salida de ese momento.",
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
                                                val (suggested, msg) = onDetectedFromIp(detected)
                                                if (suggested != null) {
                                                    selectedLocale = suggested
                                                    feedbackOk = true
                                                } else {
                                                    feedbackOk = false
                                                }
                                                feedback = msg
                                            },
                                            onFailure = { err ->
                                                feedbackOk = false
                                                val sourceLabel = if (hasValidProxy) {
                                                    "No se pudo consultar la IP del proxy."
                                                } else {
                                                    "No se pudo consultar la IP actual."
                                                }
                                                feedback = (err.message ?: sourceLabel) +
                                                    " No se cambió el idioma."
                                            }
                                        )
                                    }
                                },
                                enabled = !detecting,
                                border = BorderStroke(1.dp, CyberTeal.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lang_detect_from_proxy_button")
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
                                        if (hasValidProxy) "Detectar idioma desde el proxy" else "Detectar idioma desde mi IP actual (VPN)",
                                        color = CyberTeal
                                    )
                                }
                            }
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
                    placeholder = { Text("Buscar idioma o código (ej. de-DE)") },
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
                        .testTag("lang_search_input")
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = "Ningún idioma coincide con \"$search\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextMuted,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered, key = { it.code }) { loc ->
                            val selected = selectedLocale == loc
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
                                        selectedLocale = loc
                                    }
                                    .testTag("lang_option_${loc.code}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = loc.code,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) CyberTeal else SlateTextSecondary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = loc.displayLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (selected) CyberTeal else SlateTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Seleccionado",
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

            Button(
                onClick = {
                    onSave(selectedLocale, mode == LanguageSheetMode.IP_BASED)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberTeal,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("lang_save_button")
            ) {
                Text("Guardar", fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
