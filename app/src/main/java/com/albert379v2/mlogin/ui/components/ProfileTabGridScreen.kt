package com.albert379v2.mlogin.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.albert379v2.mlogin.browser.TabLiveState
import com.albert379v2.mlogin.data.TabEntity
import com.albert379v2.mlogin.data.TabProfileEntity
import com.albert379v2.mlogin.data.TabRepository
import com.albert379v2.mlogin.ui.theme.AmberProxy
import com.albert379v2.mlogin.ui.theme.CoralAlert
import com.albert379v2.mlogin.ui.theme.CyberTeal
import com.albert379v2.mlogin.ui.theme.ElevatedContainer
import com.albert379v2.mlogin.ui.theme.HairlineBorder
import com.albert379v2.mlogin.ui.theme.MidnightSurface
import com.albert379v2.mlogin.ui.theme.ObsidianBg
import com.albert379v2.mlogin.ui.theme.OnCyberTeal
import com.albert379v2.mlogin.ui.theme.SlateTextMuted
import com.albert379v2.mlogin.ui.theme.SlateTextPrimary
import com.albert379v2.mlogin.ui.theme.SlateTextSecondary
import com.albert379v2.mlogin.ui.theme.TealContainer

/**
 * Cuadrícula de PESTAÑAS del perfil activo (Paso 4, nivel b).
 *
 * Solo muestra las [TabEntity] de [profile]: cada tarjeta es una
 * pestaña (título, URL, miniatura solo en la activa — hay una
 * miniatura por perfil en disco — y estado viva/dormida). Tocar una
 * tarjeta la hace visible; la X cierra esa pestaña (no el perfil);
 * "Nueva pestaña" crea una hija dentro del perfil.
 *
 * El encabezado muestra el nombre del perfil, el contador de pestañas,
 * el botón "Perfiles" (volver a la lista SIN detener el perfil, Paso 5)
 * y el botón Stop (detener el perfil). Crear un perfil nuevo solo se
 * hace desde esa lista, nunca desde aquí.
 */
@Composable
fun ProfileTabGridScreen(
    profile: TabProfileEntity,
    tabs: List<TabEntity>,
    activeTabId: String?,
    launchedTabIds: Set<String>,
    suspendedTabIds: Set<String>,
    activeTabLiveState: TabLiveState?,
    thumbnails: Map<String, Bitmap>,
    canCreateNewTab: Boolean,
    canReturnToActiveTab: Boolean,
    onSelectTab: (TabEntity) -> Unit,
    onCloseTab: (TabEntity) -> Unit,
    onCreateNewTab: () -> Unit,
    onBackToProfiles: () -> Unit,
    onReturnToActiveTab: () -> Unit,
    /**
     * Paso 5 (keep-alive): Stop explícito del perfil activo desde
     * dentro del navegador. "Perfiles" ya NO detiene: solo va a la
     * lista. Sin Stop, el perfil se queda activo hasta el auto-stop
     * de 30 minutos en segundo plano.
     */
    onStopProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val barrierInteractionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .clickable(
                interactionSource = barrierInteractionSource,
                indication = null,
                onClick = {}
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("profile_tab_grid")
    ) {
        // Header: nombre del perfil, contador, Perfiles / Volver / Stop / +.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MidnightSurface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.label,
                    style = MaterialTheme.typography.headlineSmall,
                    color = SlateTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (canCreateNewTab) {
                        com.albert379v2.mlogin.ui.theme.ChromeBlueContainer
                    } else {
                        AmberProxy.copy(alpha = 0.2f)
                    }
                ) {
                    Text(
                        text = "${tabs.size} / ${TabRepository.MAX_TABS_PER_PROFILE} pestañas",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (canCreateNewTab) {
                            com.albert379v2.mlogin.ui.theme.ChromeBlue
                        } else {
                            AmberProxy
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (!canCreateNewTab) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Límite máximo alcanzado (10/10)",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberProxy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onBackToProfiles,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("profile_tab_back_to_profiles_button")
                ) {
                    Text(
                        text = "Perfiles",
                        style = MaterialTheme.typography.labelMedium,
                        color = SlateTextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))

                if (canReturnToActiveTab) {
                    TextButton(
                        onClick = onReturnToActiveTab,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("profile_tab_back_to_tab_button")
                    ) {
                        Text(
                            text = "Volver",
                            style = MaterialTheme.typography.labelMedium,
                            color = SlateTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                FilledIconButton(
                    onClick = onStopProfile,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = CoralAlert,
                        contentColor = OnCyberTeal
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("profile_tab_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "Detener perfil"
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))

                FilledIconButton(
                    onClick = onCreateNewTab,
                    enabled = canCreateNewTab,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = com.albert379v2.mlogin.ui.theme.ChromeBlue,
                        contentColor = com.albert379v2.mlogin.ui.theme.OnChromeBlue,
                        disabledContainerColor = ElevatedContainer,
                        disabledContentColor = SlateTextMuted
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("profile_tab_new_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Nueva pestaña"
                    )
                }
            }
        }

        if (tabs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "«${profile.label}» no tiene pestañas.",
                        style = MaterialTheme.typography.titleMedium,
                        color = SlateTextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Crea la primera pestaña de este perfil.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateTextSecondary
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onCreateNewTab,
                        enabled = canCreateNewTab,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberTeal,
                            contentColor = OnCyberTeal
                        ),
                        modifier = Modifier.testTag("profile_tab_empty_create_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Nueva pestaña")
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(tabs, key = { it.id }) { tab ->
                    val isActive = tab.id == activeTabId
                    // Título/URL frescos solo para la pestaña activa (el
                    // liveState va por id de perfil); las demás usan Room.
                    val liveTitle = if (isActive) {
                        activeTabLiveState?.title?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                    val liveUrl = if (isActive) {
                        activeTabLiveState?.url?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                    ProfileTabCard(
                        tab = tab,
                        title = liveTitle ?: tab.title.ifBlank { "Nueva pestaña" },
                        url = liveUrl ?: tab.url,
                        thumbnail = if (isActive) {
                            thumbnails[tab.id] ?: thumbnails[profile.id]
                        } else {
                            null
                        },
                        isActive = isActive,
                        isLaunched = tab.id in launchedTabIds,
                        isSuspended = tab.id in suspendedTabIds,
                        onSelect = { onSelectTab(tab) },
                        onClose = { onCloseTab(tab) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileTabCard(
    tab: TabEntity,
    title: String,
    url: String,
    thumbnail: Bitmap?,
    isActive: Boolean,
    isLaunched: Boolean,
    isSuspended: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ElevatedContainer,
        border = BorderStroke(
            width = if (isActive) 2.dp else 1.dp,
            color = if (isActive) {
                com.albert379v2.mlogin.ui.theme.ChromeBlue
            } else {
                HairlineBorder.copy(alpha = 0.7f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onSelect)
            .testTag("profile_tab_card_${tab.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianBg),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null && !thumbnail.isRecycled) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = "Miniatura de la pestaña",
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = SlateTextMuted,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = SlateTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = url.removePrefix("https://").removePrefix("http://"),
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isActive) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = TealContainer
                        ) {
                            Text(
                                text = "Activa",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyberTeal,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (isSuspended) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ElevatedContainer
                        ) {
                            Text(
                                text = "Dormida",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else if (isLaunched && !isActive) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ElevatedContainer
                        ) {
                            Text(
                                text = "Viva",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("profile_tab_close_${tab.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cerrar pestaña",
                    tint = SlateTextSecondary
                )
            }
        }
    }
}
