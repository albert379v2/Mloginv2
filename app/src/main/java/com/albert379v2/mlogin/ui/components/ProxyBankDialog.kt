package com.albert379v2.mlogin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.albert379v2.mlogin.browser.ProxyTestResult
import com.albert379v2.mlogin.browser.ProxyTester
import com.albert379v2.mlogin.data.ProxyBankRules
import com.albert379v2.mlogin.data.ProxyConfig
import com.albert379v2.mlogin.data.ProxyType
import com.albert379v2.mlogin.data.SavedProxyEntity
import com.albert379v2.mlogin.data.TabProfileEntity
import com.albert379v2.mlogin.ui.theme.AmberProxy
import com.albert379v2.mlogin.ui.theme.CoralAlert
import com.albert379v2.mlogin.ui.theme.CyberTeal
import com.albert379v2.mlogin.ui.theme.HairlineBorder
import com.albert379v2.mlogin.ui.theme.HighestContainer
import com.albert379v2.mlogin.ui.theme.MidnightSurface
import com.albert379v2.mlogin.ui.theme.SlateTextMuted
import com.albert379v2.mlogin.ui.theme.SlateTextPrimary
import com.albert379v2.mlogin.ui.theme.SlateTextSecondary
import kotlinx.coroutines.launch

private enum class ProxyBankMode { LIST, ADD, EDIT, IMPORT }

/**
 * Banco de proxies: listar/buscar, agregar, editar, borrar e importar en
 * bloque pegando texto, con vista previa antes de confirmar. Exportar
 * copia el banco como texto solo tras aviso de que contiene credenciales.
 * La contraseña nunca se muestra en la lista.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProxyBankDialog(
    entries: List<SavedProxyEntity>,
    allProfiles: List<TabProfileEntity> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (entry: SavedProxyEntity, isEdit: Boolean) -> Unit,
    onDelete: (SavedProxyEntity) -> Unit,
    onImport: (List<SavedProxyEntity>) -> Unit,
    onCopyExport: (String) -> Unit
) {
    var mode by remember { mutableStateOf(ProxyBankMode.LIST) }
    var editing by remember { mutableStateOf<SavedProxyEntity?>(null) }
    var deleting by remember { mutableStateOf<SavedProxyEntity?>(null) }
    var confirmingExport by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }

    deleting?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = MidnightSurface,
            title = { Text("Borrar del banco", color = SlateTextPrimary) },
            text = {
                Text(
                    "Se borra \"${entry.displayLabel()}\" del banco. " +
                        "Los perfiles que ya usan este proxy no se tocan.",
                    color = SlateTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        onDelete(entry)
                    },
                    modifier = Modifier.testTag("proxy_bank_delete_confirm")
                ) { Text("Borrar", color = CoralAlert) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Cancelar") }
            }
        )
    }

    if (confirmingExport) {
        AlertDialog(
            onDismissRequest = { confirmingExport = false },
            containerColor = MidnightSurface,
            title = { Text("Exportar banco", color = SlateTextPrimary) },
            text = {
                Text(
                    "El texto copiado contiene las credenciales de tus " +
                        "proxies (usuario y contraseña). Pégalo solo donde " +
                        "confíes.",
                    color = SlateTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingExport = false
                        onCopyExport(ProxyBankRules.exportText(entries))
                    },
                    modifier = Modifier.testTag("proxy_bank_export_confirm")
                ) { Text("Copiar de todos modos") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingExport = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MidnightSurface,
        titleContentColor = SlateTextPrimary,
        textContentColor = SlateTextSecondary,
        title = {
            Text(
                when (mode) {
                    ProxyBankMode.LIST -> "Banco de proxies (${entries.size})"
                    ProxyBankMode.ADD -> "Agregar proxy"
                    ProxyBankMode.EDIT -> "Editar proxy"
                    ProxyBankMode.IMPORT -> "Importar proxies"
                }
            )
        },
        text = {
            when (mode) {
                ProxyBankMode.LIST -> {
                    val filtered = entries.filter { entry ->
                        search.isBlank() ||
                            entry.displayLabel().contains(search, ignoreCase = true) ||
                            entry.host.contains(search, ignoreCase = true) ||
                            entry.username.contains(search, ignoreCase = true)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            label = { Text("Buscar") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("proxy_bank_search")
                        )
                        if (filtered.isEmpty()) {
                            Text(
                                if (entries.isEmpty()) {
                                    "El banco está vacío. Agrega uno o importa " +
                                        "varios pegando texto."
                                } else {
                                    "Ningún proxy coincide con la búsqueda."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextMuted
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(filtered, key = { it.id }) { entry ->
                                    val inUseCount = remember(allProfiles, entry) {
                                        ProxyBankRules.inUseCount(allProfiles, entry)
                                    }
                                    ProxyBankRow(
                                        entry = entry,
                                        inUseCount = inUseCount,
                                        onEdit = {
                                            editing = entry
                                            mode = ProxyBankMode.EDIT
                                        },
                                        onDelete = { deleting = entry }
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { mode = ProxyBankMode.ADD },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("proxy_bank_add_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Agregar")
                            }
                            OutlinedButton(
                                onClick = { mode = ProxyBankMode.IMPORT },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("proxy_bank_import_button")
                            ) {
                                Icon(
                                    Icons.Rounded.FileUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Importar")
                            }
                        }
                        if (entries.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { confirmingExport = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("proxy_bank_export_button")
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Exportar como texto")
                            }
                        }
                    }
                }
                ProxyBankMode.ADD, ProxyBankMode.EDIT -> {
                    ProxyBankEntryForm(
                        initial = if (mode == ProxyBankMode.EDIT) editing else null,
                        onCancel = { mode = ProxyBankMode.LIST },
                        onSave = { entry ->
                            onSave(entry, mode == ProxyBankMode.EDIT)
                            mode = ProxyBankMode.LIST
                        }
                    )
                }
                ProxyBankMode.IMPORT -> {
                    ProxyBankImportForm(
                        existing = entries,
                        onCancel = { mode = ProxyBankMode.LIST },
                        onImport = { valid ->
                            onImport(valid)
                            mode = ProxyBankMode.LIST
                        }
                    )
                }
            }
        },
        confirmButton = {
            if (mode == ProxyBankMode.LIST) {
                TextButton(onClick = onDismiss) { Text("Cerrar") }
            }
        }
    )
}

@Composable
private fun ProxyInUseBadge(count: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = AmberProxy.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, AmberProxy.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Text(
            text = "En uso · $count",
            style = MaterialTheme.typography.labelSmall,
            color = AmberProxy,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ProxyBankRow(
    entry: SavedProxyEntity,
    inUseCount: Int,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = HighestContainer,
        border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.displayLabel(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (inUseCount > 0) {
                        ProxyInUseBadge(
                            count = inUseCount,
                            modifier = Modifier.testTag("proxy_bank_in_use_${entry.id}")
                        )
                    }
                }
                val creds = when {
                    entry.username.isNotBlank() && entry.password.isNotBlank() ->
                        " · ${entry.username} · ••••"
                    entry.username.isNotBlank() -> " · ${entry.username}"
                    else -> ""
                }
                Text(
                    text = "${ProxyType.fromString(entry.proxyType).displayName} " +
                        "${entry.host}:${entry.port}$creds",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = "Editar",
                    tint = SlateTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Borrar",
                    tint = CoralAlert,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProxyBankEntryForm(
    initial: SavedProxyEntity?,
    onCancel: () -> Unit,
    onSave: (SavedProxyEntity) -> Unit
) {
    var label by remember(initial?.id) { mutableStateOf(initial?.label ?: "") }
    var type by remember(initial?.id) {
        mutableStateOf(
            initial?.let { ProxyType.fromString(it.proxyType) } ?: ProxyType.HTTP
        )
    }
    var host by remember(initial?.id) { mutableStateOf(initial?.host ?: "") }
    var portText by remember(initial?.id) {
        mutableStateOf(initial?.port?.takeIf { it > 0 }?.toString() ?: "")
    }
    var username by remember(initial?.id) { mutableStateOf(initial?.username ?: "") }
    var password by remember(initial?.id) { mutableStateOf(initial?.password ?: "") }
    var showPassword by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var detecting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<ProxyTestResult?>(null) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    fun pasteFromClipboard() {
        val raw = clipboard.getText()?.text?.trim().orEmpty()
        if (raw.isEmpty()) {
            error = "El portapapeles está vacío."
            return
        }
        val parsed = ProxyConfig.parseInput(
            selectedType = type,
            rawHost = raw,
            rawPortText = "",
            rawUsername = "",
            rawPassword = ""
        ).getOrElse { err ->
            host = raw
            error = err.message ?: "No se pudo interpretar el proxy pegado."
            testResult = null
            return
        }
        type = parsed.type
        host = parsed.host
        portText = parsed.port.toString()
        username = parsed.username
        password = parsed.password
        error = null
        testResult = null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text("Nombre (opcional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ProxyType.entries.filter { it != ProxyType.DIRECT }.forEach { candidate ->
                FilterChip(
                    selected = type == candidate,
                    onClick = { type = candidate; testResult = null },
                    label = { Text(candidate.displayName) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = HighestContainer,
                        labelColor = SlateTextSecondary,
                        selectedContainerColor = AmberProxy.copy(alpha = 0.2f),
                        selectedLabelColor = AmberProxy
                    )
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it; error = null; testResult = null },
                label = { Text("Host / IP") },
                singleLine = true,
                trailingIcon = {
                    IconButton(
                        onClick = { pasteFromClipboard() },
                        modifier = Modifier.testTag("proxy_bank_paste_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = "Pegar proxy desde el portapapeles",
                            tint = AmberProxy,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                modifier = Modifier
                    .weight(1.7f)
                    .testTag("proxy_bank_host")
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedTextField(
                value = portText,
                onValueChange = { input ->
                    if (input.all { it.isDigit() } && input.length <= 5) {
                        portText = input
                        error = null
                        testResult = null
                    }
                },
                label = { Text("Puerto") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("proxy_bank_port")
            )
        }
        OutlinedTextField(
            value = username,
            onValueChange = { username = it; testResult = null },
            label = { Text("Usuario (opcional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; testResult = null },
            label = { Text("Contraseña (opcional)") },
            singleLine = true,
            visualTransformation = if (showPassword) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        imageVector = if (showPassword) {
                            Icons.Rounded.VisibilityOff
                        } else {
                            Icons.Rounded.Visibility
                        },
                        contentDescription = if (showPassword) {
                            "Ocultar contraseña"
                        } else {
                            "Mostrar contraseña"
                        },
                        tint = SlateTextMuted
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val parsed = ProxyConfig.parseInput(
                        selectedType = type,
                        rawHost = host,
                        rawPortText = portText,
                        rawUsername = username,
                        rawPassword = password
                    ).getOrElse { err ->
                        error = err.message ?: "Proxy inválido."
                        testResult = null
                        return@OutlinedButton
                    }
                    type = parsed.type
                    host = parsed.host
                    portText = parsed.port.toString()
                    username = parsed.username
                    password = parsed.password
                    error = null
                    testResult = null
                    testing = true
                    scope.launch {
                        testResult = ProxyTester.test(parsed)
                        testing = false
                    }
                },
                enabled = !testing && !detecting,
                border = BorderStroke(1.dp, AmberProxy.copy(alpha = 0.6f)),
                modifier = Modifier
                    .weight(1f)
                    .testTag("proxy_bank_test_button")
            ) {
                if (testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = AmberProxy
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.NetworkCheck,
                        contentDescription = null,
                        tint = AmberProxy,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Probar", color = AmberProxy, maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = {
                    val parsed = ProxyConfig.parseInput(
                        selectedType = type,
                        rawHost = host,
                        rawPortText = portText,
                        rawUsername = username,
                        rawPassword = password
                    ).getOrElse { err ->
                        error = err.message ?: "Proxy inválido."
                        testResult = null
                        return@OutlinedButton
                    }
                    host = parsed.host
                    portText = parsed.port.toString()
                    username = parsed.username
                    password = parsed.password
                    error = null
                    testResult = null
                    detecting = true
                    scope.launch {
                        val detected = ProxyTester.detectAndTest(parsed)
                        detected.detectedType?.let { type = it }
                        testResult = detected.result
                        detecting = false
                    }
                },
                enabled = !testing && !detecting,
                border = BorderStroke(1.dp, CyberTeal.copy(alpha = 0.6f)),
                modifier = Modifier
                    .weight(1f)
                    .testTag("proxy_bank_detect_button")
            ) {
                if (detecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = CyberTeal
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = CyberTeal,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Auto", color = CyberTeal, maxLines = 1)
                }
            }
        }
        testResult?.let { result ->
            val accent = if (result.ok) CyberTeal else CoralAlert
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (result.ok) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.ErrorOutline
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = result.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = accent
                    )
                }
            }
        }
        error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = CoralAlert)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onCancel) { Text("Cancelar") }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    val parsed = ProxyConfig.parseInput(
                        selectedType = type,
                        rawHost = host,
                        rawPortText = portText,
                        rawUsername = username,
                        rawPassword = password
                    ).getOrElse { err ->
                        error = err.message ?: "Proxy inválido."
                        return@Button
                    }
                    onSave(
                        SavedProxyEntity(
                            id = initial?.id ?: 0,
                            label = label.trim(),
                            proxyType = parsed.type.name,
                            host = parsed.host,
                            port = parsed.port,
                            username = parsed.username,
                            password = parsed.password,
                            createdAt = initial?.createdAt
                                ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                },
                modifier = Modifier.testTag("proxy_bank_save_button")
            ) { Text("Guardar") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProxyBankImportForm(
    existing: List<SavedProxyEntity>,
    onCancel: () -> Unit,
    onImport: (List<SavedProxyEntity>) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var defaultType by remember { mutableStateOf(ProxyType.HTTP) }
    val preview = remember(text, defaultType, existing) {
        ProxyBankRules.parseImport(text, defaultType, existing)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "Pega un proxy por línea. Formatos: host:puerto, " +
                "host:puerto:usuario:contraseña, " +
                "usuario:contraseña@host:puerto, con http:// https:// " +
                "o socks5:// delante si quieres. El texto contiene " +
                "credenciales: pégalo solo desde una fuente confiable.",
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextMuted
        )
        Text(
            "Tipo por defecto (líneas sin esquema):",
            style = MaterialTheme.typography.labelMedium,
            color = SlateTextPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ProxyType.entries.filter { it != ProxyType.DIRECT }.forEach { candidate ->
                FilterChip(
                    selected = defaultType == candidate,
                    onClick = { defaultType = candidate },
                    label = { Text(candidate.displayName) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = HighestContainer,
                        labelColor = SlateTextSecondary,
                        selectedContainerColor = AmberProxy.copy(alpha = 0.2f),
                        selectedLabelColor = AmberProxy
                    )
                )
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Proxies, uno por línea") },
            minLines = 5,
            maxLines = 10,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("proxy_bank_import_text")
        )
        if (text.isNotBlank()) {
            Text(
                "Vista previa: ${preview.valid.size} válido(s), " +
                    "${preview.duplicates} duplicado(s), " +
                    "${preview.errors.size} con error. " +
                    "Nada se guarda hasta confirmar.",
                style = MaterialTheme.typography.bodySmall,
                color = if (preview.valid.isNotEmpty()) CyberTeal else SlateTextMuted
            )
            preview.errors.take(10).forEach { error ->
                Text(
                    "Línea ${error.lineNumber}: ${error.reason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CoralAlert
                )
            }
            if (preview.errors.size > 10) {
                Text(
                    "…y ${preview.errors.size - 10} error(es) más.",
                    style = MaterialTheme.typography.labelSmall,
                    color = CoralAlert
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onCancel) { Text("Cancelar") }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { onImport(preview.valid) },
                enabled = preview.valid.isNotEmpty(),
                modifier = Modifier.testTag("proxy_bank_import_confirm")
            ) { Text("Importar ${preview.valid.size}") }
        }
    }
}

/**
 * Selector para crear/editar perfil: elegir rellena el formulario,
 * no guarda el perfil.
 */
@Composable
fun ProxyBankPickerDialog(
    entries: List<SavedProxyEntity>,
    allProfiles: List<TabProfileEntity> = emptyList(),
    excludeProfileId: String? = null,
    onDismiss: () -> Unit,
    onSelect: (SavedProxyEntity) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = entries.filter { entry ->
        search.isBlank() ||
            entry.displayLabel().contains(search, ignoreCase = true) ||
            entry.host.contains(search, ignoreCase = true)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MidnightSurface,
        titleContentColor = SlateTextPrimary,
        textContentColor = SlateTextSecondary,
        title = { Text("Seleccionar del banco (${entries.size} disp.)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Buscar") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("proxy_bank_picker_search")
                )
                if (filtered.isEmpty()) {
                    Text(
                        "No hay proxies en el banco. Agrégalos desde " +
                            "Banco de proxies en el menú.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextMuted
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.id }) { entry ->
                            val inUseCount = remember(allProfiles, entry, excludeProfileId) {
                                ProxyBankRules.inUseCount(allProfiles, entry, excludeProfileId)
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = HighestContainer,
                                border = BorderStroke(
                                    1.dp,
                                    HairlineBorder.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(entry) }
                                    .testTag("proxy_bank_picker_item_${entry.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = 10.dp,
                                        vertical = 8.dp
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = entry.displayLabel(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SlateTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (inUseCount > 0) {
                                            ProxyInUseBadge(
                                                count = inUseCount,
                                                modifier = Modifier.testTag(
                                                    "proxy_bank_picker_in_use_${entry.id}"
                                                )
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${ProxyType.fromString(entry.proxyType).displayName} " +
                                            "${entry.host}:${entry.port}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
