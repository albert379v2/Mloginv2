package com.albert379v2.mlogin.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.albert379v2.mlogin.browser.AutodetectFormUpdate
import com.albert379v2.mlogin.browser.DetectedProxyExit
import com.albert379v2.mlogin.browser.ProxyAutodetectRules
import com.albert379v2.mlogin.data.GeolocationSource
import com.albert379v2.mlogin.data.ProfileLocale
import com.albert379v2.mlogin.data.ProxyConfig
import com.albert379v2.mlogin.data.ProxyType
import com.albert379v2.mlogin.ui.theme.AmberProxy
import com.albert379v2.mlogin.ui.theme.CoralAlert
import com.albert379v2.mlogin.ui.theme.CyberTeal
import com.albert379v2.mlogin.ui.theme.ElevatedContainer
import com.albert379v2.mlogin.ui.theme.HairlineBorder
import com.albert379v2.mlogin.ui.theme.ObsidianBg
import com.albert379v2.mlogin.ui.theme.SlateTextMuted
import com.albert379v2.mlogin.ui.theme.SlateTextPrimary
import com.albert379v2.mlogin.ui.theme.SlateTextSecondary
import java.util.Locale

sealed interface ProxyVerifyState {
    data object Idle : ProxyVerifyState

    data class Checking(val stageLabel: String) : ProxyVerifyState

    data class Ready(
        val config: ProxyConfig,
        val protocolAutoDetected: Boolean,
        val connectivityNote: String,
        val detected: DetectedProxyExit?,
        val preview: ProxyVerifyPreview?,
        val locationWarning: String? = null
    ) : ProxyVerifyState

    data class Applied(
        val config: ProxyConfig,
        val title: String,
        val flagEmoji: String,
        val summaryLine: String,
        val connectivityNote: String
    ) : ProxyVerifyState

    data class Failed(val message: String) : ProxyVerifyState
}

data class ProxyVerifyPreview(
    val formUpdate: AutodetectFormUpdate,
    val timezoneLabel: String,
    val localeLabel: String,
    val geoLabel: String,
    val appliesGeo: Boolean
)

object ProxyVerifyFormatting {
    fun countryCodeToFlag(countryCode: String): String {
        val code = countryCode.trim().uppercase(Locale.ROOT)
        if (code.length != 2 || !code.all { it in 'A'..'Z' }) return ""
        val first = Character.toChars(0x1F1E6 + (code[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (code[1] - 'A'))
        return String(first) + String(second)
    }

    fun locationTitle(detected: DetectedProxyExit?): String {
        if (detected == null) return "Salida verificada"
        return listOf(detected.country, detected.city)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .ifBlank { "Salida verificada" }
    }

    fun extractLatencySuffix(message: String): String {
        val match = Regex("""\(\d+\s*ms\)""").find(message)
        return match?.value?.removeSurrounding("(", ")").orEmpty()
    }

    fun buildPreview(
        currentTimezoneOverride: String,
        currentLocale: ProfileLocale,
        geoSource: GeolocationSource,
        detected: DetectedProxyExit
    ): ProxyVerifyPreview {
        val update = ProxyAutodetectRules.applyToForm(
            currentTimezoneOverride = currentTimezoneOverride,
            currentLocale = currentLocale,
            detected = detected
        )
        val timezoneLabel = when {
            detected.timezone.isNotBlank() -> detected.timezone
            currentTimezoneOverride.isNotBlank() -> "$currentTimezoneOverride (sin cambios)"
            else -> "Sin datos en la salida"
        }
        val localeLabel = if (update.localeSuggested) {
            update.locale.code
        } else {
            "${currentLocale.code} (sin cambios)"
        }
        val appliesGeo = geoSource == GeolocationSource.IP_BASED &&
            update.latitude != null && update.longitude != null
        val geoLabel = when {
            appliesGeo && update.cityName.isNotBlank() -> update.cityName
            appliesGeo -> "Coordenadas de salida"
            geoSource == GeolocationSource.CUSTOM -> "Personalizada (sin cambios)"
            else -> "Sin coordenadas en la salida"
        }
        return ProxyVerifyPreview(
            formUpdate = update,
            timezoneLabel = timezoneLabel,
            localeLabel = localeLabel,
            geoLabel = geoLabel,
            appliesGeo = appliesGeo
        )
    }
}

@Composable
fun ProxyVerifySection(
    state: ProxyVerifyState,
    onVerify: () -> Unit,
    onApply: (ProxyVerifyState.Ready) -> Unit,
    onReset: () -> Unit
) {
    AnimatedContent(
        targetState = state,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "proxy_verify_state"
    ) { current ->
        when (current) {
            ProxyVerifyState.Idle -> IdleVerifyBlock(onVerify = onVerify)
            is ProxyVerifyState.Checking -> CheckingVerifyCard(stageLabel = current.stageLabel)
            is ProxyVerifyState.Ready -> ReadyVerifyCard(
                ready = current,
                onApply = { onApply(current) },
                onRetry = onVerify,
                onEdit = onReset
            )
            is ProxyVerifyState.Applied -> AppliedVerifyCard(
                applied = current,
                onReverify = onVerify
            )
            is ProxyVerifyState.Failed -> FailedVerifyCard(
                message = current.message,
                onRetry = onVerify
            )
        }
    }
}

@Composable
private fun IdleVerifyBlock(onVerify: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
            onClick = onVerify,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CyberTeal,
                contentColor = ObsidianBg
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("profile_verify_proxy_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.NetworkCheck,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Verificar proxy",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        Text(
            text = "Prueba la conexión real (HTTP / SOCKS5 / HTTPS) y prepara zona horaria, idioma y ubicación de salida para revisar antes de aplicar.",
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextMuted
        )
    }
}

@Composable
private fun CheckingVerifyCard(stageLabel: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ElevatedContainer,
        border = BorderStroke(1.dp, CyberTeal.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("proxy_verify_loading_card")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.5.dp,
                color = CyberTeal
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Verificando proxy…",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = SlateTextPrimary
                )
                Text(
                    text = stageLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
            }
        }
    }
}

@Composable
private fun ReadyVerifyCard(
    ready: ProxyVerifyState.Ready,
    onApply: () -> Unit,
    onRetry: () -> Unit,
    onEdit: () -> Unit
) {
    val flag = ready.detected?.countryCode?.let(ProxyVerifyFormatting::countryCodeToFlag).orEmpty()
    val title = ProxyVerifyFormatting.locationTitle(ready.detected)
    val latency = ProxyVerifyFormatting.extractLatencySuffix(ready.connectivityNote)
    val protocolLabel = if (ready.protocolAutoDetected) {
        "${ready.config.type.displayName} (auto)"
    } else {
        ready.config.type.displayName
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ElevatedContainer,
        border = BorderStroke(1.dp, CyberTeal.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("proxy_verify_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (flag.isNotBlank()) {
                    Text(
                        text = flag,
                        style = MaterialTheme.typography.titleMedium
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = CyberTeal,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SlateTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = ready.detected?.ip?.takeIf { it.isNotBlank() }?.let { "Salida IP: $it" }
                            ?: ready.config.summaryLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusBadge(
                    label = if (latency.isNotBlank()) "OK · $latency" else "OK",
                    accent = CyberTeal
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(label = protocolLabel, accent = AmberProxy)
                if (ready.locationWarning != null) {
                    StatusBadge(label = "Ubicación pendiente", accent = AmberProxy)
                }
            }

            ready.preview?.let { preview ->
                HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Se autocompletará en el perfil:",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted
                    )
                    PreviewMetaRow(
                        icon = Icons.Rounded.Schedule,
                        label = "Zona horaria",
                        value = preview.timezoneLabel
                    )
                    PreviewMetaRow(
                        icon = Icons.Rounded.Language,
                        label = "Idioma",
                        value = preview.localeLabel
                    )
                    PreviewMetaRow(
                        icon = Icons.Rounded.LocationOn,
                        label = "Geolocalización",
                        value = preview.geoLabel
                    )
                }
            }

            ready.locationWarning?.let { warning ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AmberProxy.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AmberProxy.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = warning,
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberProxy,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            Button(
                onClick = onApply,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberTeal,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("profile_apply_proxy_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (ready.preview != null) {
                        "Usar proxy y autocompletar"
                    } else {
                        "Usar proxy"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("profile_edit_proxy_again_button")
                ) {
                    Text(
                        text = "Seguir editando",
                        style = MaterialTheme.typography.labelMedium,
                        color = SlateTextSecondary
                    )
                }
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("profile_reverify_proxy_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = CyberTeal,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Re-verificar",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberTeal
                    )
                }
            }
        }
    }
}

@Composable
private fun AppliedVerifyCard(
    applied: ProxyVerifyState.Applied,
    onReverify: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CyberTeal.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, CyberTeal.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("proxy_verify_applied_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (applied.flagEmoji.isNotBlank()) {
                    Text(
                        text = applied.flagEmoji,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = CyberTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = applied.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = SlateTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = applied.summaryLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberTeal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusBadge(label = "Aplicado", accent = CyberTeal)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Puedes editar los campos de abajo.",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
                TextButton(
                    onClick = onReverify,
                    modifier = Modifier.testTag("profile_reverify_proxy_button")
                ) {
                    Text(
                        text = "Re-verificar",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberTeal
                    )
                }
            }
        }
    }
}

@Composable
private fun FailedVerifyCard(
    message: String,
    onRetry: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CoralAlert.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("proxy_verify_error_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = CoralAlert,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = CoralAlert,
                    modifier = Modifier.weight(1f)
                )
            }
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberTeal,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("profile_verify_proxy_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Reintentar verificación",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PreviewMetaRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = SlateTextMuted,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextMuted,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 108.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = SlateTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatusBadge(
    label: String,
    accent: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
