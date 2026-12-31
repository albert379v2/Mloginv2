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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.albert379v2.mlogin.browser.DetectedProxyExit
import com.albert379v2.mlogin.browser.IpQualityClient
import com.albert379v2.mlogin.data.GeolocationMode
import com.albert379v2.mlogin.data.GeolocationSource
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

object GeolocationRules {
    fun hasValidCoordinates(lat: Double?, lon: Double?): Boolean =
        lat != null && lon != null &&
            lat.isFinite() && lon.isFinite() &&
            lat in -90.0..90.0 && lon in -180.0..180.0

    fun parseCoordinates(latText: String, lonText: String): Result<Pair<Double, Double>> {
        val lat = latText.trim().replace(',', '.').toDoubleOrNull()
            ?: return Result.failure(IllegalArgumentException("Latitud inválida. Usa un número entre -90 y 90."))
        val lon = lonText.trim().replace(',', '.').toDoubleOrNull()
            ?: return Result.failure(IllegalArgumentException("Longitud inválida. Usa un número entre -180 y 180."))
        if (!lat.isFinite() || lat !in -90.0..90.0) {
            return Result.failure(IllegalArgumentException("La latitud debe estar entre -90 y 90."))
        }
        if (!lon.isFinite() || lon !in -180.0..180.0) {
            return Result.failure(IllegalArgumentException("La longitud debe estar entre -180 y 180."))
        }
        return Result.success(lat to lon)
    }

    fun formatCoordinates(lat: Double, lon: Double): String =
        String.format(Locale.US, "%.4f, %.4f", lat, lon)

    fun formatSummary(
        mode: GeolocationMode,
        lat: Double?,
        lon: Double?,
        hasProxy: Boolean,
        source: GeolocationSource = GeolocationSource.IP_BASED,
        cityName: String = ""
    ): String {
        val coordsOk = hasValidCoordinates(lat, lon)
        val place = cityName.trim()
        return when (mode) {
            GeolocationMode.BLOCK -> "Bloqueada"
            GeolocationMode.ALLOW -> when {
                source == GeolocationSource.IP_BASED && coordsOk -> {
                    if (place.isNotEmpty()) {
                        "Basada en IP · $place"
                    } else {
                        "Basada en IP · ${formatCoordinates(lat!!, lon!!)}"
                    }
                }
                source == GeolocationSource.IP_BASED && hasProxy ->
                    "Basada en IP · sin coords (usará GPS real)"
                source == GeolocationSource.IP_BASED ->
                    "Permitir · GPS del dispositivo"
                source == GeolocationSource.LOCATION && place.isNotEmpty() ->
                    "Permitir · $place"
                coordsOk ->
                    "Permitir · ${formatCoordinates(lat!!, lon!!)}"
                hasProxy ->
                    "Permitir · sin coordenadas (usará GPS real)"
                else ->
                    "Permitir · GPS del dispositivo"
            }
            GeolocationMode.PROMPT -> when {
                source == GeolocationSource.IP_BASED && coordsOk -> {
                    if (place.isNotEmpty()) {
                        "Basada en IP · $place"
                    } else {
                        "Basada en IP · ${formatCoordinates(lat!!, lon!!)}"
                    }
                }
                source == GeolocationSource.IP_BASED && hasProxy ->
                    "Geolocalización basada en IP"
                source == GeolocationSource.LOCATION && place.isNotEmpty() ->
                    "Preguntar · $place"
                coordsOk ->
                    "Preguntar · ${formatCoordinates(lat!!, lon!!)}"
                else ->
                    "Preguntar por sitio"
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeolocationPickerSheet(
    currentMode: GeolocationMode,
    currentSource: GeolocationSource,
    currentCityName: String,
    currentLatitude: Double?,
    currentLongitude: Double?,
    proxyConfig: ProxyConfig?,
    onDismiss: () -> Unit,
    onSaveGeo: (
        mode: GeolocationMode,
        source: GeolocationSource,
        cityName: String,
        lat: Double?,
        lon: Double?
    ) -> Unit,
    onDetectedFromIp: (DetectedProxyExit) -> String
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val hasValidProxy = proxyConfig != null &&
        proxyConfig.type != ProxyType.DIRECT &&
        proxyConfig.isConfigured
    val isDirectMode = proxyConfig != null &&
        proxyConfig.type == ProxyType.DIRECT
    val canDetect = hasValidProxy || isDirectMode

    var selectedMode by remember { mutableStateOf(currentMode) }
    var selectedSource by remember { mutableStateOf(currentSource) }
    var selectedCityName by remember { mutableStateOf(currentCityName) }
    var selectedLat by remember { mutableStateOf(currentLatitude) }
    var selectedLon by remember { mutableStateOf(currentLongitude) }
    var latText by remember {
        mutableStateOf(
            if (currentLatitude != null && currentLatitude.isFinite()) {
                String.format(Locale.US, "%.6f", currentLatitude)
            } else {
                ""
            }
        )
    }
    var lonText by remember {
        mutableStateOf(
            if (currentLongitude != null && currentLongitude.isFinite()) {
                String.format(Locale.US, "%.6f", currentLongitude)
            } else {
                ""
            }
        )
    }
    var citySearch by remember { mutableStateOf("") }
    var detecting by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackOk by remember { mutableStateOf(false) }

    val hasCoords = GeolocationRules.hasValidCoordinates(selectedLat, selectedLon)
    val filteredCities = remember(citySearch) { CityLocationCatalog.filter(citySearch) }

    fun saveAndClose() {
        if (selectedMode != GeolocationMode.BLOCK && selectedSource == GeolocationSource.CUSTOM) {
            if (latText.isNotBlank() || lonText.isNotBlank()) {
                val parsed = GeolocationRules.parseCoordinates(latText, lonText)
                if (parsed.isFailure) {
                    feedbackOk = false
                    feedback = parsed.exceptionOrNull()?.message ?: "Coordenadas inválidas."
                    return
                }
                val (lat, lon) = parsed.getOrThrow()
                selectedLat = lat
                selectedLon = lon
                selectedCityName = ""
            } else {
                selectedLat = null
                selectedLon = null
                selectedCityName = ""
            }
        }
        onSaveGeo(
            selectedMode,
            selectedSource,
            selectedCityName.trim(),
            selectedLat?.takeIf { GeolocationRules.hasValidCoordinates(it, selectedLon) },
            selectedLon?.takeIf { GeolocationRules.hasValidCoordinates(selectedLat, it) }
        )
        onDismiss()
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
                .then(
                    if (selectedSource == GeolocationSource.LOCATION && selectedMode != GeolocationMode.BLOCK) {
                        Modifier
                    } else {
                        Modifier.verticalScroll(rememberScrollState())
                    }
                )
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Geolocalización",
                style = MaterialTheme.typography.titleMedium,
                color = SlateTextPrimary
            )
            Text(
                text = "Configura la ubicación que verán los sitios web. Ajústala a tu proxy, ingresa coordenadas o elige una ciudad.",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )

            // Segmented toggle: Preguntar | Permitir | Bloquear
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
                    GeolocationMode.entries.forEach { modeOption ->
                        val selected = selectedMode == modeOption
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) HighestContainer else ObsidianBg,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    selectedMode = modeOption
                                    feedback = null
                                }
                                .testTag("geo_mode_${modeOption.name.lowercase()}")
                        ) {
                            Text(
                                text = modeOption.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) SlateTextPrimary else SlateTextMuted,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp, horizontal = 4.dp)
                            )
                        }
                    }
                }
            }

            if (selectedMode == GeolocationMode.BLOCK) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HighestContainer,
                    border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Ubicación bloqueada",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyberTeal
                        )
                        Text(
                            text = "Todos los sitios recibirán permiso denegado sin preguntar ni consultar el GPS del teléfono.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                }
            } else {
                // Segmented source toggle: Basada en IP | Manual | Ubicación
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
                        GeolocationSource.entries.forEach { sourceOption ->
                            val selected = selectedSource == sourceOption
                            val tag = when (sourceOption) {
                                GeolocationSource.IP_BASED -> "geo_source_ip_based"
                                GeolocationSource.CUSTOM -> "geo_source_manual"
                                GeolocationSource.LOCATION -> "geo_source_location"
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) HighestContainer else ObsidianBg,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        selectedSource = sourceOption
                                        feedback = null
                                    }
                                    .testTag(tag)
                            ) {
                                Text(
                                    text = sourceOption.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) SlateTextPrimary else SlateTextMuted,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp, horizontal = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (hasValidProxy && !hasCoords && selectedSource == GeolocationSource.IP_BASED) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberProxy.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, AmberProxy.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = AmberProxy,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Toca \"Detectar desde el proxy\" para fijar coordenadas aproximadas de la IP. Sin coordenadas, permitir la ubicación podría usar el GPS real del dispositivo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextPrimary
                            )
                        }
                    }
                }

                when (selectedSource) {
                    GeolocationSource.IP_BASED -> {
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
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = if (hasCoords) CyberTeal else AmberProxy,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (hasCoords) {
                                            val coords = GeolocationRules.formatCoordinates(
                                                selectedLat!!,
                                                selectedLon!!
                                            )
                                            if (selectedCityName.isNotBlank()) {
                                                "$selectedCityName · $coords"
                                            } else {
                                                "Coordenadas de IP: $coords"
                                            }
                                        } else {
                                            "Sin coordenadas detectadas todavía."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateTextPrimary
                                    )
                                }
                                Text(
                                    text = "Al abrir el perfil, o al pegar/cambiar un proxy, MLogin actualizará las coordenadas según la IP de salida (proxy o VPN).",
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
                                                        val msg = onDetectedFromIp(detected)
                                                        if (detected.hasCoordinates) {
                                                            selectedLat = detected.latitude
                                                            selectedLon = detected.longitude
                                                            selectedCityName = listOf(
                                                                detected.city,
                                                                detected.countryCode
                                                            ).filter { it.isNotBlank() }
                                                                .joinToString(", ")
                                                            latText = String.format(
                                                                Locale.US,
                                                                "%.6f",
                                                                detected.latitude
                                                            )
                                                            lonText = String.format(
                                                                Locale.US,
                                                                "%.6f",
                                                                detected.longitude
                                                            )
                                                            feedbackOk = true
                                                            feedback = msg
                                                        } else {
                                                            feedbackOk = false
                                                            feedback = "La salida no devolvió coordenadas. Elige una ciudad en Ubicación o escríbelas en Manual."
                                                        }
                                                    },
                                                    onFailure = { err ->
                                                        feedbackOk = false
                                                        val fallbackMsg = if (hasValidProxy) {
                                                            "No se pudo consultar la IP del proxy."
                                                        } else {
                                                            "No se pudo consultar la IP actual."
                                                        }
                                                        feedback = (err.message ?: fallbackMsg) +
                                                            " No se cambiaron las coordenadas."
                                                    }
                                                )
                                            }
                                        },
                                        enabled = !detecting,
                                        border = BorderStroke(1.dp, CyberTeal.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("geo_detect_from_proxy_button")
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
                                                if (hasValidProxy) "Detectar desde el proxy" else "Detectar desde mi IP actual (VPN)",
                                                color = CyberTeal
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "Configura un proxy válido o usa modo Directo para detectar coordenadas automáticamente, o usa Manual / Ubicación.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateTextSecondary
                                    )
                                }
                            }
                        }
                    }

                    GeolocationSource.CUSTOM -> {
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
                                OutlinedTextField(
                                    value = latText,
                                    onValueChange = {
                                        latText = it
                                        feedback = null
                                    },
                                    label = { Text("Latitud (-90 a 90)") },
                                    placeholder = { Text("Ej. 40.7128") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("geo_latitude_input")
                                )
                                OutlinedTextField(
                                    value = lonText,
                                    onValueChange = {
                                        lonText = it
                                        feedback = null
                                    },
                                    label = { Text("Longitud (-180 a 180)") },
                                    placeholder = { Text("Ej. -74.0060") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("geo_longitude_input")
                                )
                                OutlinedButton(
                                    onClick = {
                                        GeolocationRules.parseCoordinates(latText, lonText).fold(
                                            onSuccess = { (lat, lon) ->
                                                selectedLat = lat
                                                selectedLon = lon
                                                selectedCityName = ""
                                                feedbackOk = true
                                                feedback = "Coordenadas listas: ${GeolocationRules.formatCoordinates(lat, lon)}"
                                            },
                                            onFailure = { err ->
                                                feedbackOk = false
                                                feedback = err.message ?: "Coordenadas inválidas."
                                            }
                                        )
                                    },
                                    border = BorderStroke(1.dp, CyberTeal.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("geo_apply_manual_button")
                                ) {
                                    Text("Validar coordenadas", color = CyberTeal)
                                }
                            }
                        }
                    }

                    GeolocationSource.LOCATION -> {
                        OutlinedTextField(
                            value = citySearch,
                            onValueChange = { citySearch = it },
                            placeholder = { Text("Buscar ciudad o país (ej. Madrid, US)") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = SlateTextMuted
                                )
                            },
                            trailingIcon = {
                                if (citySearch.isNotEmpty()) {
                                    IconButton(onClick = { citySearch = "" }) {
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
                                .testTag("geo_city_search_input")
                        )

                        if (filteredCities.isEmpty()) {
                            Text(
                                text = "Ninguna ciudad coincide con \"$citySearch\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextMuted,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(filteredCities, key = { it.id }) { city ->
                                    val isSelected = selectedCityName.equals(
                                        city.shortLabel,
                                        ignoreCase = true
                                    ) && hasCoords &&
                                        kotlin.math.abs((selectedLat ?: 999.0) - city.latitude) < 0.01 &&
                                        kotlin.math.abs((selectedLon ?: 999.0) - city.longitude) < 0.01
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSelected) {
                                            CyberTeal.copy(alpha = 0.14f)
                                        } else {
                                            HighestContainer.copy(alpha = 0.6f)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) {
                                                CyberTeal.copy(alpha = 0.6f)
                                            } else {
                                                HairlineBorder.copy(alpha = 0.35f)
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedLat = city.latitude
                                                selectedLon = city.longitude
                                                selectedCityName = city.shortLabel
                                                latText = String.format(Locale.US, "%.6f", city.latitude)
                                                lonText = String.format(Locale.US, "%.6f", city.longitude)
                                                feedbackOk = true
                                                feedback = "${city.displayLabel} · ${GeolocationRules.formatCoordinates(city.latitude, city.longitude)}"
                                            }
                                            .testTag("geo_city_option_${city.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.LocationCity,
                                                contentDescription = null,
                                                tint = if (isSelected) CyberTeal else SlateTextMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = city.displayLabel,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (isSelected) CyberTeal else SlateTextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${GeolocationRules.formatCoordinates(city.latitude, city.longitude)} · ${city.timezoneId}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SlateTextMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Ciudad seleccionada",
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
                }

                if (hasCoords && selectedSource != GeolocationSource.LOCATION) {
                    OutlinedButton(
                        onClick = {
                            selectedLat = null
                            selectedLon = null
                            selectedCityName = ""
                            latText = ""
                            lonText = ""
                            feedbackOk = true
                            feedback = "Coordenadas limpiadas."
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("geo_clear_coords_button")
                    ) {
                        Text(
                            "Limpiar coordenadas",
                            color = SlateTextSecondary
                        )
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

            Button(
                onClick = { saveAndClose() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberTeal,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("geo_save_button")
            ) {
                Text("Guardar", fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
