package com.albert379v2.mlogin.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.albert379v2.mlogin.browser.IpQualityClient
import com.albert379v2.mlogin.browser.ProfileIpSyncRules
import com.albert379v2.mlogin.browser.ProxyAutodetectRules
import com.albert379v2.mlogin.browser.ProxyTester
import kotlinx.coroutines.Job
import com.albert379v2.mlogin.data.CanvasMode
import com.albert379v2.mlogin.data.DevicePreset
import com.albert379v2.mlogin.data.GeolocationMode
import com.albert379v2.mlogin.data.GeolocationSource
import com.albert379v2.mlogin.data.HardwareRules
import com.albert379v2.mlogin.data.NewTabProfileConfig
import com.albert379v2.mlogin.data.ProfileEntity
import com.albert379v2.mlogin.data.ProfileLocale
import com.albert379v2.mlogin.data.ProfileOrganization
import com.albert379v2.mlogin.data.SignalMode
import com.albert379v2.mlogin.data.TabEntity
import com.albert379v2.mlogin.data.WebglMetaMode
import com.albert379v2.mlogin.data.ProfileSettingsRules
import com.albert379v2.mlogin.data.ProxyConfig
import com.albert379v2.mlogin.data.ProxyType
import com.albert379v2.mlogin.data.SavedProxyEntity
import com.albert379v2.mlogin.data.SearchEngine
import com.albert379v2.mlogin.data.TabProfileEntity
import com.albert379v2.mlogin.ui.theme.AmberProxy
import com.albert379v2.mlogin.ui.theme.ChromeBlue
import com.albert379v2.mlogin.ui.theme.CoralAlert
import com.albert379v2.mlogin.ui.theme.CyberTeal
import com.albert379v2.mlogin.ui.theme.ElevatedContainer
import com.albert379v2.mlogin.ui.theme.HairlineBorder
import com.albert379v2.mlogin.ui.theme.HighestContainer
import com.albert379v2.mlogin.ui.theme.MidnightSurface
import com.albert379v2.mlogin.ui.theme.ObsidianBg
import com.albert379v2.mlogin.ui.theme.OnChromeBlue
import com.albert379v2.mlogin.ui.theme.SlateTextMuted
import com.albert379v2.mlogin.ui.theme.SlateTextPrimary
import com.albert379v2.mlogin.ui.theme.SlateTextSecondary
import kotlinx.coroutines.launch
import kotlin.random.Random

private enum class EditorSection(val title: String) {
    HUB("Perfil"),
    SUMMARY("Resumen"),
    PROXY("Proxy y ubicación"),
    BROWSER("Navegador"),
    HARDWARE("Hardware"),
    STORAGE("Almacenamiento"),
    HISTORY("Historial")
}

/**
 * Editor de perfil por secciones (rediseño PR 2, layout inspirado en
 * GoLogin): arriba nombre, proxy y carpeta; debajo las secciones con su
 * valor resumido; Guardar grande abajo. Sirve para crear ([tab] null) y
 * editar, reutilizando la misma validación y componentes de antes
 * (banco de proxies, probar proxy, autodetect desde el proxy).
 *
 * Solo ajustes reales: WebRTC y DNS se muestran como estado de solo
 * lectura, sin interruptores falsos ni enmascarado.
 */
/**
 * Editor del PERFIL (Paso 4): edita la configuración del perfil
 * (proxy, huella, dispositivo, idioma, zona, geolocalización…), no
 * una pestaña. `tab` es la vista "perfil + pestaña activa" del
 * perfil a editar (o null para crear uno nuevo); el guardado va a
 * `ProfileRepository.updateFullTabConfiguration` con el id del
 * PERFIL. La URL/título de la pestaña no se editan aquí.
 *
 * Sobrecarga para llamadores que ya tienen el [ProfileEntity] y su
 * pestaña activa: construye la misma vista con
 * [TabProfileEntity.from].
 */
@Composable
fun ProfileEditorDialog(
    profile: ProfileEntity,
    activeTab: TabEntity?,
    suggestedSlot: Int,
    allProfiles: List<TabProfileEntity> = emptyList(),
    savedProxies: List<SavedProxyEntity> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (NewTabProfileConfig) -> Unit,
    onSaveProxyToBank: (SavedProxyEntity) -> Unit = {},
    onAnalyzeSession: ((TabProfileEntity) -> Unit)? = null,
    onResetSitePermissions: ((TabProfileEntity, (Int) -> Unit) -> Unit)? = null,
    onOpenHistory: ((TabProfileEntity) -> Unit)? = null,
    onDeleteProfile: ((TabProfileEntity) -> Unit)? = null
) {
    ProfileEditorDialog(
        tab = TabProfileEntity.from(profile, activeTab),
        suggestedSlot = suggestedSlot,
        allProfiles = allProfiles,
        savedProxies = savedProxies,
        onDismiss = onDismiss,
        onSave = onSave,
        onSaveProxyToBank = onSaveProxyToBank,
        onAnalyzeSession = onAnalyzeSession,
        onResetSitePermissions = onResetSitePermissions,
        onOpenHistory = onOpenHistory,
        onDeleteProfile = onDeleteProfile
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditorDialog(
    tab: TabProfileEntity?,
    suggestedSlot: Int,
    allProfiles: List<TabProfileEntity> = emptyList(),
    savedProxies: List<SavedProxyEntity> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (NewTabProfileConfig) -> Unit,
    onSaveProxyToBank: (SavedProxyEntity) -> Unit = {},
    onAnalyzeSession: ((TabProfileEntity) -> Unit)? = null,
    onResetSitePermissions: ((TabProfileEntity, (Int) -> Unit) -> Unit)? = null,
    onOpenHistory: ((TabProfileEntity) -> Unit)? = null,
    onDeleteProfile: ((TabProfileEntity) -> Unit)? = null
) {
    val isCreate = tab == null
    val key = tab?.id ?: "new_$suggestedSlot"
    var section by remember(key) { mutableStateOf(EditorSection.HUB) }

    var label by remember(key) {
        mutableStateOf(tab?.label ?: "Contenedor $suggestedSlot")
    }
    var note by remember(key) { mutableStateOf(tab?.note ?: "") }
    var folderName by remember(key) { mutableStateOf(tab?.folderName ?: "") }
    var tagsInput by remember(key) { mutableStateOf(tab?.tagsCsv ?: "") }
    var statusLabel by remember(key) { mutableStateOf(tab?.statusLabel ?: "") }
    var isPinned by remember(key) { mutableStateOf(tab?.isPinned ?: false) }
    var isIncognito by remember(key) { mutableStateOf(tab?.isIncognito ?: false) }
    var devicePreset by remember(key) {
        mutableStateOf(tab?.toDevicePreset() ?: DevicePreset.POCO_F3)
    }
    var customUa by remember(key) { mutableStateOf(tab?.customUserAgent ?: "") }
    var locale by remember(key) {
        mutableStateOf(
            tab?.toProfileLocale()
                ?: ProfileIpSyncRules.systemFallbackLocale()
                ?: ProfileLocale.ES_ES
        )
    }
    var localeFromIp by remember(key) { mutableStateOf(tab?.localeFromIp ?: false) }
    var timezoneOverride by remember(key) {
        mutableStateOf(tab?.timezoneOverride ?: "")
    }
    var timezoneFromIp by remember(key) {
        mutableStateOf(tab?.timezoneFromIp ?: false)
    }
    var geoMode by remember(key) {
        mutableStateOf(tab?.toGeolocationMode() ?: GeolocationMode.PROMPT)
    }
    var geoSource by remember(key) {
        mutableStateOf(tab?.toGeolocationSource() ?: GeolocationSource.IP_BASED)
    }
    var geoCityName by remember(key) { mutableStateOf(tab?.geoCityName ?: "") }
    var geoLatitude by remember(key) { mutableStateOf(tab?.geoLatitude) }
    var geoLongitude by remember(key) { mutableStateOf(tab?.geoLongitude) }
    var antiFingerprint by remember(key) {
        mutableStateOf(tab?.antiFingerprint ?: true)
    }
    // WebRTC no se ofrece como interruptor: se conserva el valor guardado
    // (en perfiles nuevos, bloqueado) y se muestra como estado.
    val blockWebRtc = tab?.blockWebRtc ?: true
    var fingerprintSeed by remember(key) {
        mutableIntStateOf(tab?.fingerprintSeed ?: Random.nextInt(10000, 999999))
    }
    var canvasMode by remember(key) { mutableStateOf(tab?.toCanvasMode() ?: CanvasMode.REAL) }
    var webglImageMode by remember(key) { mutableStateOf(tab?.toWebglImageMode() ?: SignalMode.REAL) }
    var webglMetaMode by remember(key) { mutableStateOf(tab?.toWebglMetaMode() ?: WebglMetaMode.MASK) }
    var audioMode by remember(key) { mutableStateOf(tab?.toAudioMode() ?: SignalMode.NOISE) }
    var cpuCoresOverride by remember(key) { mutableIntStateOf(tab?.cpuCoresOverride ?: 0) }
    var customWebglVendor by remember(key) { mutableStateOf(tab?.customWebglVendor ?: "") }
    var customWebglRenderer by remember(key) { mutableStateOf(tab?.customWebglRenderer ?: "") }
    var screenWidthOverride by remember(key) { mutableIntStateOf(tab?.screenWidthOverride ?: 0) }
    var screenHeightOverride by remember(key) { mutableIntStateOf(tab?.screenHeightOverride ?: 0) }
    var pixelRatioOverride by remember(key) { mutableStateOf(tab?.pixelRatioOverride ?: 0f) }
    var startUrl by remember(key) { mutableStateOf(tab?.startUrl ?: "") }
    var searchEngine by remember(key) {
        mutableStateOf(tab?.toSearchEngine() ?: SearchEngine.DUCKDUCKGO)
    }
    var saveHistory by remember(key) { mutableStateOf(tab?.saveHistory ?: true) }

    val initialProxy = tab?.toProxyConfig() ?: ProxyConfig()
    var proxyType by remember(key) { mutableStateOf(initialProxy.type) }
    var host by remember(key) { mutableStateOf(initialProxy.host) }
    var portText by remember(key) {
        mutableStateOf(if (initialProxy.port > 0) initialProxy.port.toString() else "")
    }
    var username by remember(key) { mutableStateOf(initialProxy.username) }
    var password by remember(key) { mutableStateOf(initialProxy.password) }
    var showPassword by remember(key) { mutableStateOf(false) }
    var validationError by remember(key) { mutableStateOf<String?>(null) }
    var proxyVerifyState by remember(key) { mutableStateOf<ProxyVerifyState>(ProxyVerifyState.Idle) }
    var proxyVerifyJob by remember(key) { mutableStateOf<Job?>(null) }
    var showProxyBankPicker by remember(key) { mutableStateOf(false) }
    var showTimezonePicker by remember(key) { mutableStateOf(false) }
    var showGeolocationPicker by remember(key) { mutableStateOf(false) }
    var showLanguagePicker by remember(key) { mutableStateOf(false) }
    var bankFeedback by remember(key) { mutableStateOf<String?>(null) }
    var resetPermissionsFeedback by remember(key) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    fun resetProxyVerification() {
        proxyVerifyJob?.cancel()
        proxyVerifyJob = null
        proxyVerifyState = ProxyVerifyState.Idle
    }

    fun runProxyVerification(
        overrideType: ProxyType = proxyType,
        overrideHost: String = host,
        overridePortText: String = portText,
        overrideUsername: String = username,
        overridePassword: String = password
    ) {
        val parsed = ProxyConfig.parseInput(
            selectedType = overrideType,
            rawHost = overrideHost,
            rawPortText = overridePortText,
            rawUsername = overrideUsername,
            rawPassword = overridePassword
        ).getOrElse { err ->
            val msg = err.message ?: "Proxy inválido. Verifica host y puerto."
            validationError = msg
            proxyVerifyJob?.cancel()
            proxyVerifyJob = null
            proxyVerifyState = ProxyVerifyState.Failed(msg)
            return
        }
        proxyType = parsed.type
        host = parsed.host
        portText = parsed.port.toString()
        username = parsed.username
        password = parsed.password
        validationError = null
        proxyVerifyJob?.cancel()
        proxyVerifyState = ProxyVerifyState.Checking("Probando protocolo y salida HTTPS…")
        proxyVerifyJob = scope.launch {
            val detectedProtocol = ProxyTester.detectAndTest(parsed)
            val resolvedType = detectedProtocol.detectedType
            if (!detectedProtocol.result.ok || resolvedType == null) {
                proxyVerifyState = ProxyVerifyState.Failed(detectedProtocol.result.message)
                return@launch
            }
            val verifiedConfig = parsed.copy(type = resolvedType)
            val autoDetected = resolvedType != parsed.type
            proxyType = resolvedType
            proxyVerifyState = ProxyVerifyState.Checking("Consultando país, zona horaria e idioma…")
            val exitResult = IpQualityClient.fetchExit(verifiedConfig)
            exitResult.fold(
                onSuccess = { detected ->
                    val preview = ProxyVerifyFormatting.buildPreview(
                        currentTimezoneOverride = timezoneOverride,
                        currentLocale = locale,
                        geoSource = geoSource,
                        detected = detected
                    )
                    proxyVerifyState = ProxyVerifyState.Ready(
                        config = verifiedConfig,
                        protocolAutoDetected = autoDetected,
                        connectivityNote = detectedProtocol.result.message,
                        detected = detected,
                        preview = preview
                    )
                },
                onFailure = { err ->
                    proxyVerifyState = ProxyVerifyState.Ready(
                        config = verifiedConfig,
                        protocolAutoDetected = autoDetected,
                        connectivityNote = detectedProtocol.result.message,
                        detected = null,
                        preview = null,
                        locationWarning = "Conexión OK, pero no se pudo consultar país/zona horaria (" +
                            (err.message ?: "error de red") +
                            "). Puedes usar el proxy igual y ajustar esos datos abajo."
                    )
                }
            )
        }
    }

    fun currentProxyOrNull(): ProxyConfig? = ProxyConfig.parseInput(
        selectedType = proxyType,
        rawHost = host,
        rawPortText = portText,
        rawUsername = username,
        rawPassword = password
    ).getOrNull()

    fun proxySummary(): String {
        val parsed = currentProxyOrNull()
        return when {
            proxyType == ProxyType.DIRECT -> "Directo, sin proxy"
            parsed == null -> "${proxyType.displayName} · revisar datos"
            else -> parsed.summaryLabel()
        }
    }

    fun save() {
        if (devicePreset == DevicePreset.CUSTOM && customUa.isBlank()) {
            validationError = "Ingresa un User-Agent personalizado o elige un modelo."
            section = EditorSection.BROWSER
            return
        }
        val finalProxy = ProxyConfig.parseInput(
            selectedType = proxyType,
            rawHost = host,
            rawPortText = portText,
            rawUsername = username,
            rawPassword = password
        ).getOrElse { err ->
            validationError = err.message ?: "Proxy inválido."
            section = EditorSection.PROXY
            return
        }
        onSave(
            NewTabProfileConfig(
                label = label,
                initialUrl = ProfileSettingsRules.resolveStartUrl(startUrl, searchEngine),
                isIncognito = isIncognito,
                devicePreset = devicePreset,
                customUserAgent = customUa,
                locale = locale,
                localeFromIp = localeFromIp,
                timezoneOverride = timezoneOverride.trim(),
                timezoneFromIp = timezoneFromIp,
                antiFingerprint = antiFingerprint,
                blockWebRtc = blockWebRtc,
                proxyConfig = finalProxy,
                fingerprintSeed = fingerprintSeed,
                note = note,
                folderName = folderName,
                tagsInput = tagsInput,
                statusLabel = statusLabel,
                isPinned = isPinned,
                startUrl = startUrl,
                searchEngine = searchEngine,
                saveHistory = saveHistory,
                geoMode = geoMode,
                geoSource = geoSource,
                geoCityName = geoCityName.trim(),
                geoLatitude = geoLatitude?.takeIf { GeolocationRules.hasValidCoordinates(it, geoLongitude) },
                geoLongitude = geoLongitude?.takeIf { GeolocationRules.hasValidCoordinates(geoLatitude, it) },
                canvasMode = canvasMode,
                webglImageMode = webglImageMode,
                webglMetaMode = webglMetaMode,
                audioMode = audioMode,
                cpuCoresOverride = HardwareRules.normalizeCpuCores(cpuCoresOverride),
                customWebglVendor = customWebglVendor.trim(),
                customWebglRenderer = customWebglRenderer.trim(),
                screenWidthOverride = HardwareRules.normalizeScreenWidth(screenWidthOverride),
                screenHeightOverride = HardwareRules.normalizeScreenHeight(screenHeightOverride),
                pixelRatioOverride = HardwareRules.normalizePixelRatio(pixelRatioOverride)
            )
        )
    }

    BackHandler {
        if (section == EditorSection.HUB) onDismiss()
        else section = EditorSection.HUB
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MidnightSurface,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Encabezado
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (section == EditorSection.HUB) onDismiss()
                            else section = EditorSection.HUB
                        }
                    ) {
                        Icon(
                            imageVector = if (section == EditorSection.HUB) {
                                Icons.Rounded.Close
                            } else {
                                Icons.AutoMirrored.Rounded.ArrowBack
                            },
                            contentDescription = "Atrás",
                            tint = SlateTextPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                section != EditorSection.HUB -> section.title
                                isCreate -> "Nuevo perfil"
                                else -> label.ifBlank { "Perfil" }
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = SlateTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (section == EditorSection.HUB) {
                            Text(
                                text = if (isCreate) {
                                    "Contenedor aislado nuevo"
                                } else {
                                    "Editar perfil"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextMuted
                            )
                        }
                    }
                    if (isCreate && section == EditorSection.HUB) {
                        AssistChip(
                            onClick = {
                                val picked = DevicePreset.randomPhonePreset()
                                devicePreset = picked
                                fingerprintSeed = Random.nextInt(10000, 999999)
                                label = "${picked.shortBadge} #$suggestedSlot"
                                antiFingerprint = true
                            },
                            label = {
                                Text("Aleatorio", style = MaterialTheme.typography.labelSmall)
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Casino,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = ChromeBlue
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = HighestContainer,
                                labelColor = SlateTextPrimary
                            ),
                            modifier = Modifier.testTag("randomize_profile_button")
                        )
                    }
                }
                HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (section) {
                        EditorSection.HUB -> {
                            OutlinedTextField(
                                value = label,
                                onValueChange = { label = it },
                                label = { Text("Nombre") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_name_input")
                            )
                            SummaryRow(
                                title = "Proxy",
                                value = proxySummary(),
                                onClick = { section = EditorSection.PROXY }
                            )
                            OutlinedTextField(
                                value = folderName,
                                onValueChange = { folderName = it },
                                label = { Text("Carpeta (opcional)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_folder_input")
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            SectionRow(
                                title = "Resumen",
                                value = listOf(
                                    statusLabel.ifBlank { "Sin estado" },
                                    ProfileOrganization.parseTags(tagsInput)
                                        .joinToString(", ")
                                        .ifBlank { "sin etiquetas" },
                                    if (isPinned) "fijado" else ""
                                ).filter { it.isNotEmpty() }.joinToString(" · "),
                                onClick = { section = EditorSection.SUMMARY }
                            )
                            SectionRow(
                                title = "Proxy y ubicación",
                                value = listOf(
                                    proxySummary(),
                                    TimezoneCatalog.formatModeSummary(
                                        timezoneId = timezoneOverride,
                                        fromIp = timezoneFromIp,
                                        hasProxy = proxyType != ProxyType.DIRECT
                                    ),
                                    if (localeFromIp) "IP (${locale.code})" else locale.code
                                ).joinToString(" · "),
                                onClick = { section = EditorSection.PROXY }
                            )
                            SectionRow(
                                title = "Navegador",
                                value = "${devicePreset.shortBadge} · " +
                                    "${searchEngine.displayName} · " +
                                    ProfileSettingsRules.resolveStartUrl(
                                        startUrl, searchEngine
                                    ),
                                onClick = { section = EditorSection.BROWSER }
                            )
                            SectionRow(
                                title = "Hardware",
                                value = HardwareRules.formatSummary(
                                    canvasMode = canvasMode,
                                    webglImageMode = webglImageMode,
                                    webglMetaMode = webglMetaMode,
                                    audioMode = audioMode,
                                    cpuCoresOverride = cpuCoresOverride,
                                    presetCpuCores = devicePreset.hardwareConcurrency
                                ),
                                onClick = { section = EditorSection.HARDWARE }
                            )
                            SectionRow(
                                title = "Almacenamiento",
                                value = if (saveHistory) {
                                    "Guardar historial: sí"
                                } else {
                                    "Guardar historial: no"
                                },
                                onClick = { section = EditorSection.STORAGE }
                            )
                            SectionRow(
                                title = "Historial",
                                value = if (isCreate) {
                                    "Disponible al crear el perfil"
                                } else {
                                    "Historial de este contenedor"
                                },
                                onClick = { section = EditorSection.HISTORY }
                            )
                            if (tab != null && onDeleteProfile != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                TextButton(
                                    onClick = { onDeleteProfile(tab) },
                                    modifier = Modifier.testTag("delete_profile_button")
                                ) {
                                    Text(
                                        if (tab.isOpen) {
                                            "Cerrar / eliminar perfil"
                                        } else {
                                            "Eliminar perfil"
                                        },
                                        color = CoralAlert
                                    )
                                }
                            }
                        }

                        EditorSection.SUMMARY -> {
                            OutlinedTextField(
                                value = label,
                                onValueChange = { label = it },
                                label = { Text("Nombre") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text("Nota (opcional)") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_note_input")
                            )
                            OutlinedTextField(
                                value = folderName,
                                onValueChange = { folderName = it },
                                label = { Text("Carpeta (opcional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            val folders = ProfileOrganization.foldersOf(allProfiles)
                            if (folders.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    folders.forEach { folder ->
                                        AssistChip(
                                            onClick = { folderName = folder },
                                            label = {
                                                Text(
                                                    folder,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            colors = AssistChipDefaults.assistChipColors(
                                                containerColor = ElevatedContainer,
                                                labelColor = SlateTextSecondary
                                            )
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = tagsInput,
                                onValueChange = { tagsInput = it },
                                label = { Text("Etiquetas, separadas por comas") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_tags_input")
                            )
                            Text(
                                "Estado",
                                style = MaterialTheme.typography.labelMedium,
                                color = SlateTextPrimary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ProfileOrganization.STATUS_OPTIONS.forEach { status ->
                                    FilterChip(
                                        selected = statusLabel == status,
                                        onClick = { statusLabel = status },
                                        label = {
                                            Text(
                                                status.ifBlank { "Sin estado" },
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = HighestContainer,
                                            labelColor = SlateTextSecondary,
                                            selectedContainerColor =
                                                ChromeBlue.copy(alpha = 0.2f),
                                            selectedLabelColor = ChromeBlue
                                        )
                                    )
                                }
                            }
                            EditorToggleRow(
                                title = "Fijar arriba",
                                subtitle = "Aparece primero en la lista de perfiles",
                                checked = isPinned,
                                onCheckedChange = { isPinned = it },
                                testTag = "toggle_pinned"
                            )
                        }

                        EditorSection.PROXY -> {
                            Text(
                                "Proxy del perfil",
                                style = MaterialTheme.typography.labelMedium,
                                color = SlateTextPrimary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ProxyType.entries.forEach { type ->
                                    val accent = if (type == ProxyType.DIRECT) {
                                        CyberTeal
                                    } else {
                                        AmberProxy
                                    }
                                    FilterChip(
                                        selected = proxyType == type,
                                        onClick = {
                                            proxyType = type
                                            validationError = null
                                            resetProxyVerification()
                                        },
                                        label = {
                                            Text(
                                                type.displayName,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = HighestContainer,
                                            labelColor = SlateTextSecondary,
                                            selectedContainerColor =
                                                accent.copy(alpha = 0.2f),
                                            selectedLabelColor = accent
                                        ),
                                        modifier = Modifier.testTag(
                                            "profile_proxy_${type.name.lowercase()}"
                                        )
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { showProxyBankPicker = true },
                                border = BorderStroke(
                                    1.dp, AmberProxy.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("select_proxy_from_bank_button")
                            ) {
                                Text(
                                    "Seleccionar del banco (${savedProxies.size} disp.)",
                                    color = AmberProxy
                                )
                            }
                            if (showProxyBankPicker) {
                                ProxyBankPickerDialog(
                                    entries = savedProxies,
                                    allProfiles = allProfiles,
                                    excludeProfileId = tab?.id,
                                    onDismiss = { showProxyBankPicker = false },
                                    onSelect = { entry ->
                                        // Rellena el formulario y autodetecta
                                        // zona/idioma desde la salida, para
                                        // revisar antes de guardar. Nunca
                                        // guarda solo ni conecta directo.
                                        val fields =
                                            com.albert379v2.mlogin.data.ProxyBankRules
                                                .formFieldsFrom(entry)
                                        proxyType = fields.type
                                        host = fields.host
                                        portText = fields.portText
                                        username = fields.username
                                        password = fields.password
                                        validationError = null
                                        bankFeedback = null
                                        showProxyBankPicker = false
                                        runProxyVerification(
                                            overrideType = fields.type,
                                            overrideHost = fields.host,
                                            overridePortText = fields.portText,
                                            overrideUsername = fields.username,
                                            overridePassword = fields.password
                                        )
                                    }
                                )
                            }
                            if (proxyType != ProxyType.DIRECT) {
                                Text(
                                    "Toca el ícono de pegar o escribe host:puerto, " +
                                        "host:puerto:usuario:clave o URL.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextMuted
                                )
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedTextField(
                                        value = host,
                                        onValueChange = {
                                            host = it
                                            validationError = null
                                            resetProxyVerification()
                                        },
                                        label = { Text("Host / IP") },
                                        singleLine = true,
                                        trailingIcon = {
                                            IconButton(
                                                onClick = {
                                                    val raw = clipboard.getText()?.text
                                                        ?.trim().orEmpty()
                                                    if (raw.isEmpty()) {
                                                        validationError =
                                                            "El portapapeles está vacío."
                                                        return@IconButton
                                                    }
                                                    val parsed = ProxyConfig.parseInput(
                                                        selectedType = proxyType,
                                                        rawHost = raw,
                                                        rawPortText = "",
                                                        rawUsername = "",
                                                        rawPassword = ""
                                                    ).getOrElse { err ->
                                                        host = raw
                                                        validationError = err.message
                                                            ?: "Proxy pegado no válido."
                                                        resetProxyVerification()
                                                        return@IconButton
                                                    }
                                                    proxyType = parsed.type
                                                    host = parsed.host
                                                    portText = parsed.port.toString()
                                                    username = parsed.username
                                                    password = parsed.password
                                                    validationError = null
                                                    runProxyVerification(
                                                        overrideType = parsed.type,
                                                        overrideHost = parsed.host,
                                                        overridePortText = parsed.port.toString(),
                                                        overrideUsername = parsed.username,
                                                        overridePassword = parsed.password
                                                    )
                                                },
                                                modifier = Modifier.testTag(
                                                    "profile_proxy_paste_button"
                                                )
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentPaste,
                                                    contentDescription =
                                                        "Pegar proxy desde el portapapeles",
                                                    tint = AmberProxy,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1.7f)
                                            .testTag("profile_proxy_host")
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedTextField(
                                        value = portText,
                                        onValueChange = { input ->
                                            if (input.all { it.isDigit() } &&
                                                input.length <= 5
                                            ) {
                                                portText = input
                                                validationError = null
                                                resetProxyVerification()
                                            }
                                        },
                                        label = { Text("Puerto") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("profile_proxy_port")
                                    )
                                }
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = {
                                        username = it
                                        resetProxyVerification()
                                    },
                                    label = { Text("Usuario (opcional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = {
                                        password = it
                                        resetProxyVerification()
                                    },
                                    label = { Text("Contraseña (opcional)") },
                                    singleLine = true,
                                    visualTransformation = if (showPassword) {
                                        VisualTransformation.None
                                    } else {
                                        PasswordVisualTransformation()
                                    },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { showPassword = !showPassword }
                                        ) {
                                            Icon(
                                                imageVector = if (showPassword) {
                                                    Icons.Rounded.VisibilityOff
                                                } else {
                                                    Icons.Rounded.Visibility
                                                },
                                                contentDescription = null,
                                                tint = SlateTextMuted
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                // Aviso honesto: compartir proxy no se
                                // bloquea, pero se ve antes de guardar.
                                val inUse = currentProxyOrNull()?.let { candidate ->
                                    ProfileSettingsRules.proxyInUseCount(
                                        profiles = allProfiles,
                                        candidate = candidate,
                                        excludeProfileId = tab?.id
                                    )
                                } ?: 0
                                if (inUse > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = AmberProxy.copy(alpha = 0.12f),
                                        border = BorderStroke(
                                            1.dp, AmberProxy.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("proxy_in_use_warning")
                                    ) {
                                        Text(
                                            text = "Este proxy ya está en uso en " +
                                                "$inUse perfil(es). Compartirlo " +
                                                "hace que esos perfiles salgan " +
                                                "por la misma IP.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AmberProxy,
                                            modifier = Modifier.padding(
                                                horizontal = 10.dp, vertical = 8.dp
                                            )
                                        )
                                    }
                                }
                                ProxyVerifySection(
                                    state = proxyVerifyState,
                                    onVerify = { runProxyVerification() },
                                    onApply = { ready ->
                                        proxyType = ready.config.type
                                        host = ready.config.host
                                        portText = ready.config.port.toString()
                                        username = ready.config.username
                                        password = ready.config.password
                                        validationError = null
                                        val preview = ready.preview
                                        val summaryParts = mutableListOf<String>()
                                        if (preview != null) {
                                            val update = preview.formUpdate
                                            timezoneOverride = update.timezoneOverride
                                            if (update.localeSuggested) {
                                                locale = update.locale
                                            }
                                            if (preview.appliesGeo &&
                                                update.latitude != null && update.longitude != null
                                            ) {
                                                geoLatitude = update.latitude
                                                geoLongitude = update.longitude
                                                geoCityName = update.cityName
                                            }
                                            if (ready.detected?.timezone?.isNotBlank() == true) {
                                                summaryParts += ready.detected.timezone
                                            }
                                            if (update.localeSuggested) {
                                                summaryParts += update.locale.code
                                            }
                                            if (preview.appliesGeo && update.cityName.isNotBlank()) {
                                                summaryParts += update.cityName
                                            }
                                        }
                                        val flag = ready.detected?.countryCode
                                            ?.let(ProxyVerifyFormatting::countryCodeToFlag)
                                            .orEmpty()
                                        val title = ProxyVerifyFormatting.locationTitle(ready.detected)
                                        proxyVerifyState = ProxyVerifyState.Applied(
                                            config = ready.config,
                                            title = "$title · ${ready.config.type.displayName}",
                                            flagEmoji = flag,
                                            summaryLine = summaryParts.joinToString(" · ")
                                                .ifBlank { "Proxy verificado y aplicado." },
                                            connectivityNote = ready.connectivityNote
                                        )
                                    },
                                    onReset = { resetProxyVerification() }
                                )
                                OutlinedButton(
                                    onClick = {
                                        val parsed = ProxyConfig.parseInput(
                                            selectedType = proxyType,
                                            rawHost = host,
                                            rawPortText = portText,
                                            rawUsername = username,
                                            rawPassword = password
                                        ).getOrElse { err ->
                                            validationError =
                                                err.message ?: "Proxy inválido."
                                            return@OutlinedButton
                                        }
                                        onSaveProxyToBank(
                                            SavedProxyEntity(
                                                label = "",
                                                proxyType = parsed.type.name,
                                                host = parsed.host,
                                                port = parsed.port,
                                                username = parsed.username,
                                                password = parsed.password
                                            )
                                        )
                                        bankFeedback = "Guardando en el banco " +
                                            "(si ya existía, no se duplica)."
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("save_proxy_to_bank_button")
                                ) {
                                    Text(
                                        "Guardar en el banco",
                                        color = SlateTextSecondary
                                    )
                                }
                                bankFeedback?.let { feedback ->
                                    Text(
                                        feedback,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextMuted
                                    )
                                }
                            }
                            HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))
                            SummaryRow(
                                title = "Zona horaria",
                                value = TimezoneCatalog.formatModeSummary(
                                    timezoneId = timezoneOverride,
                                    fromIp = timezoneFromIp,
                                    hasProxy = proxyType != ProxyType.DIRECT
                                ),
                                onClick = { showTimezonePicker = true },
                                modifier = Modifier.testTag("profile_timezone_row")
                            )
                            if (showTimezonePicker) {
                                TimezonePickerSheet(
                                    currentTimezone = timezoneOverride,
                                    currentFromIp = timezoneFromIp,
                                    proxyConfig = currentProxyOrNull(),
                                    onDismiss = { showTimezonePicker = false },
                                    onSave = { pickedTz, fromIp ->
                                        timezoneOverride = pickedTz
                                        timezoneFromIp = fromIp
                                    },
                                    onDetectedFromIp = { detected ->
                                        val update = ProxyAutodetectRules.applyToForm(
                                            currentTimezoneOverride = timezoneOverride,
                                            currentLocale = locale,
                                            detected = detected
                                        )
                                        timezoneOverride = update.timezoneOverride
                                        if (localeFromIp) {
                                            locale = update.locale
                                        }
                                        if (geoSource == GeolocationSource.IP_BASED &&
                                            update.latitude != null && update.longitude != null
                                        ) {
                                            geoLatitude = update.latitude
                                            geoLongitude = update.longitude
                                            geoCityName = update.cityName
                                        }
                                        update.message
                                    }
                                )
                            }
                            SummaryRow(
                                title = "Idiomas",
                                value = LanguageRules.formatSummary(locale, localeFromIp),
                                onClick = { showLanguagePicker = true },
                                modifier = Modifier.testTag("profile_language_row_proxy")
                            )
                            // Estado honesto de solo lectura, sin fingir
                            // ajustes que Gecko no ofrece por perfil.
                            ReadOnlyRow(
                                title = "WebRTC",
                                value = if (blockWebRtc) {
                                    "Desactivado en este perfil"
                                } else {
                                    "Activado (ajuste anterior de este perfil)"
                                }
                            )
                            ReadOnlyRow(
                                title = "DNS",
                                value = if (proxyType == ProxyType.DIRECT) {
                                    "Resolución normal, sin proxy"
                                } else {
                                    "Remoto a través del proxy"
                                }
                            )
                            SummaryRow(
                                title = "Geolocalización",
                                value = GeolocationRules.formatSummary(
                                    mode = geoMode,
                                    lat = geoLatitude,
                                    lon = geoLongitude,
                                    hasProxy = proxyType != ProxyType.DIRECT,
                                    source = geoSource,
                                    cityName = geoCityName
                                ),
                                onClick = { showGeolocationPicker = true },
                                modifier = Modifier.testTag("profile_geolocation_row")
                            )
                            if (showGeolocationPicker) {
                                GeolocationPickerSheet(
                                    currentMode = geoMode,
                                    currentSource = geoSource,
                                    currentCityName = geoCityName,
                                    currentLatitude = geoLatitude,
                                    currentLongitude = geoLongitude,
                                    proxyConfig = currentProxyOrNull(),
                                    onDismiss = { showGeolocationPicker = false },
                                    onSaveGeo = { mode, source, cityName, lat, lon ->
                                        geoMode = mode
                                        geoSource = source
                                        geoCityName = cityName
                                        geoLatitude = lat
                                        geoLongitude = lon
                                    },
                                    onDetectedFromIp = { detected ->
                                        val update = ProxyAutodetectRules.applyToForm(
                                            currentTimezoneOverride = timezoneOverride,
                                            currentLocale = locale,
                                            detected = detected
                                        )
                                        timezoneOverride = update.timezoneOverride
                                        if (localeFromIp) {
                                            locale = update.locale
                                        }
                                        if (update.latitude != null && update.longitude != null) {
                                            geoLatitude = update.latitude
                                            geoLongitude = update.longitude
                                            geoCityName = update.cityName
                                        }
                                        update.message
                                    }
                                )
                            }
                            if (tab != null && onAnalyzeSession != null) {
                                OutlinedButton(
                                    onClick = { onAnalyzeSession(tab) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        "Analizar sesión / salud del proxy",
                                        color = SlateTextSecondary
                                    )
                                }
                            }
                            if (tab != null && onResetSitePermissions != null) {
                                OutlinedButton(
                                    onClick = {
                                        onResetSitePermissions(tab) { count ->
                                            resetPermissionsFeedback = if (count > 0) {
                                                "Se restablecieron $count permiso(s) de sitios. Volverán a preguntar."
                                            } else {
                                                "No había permisos de sitios guardados en este perfil."
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("profile_reset_site_permissions_button")
                                ) {
                                    Text(
                                        "Restablecer permisos de sitios",
                                        color = SlateTextSecondary
                                    )
                                }
                                resetPermissionsFeedback?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberTeal,
                                        modifier = Modifier.testTag(
                                            "profile_reset_site_permissions_feedback"
                                        )
                                    )
                                }
                            }
                        }

                        EditorSection.BROWSER -> {
                            Text(
                                "Teléfono / User-Agent",
                                style = MaterialTheme.typography.labelMedium,
                                color = SlateTextPrimary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DevicePreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = devicePreset == preset,
                                        onClick = {
                                            devicePreset = preset
                                            validationError = null
                                        },
                                        label = {
                                            Text(
                                                preset.shortBadge,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = HighestContainer,
                                            labelColor = SlateTextSecondary,
                                            selectedContainerColor =
                                                ChromeBlue.copy(alpha = 0.2f),
                                            selectedLabelColor = ChromeBlue
                                        ),
                                        modifier = Modifier.testTag(
                                            "device_preset_${preset.name.lowercase()}"
                                        )
                                    )
                                }
                            }
                            if (devicePreset == DevicePreset.CUSTOM) {
                                OutlinedTextField(
                                    value = customUa,
                                    onValueChange = {
                                        customUa = it
                                        validationError = null
                                    },
                                    label = { Text("User-Agent personalizado") },
                                    minLines = 2,
                                    maxLines = 3,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("custom_ua_input")
                                )
                            } else if (devicePreset != DevicePreset.NATIVE) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ObsidianBg,
                                    border = BorderStroke(
                                        1.dp, HairlineBorder.copy(alpha = 0.7f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.PhoneAndroid,
                                                contentDescription = null,
                                                tint = CyberTeal,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "${devicePreset.hardwareConcurrency} " +
                                                    "núcleos · ${devicePreset.screenWidth}×" +
                                                    "${devicePreset.screenHeight} · " +
                                                    devicePreset.webglRenderer,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CyberTeal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = devicePreset.userAgent,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextMuted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))
                            OutlinedTextField(
                                value = startUrl,
                                onValueChange = { startUrl = it },
                                label = { Text("URL de inicio (vacío = buscador)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_start_url_input")
                            )
                            Text(
                                text = "Abre ahí al crear el perfil y al abrir " +
                                    "un clon. Editarla no mueve la página actual.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextMuted
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(
                                    "DuckDuckGo" to "https://duckduckgo.com",
                                    "BrowserLeaks" to "https://browserleaks.com/javascript",
                                    "Whoer IP" to "https://whoer.net"
                                ).forEach { (title, url) ->
                                    AssistChip(
                                        onClick = { startUrl = url },
                                        label = {
                                            Text(
                                                title,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = ElevatedContainer,
                                            labelColor = SlateTextSecondary
                                        )
                                    )
                                }
                            }
                            Text(
                                "Motor de búsqueda del omnibox",
                                style = MaterialTheme.typography.labelMedium,
                                color = SlateTextPrimary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SearchEngine.entries.forEach { engine ->
                                    FilterChip(
                                        selected = searchEngine == engine,
                                        onClick = { searchEngine = engine },
                                        label = {
                                            Text(
                                                engine.displayName,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = HighestContainer,
                                            labelColor = SlateTextSecondary,
                                            selectedContainerColor =
                                                ChromeBlue.copy(alpha = 0.2f),
                                            selectedLabelColor = ChromeBlue
                                        ),
                                        modifier = Modifier.testTag(
                                            "search_engine_${engine.name.lowercase()}"
                                        )
                                    )
                                }
                            }
                            SummaryRow(
                                title = "Idiomas",
                                value = LanguageRules.formatSummary(locale, localeFromIp),
                                onClick = { showLanguagePicker = true },
                                modifier = Modifier.testTag("profile_language_row_browser")
                            )
                            HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))
                            EditorToggleRow(
                                title = "Modo incógnito",
                                subtitle = "Contenedor privado de Gecko; sigue " +
                                    "recordando miniatura y título para identificarlo",
                                checked = isIncognito,
                                onCheckedChange = { isIncognito = it },
                                testTag = "toggle_incognito"
                            )
                            EditorToggleRow(
                                title = "Protección de huella existente",
                                subtitle = "La que ya trae el perfil (#$fingerprintSeed)",
                                checked = antiFingerprint,
                                onCheckedChange = { antiFingerprint = it },
                                testTag = "toggle_antifingerprint"
                            )
                        }

                        EditorSection.HARDWARE -> {
                            HardwareEditorSection(
                                devicePreset = devicePreset,
                                antiFingerprint = antiFingerprint,
                                fingerprintSeed = fingerprintSeed,
                                canvasMode = canvasMode,
                                webglImageMode = webglImageMode,
                                webglMetaMode = webglMetaMode,
                                audioMode = audioMode,
                                cpuCoresOverride = cpuCoresOverride,
                                customWebglVendor = customWebglVendor,
                                customWebglRenderer = customWebglRenderer,
                                screenWidthOverride = screenWidthOverride,
                                screenHeightOverride = screenHeightOverride,
                                pixelRatioOverride = pixelRatioOverride,
                                onCanvasModeChange = { canvasMode = it },
                                onWebglImageModeChange = { webglImageMode = it },
                                onWebglMetaModeChange = { webglMetaMode = it },
                                onAudioModeChange = { audioMode = it },
                                onCpuCoresChange = { cpuCoresOverride = it },
                                onCustomWebglVendorChange = { customWebglVendor = it },
                                onCustomWebglRendererChange = { customWebglRenderer = it },
                                onScreenOptionChange = { w, h, r ->
                                    screenWidthOverride = w
                                    screenHeightOverride = h
                                    pixelRatioOverride = r
                                },
                                onRegenerateSeed = {
                                    fingerprintSeed = Random.nextInt(10000, 999999)
                                }
                            )
                        }

                        EditorSection.STORAGE -> {
                            EditorToggleRow(
                                title = "Guardar historial",
                                subtitle = "Apagado: no se registran visitas " +
                                    "nuevas. El historial anterior no se borra.",
                                checked = saveHistory,
                                onCheckedChange = { saveHistory = it },
                                testTag = "toggle_save_history"
                            )
                            ReadOnlyRow(
                                title = "Cookies y almacenamiento",
                                value = "Aislados en el contenedor de este perfil"
                            )
                            ReadOnlyRow(
                                title = "Permisos de sitios",
                                value = "Recordados por contenedor y origen"
                            )
                            Text(
                                text = "Solo se muestran ajustes reales. " +
                                    "Marcadores, contraseñas del navegador y " +
                                    "extensiones de usuario no existen todavía " +
                                    "en MLogin, así que no hay interruptores " +
                                    "de adorno.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextMuted
                            )
                        }

                        EditorSection.HISTORY -> {
                            if (tab == null) {
                                Text(
                                    text = "El historial estará disponible " +
                                        "cuando el perfil exista.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            } else {
                                Text(
                                    text = "Historial del contenedor de " +
                                        "«${tab.label}». Las pestañas hijas " +
                                        "comparten este historial.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                                if (onOpenHistory != null) {
                                    OutlinedButton(
                                        onClick = { onOpenHistory(tab) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("open_profile_history_button")
                                    ) {
                                        Text(
                                            "Abrir historial",
                                            color = SlateTextSecondary
                                        )
                                    }
                                }
                                ReadOnlyRow(
                                    title = "Guardar historial",
                                    value = if (saveHistory) "Sí" else "No"
                                )
                            }
                        }
                    }

                    validationError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralAlert
                        )
                    }
                }

                HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))
                Button(
                    onClick = { save() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberTeal,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(52.dp)
                        .testTag(
                            if (isCreate) {
                                "confirm_create_tab_button"
                            } else {
                                "save_tab_config_button"
                            }
                        )
                ) {
                    Text(if (isCreate) "Crear e iniciar" else "Guardar")
                }
            }
            if (showLanguagePicker) {
                LanguagePickerSheet(
                    currentLocale = locale,
                    currentFromIp = localeFromIp,
                    proxyConfig = currentProxyOrNull(),
                    onDismiss = { showLanguagePicker = false },
                    onSave = { pickedLocale, fromIp ->
                        locale = pickedLocale
                        localeFromIp = fromIp
                    },
                    onDetectedFromIp = { detected ->
                        val update = ProxyAutodetectRules.applyToForm(
                            currentTimezoneOverride = timezoneOverride,
                            currentLocale = locale,
                            detected = detected
                        )
                        timezoneOverride = update.timezoneOverride
                        if (geoSource == GeolocationSource.IP_BASED &&
                            update.latitude != null && update.longitude != null
                        ) {
                            geoLatitude = update.latitude
                            geoLongitude = update.longitude
                            geoCityName = update.cityName
                        }
                        val suggested = if (update.localeSuggested) update.locale else null
                        suggested to update.message
                    }
                )
            }
        }
    }
}

@Composable
private fun SectionRow(title: String, value: String, onClick: () -> Unit) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextPrimary
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = SlateTextMuted
            )
        }
        HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))
    }
}

@Composable
private fun SummaryRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = ElevatedContainer,
        border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = SlateTextMuted
            )
        }
    }
}

@Composable
private fun ReadOnlyRow(title: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = SlateTextPrimary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextMuted
            )
        }
    }
}

@Composable
private fun EditorToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = SlateTextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = SlateTextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnChromeBlue,
                checkedTrackColor = ChromeBlue,
                uncheckedThumbColor = SlateTextSecondary,
                uncheckedTrackColor = HighestContainer
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
