package com.dynamicframe.presentation.update

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dynamicframe.domain.model.AppUpdateState
import com.dynamicframe.presentation.device.LocalDeviceProfile
import com.dynamicframe.ui.theme.NostalgiaActionButton

/** ViewModel de actualización compartido por toda la Activity. */
@Composable
fun rememberAppUpdateViewModel(): AppUpdateViewModel {
    val activity = LocalContext.current as ComponentActivity
    return hiltViewModel(activity)
}

/** Fila de Ajustes › Sistema: estado de la versión y acción principal. */
@Composable
fun AppUpdateSettingsItem(viewModel: AppUpdateViewModel = rememberAppUpdateViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val device = LocalDeviceProfile.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = if (device.isTv) 10.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                Icons.Default.SystemUpdate, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.size(if (device.isTv) 26.dp else 22.dp)
            )
            Column {
                Text("Actualizar la app", fontSize = if (device.isTv) 16.sp else 14.sp)
                Text(
                    statusText(state, viewModel.currentVersion),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }
        }
        UpdateProgress(state)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            UpdateActions(state, viewModel, compact = true)
        }
        Text(
            text = if (viewModel.isDebugBuild) {
                "Build de desarrollo: la versión de GitHub se instala como app aparte (sin «.debug»)."
            } else {
                "Descarga la última versión publicada en GitHub e instala encima, sin perder tus ajustes. " +
                    "La primera vez Android pide permitir «instalar apps desconocidas»."
            },
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            modifier = Modifier.padding(start = 38.dp, end = 8.dp)
        )
    }
}

/**
 * Aviso al abrir la app cuando hay versión nueva. No se muestra si la app
 * arrancó directamente en reproducción (modo marco) para no tapar las fotos.
 */
@Composable
fun AppUpdatePrompt(enabled: Boolean, viewModel: AppUpdateViewModel = rememberAppUpdateViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dismissed by viewModel.promptDismissed.collectAsStateWithLifecycle()
    LaunchedEffect(enabled) { if (enabled) viewModel.checkOnStartup() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    val show = enabled && !dismissed && when (state) {
        is AppUpdateState.Available, is AppUpdateState.Downloading,
        is AppUpdateState.ReadyToInstall, is AppUpdateState.NeedsInstallPermission -> true
        else -> false
    }
    if (!show) return

    val info = when (val s = state) {
        is AppUpdateState.Available -> s.info
        is AppUpdateState.Downloading -> s.info
        is AppUpdateState.ReadyToInstall -> s.info
        is AppUpdateState.NeedsInstallPermission -> s.info
        else -> return
    }

    AlertDialog(
        onDismissRequest = { viewModel.dismissPrompt() },
        icon = { Icon(Icons.Default.SystemUpdate, contentDescription = null) },
        title = { Text("Nueva versión v${info.versionName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Tienes la v${viewModel.currentVersion}. Se instala encima y conserva tus ajustes.")
                if (info.notes.isNotBlank()) {
                    Column(
                        modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())
                    ) {
                        Text(info.notes, fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                    }
                }
                UpdateProgress(state)
                Text(statusText(state, viewModel.currentVersion), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        },
        confirmButton = { UpdateActions(state, viewModel, compact = false) },
        dismissButton = {
            if (state !is AppUpdateState.Downloading) {
                NostalgiaActionButton(text = "Más tarde", onClick = { viewModel.dismissPrompt() })
            }
        }
    )
}

@Composable
private fun UpdateProgress(state: AppUpdateState) {
    if (state is AppUpdateState.Downloading) {
        val p = state.progress
        if (p != null) {
            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun UpdateActions(state: AppUpdateState, viewModel: AppUpdateViewModel, compact: Boolean) {
    when (state) {
        AppUpdateState.Idle, is AppUpdateState.UpToDate, is AppUpdateState.Error ->
            NostalgiaActionButton(
                text = if (state is AppUpdateState.Error) "Reintentar" else "Buscar actualización",
                icon = Icons.Default.Refresh,
                onClick = { viewModel.check() }
            )
        AppUpdateState.Checking -> Unit
        is AppUpdateState.Available ->
            NostalgiaActionButton(
                text = if (compact) "Descargar v${state.info.versionName}" else "Actualizar",
                icon = Icons.Default.Download,
                onClick = { viewModel.download() }
            )
        is AppUpdateState.Downloading ->
            NostalgiaActionButton(text = "Cancelar", icon = Icons.Default.Close, onClick = { viewModel.cancelDownload() })
        is AppUpdateState.ReadyToInstall, is AppUpdateState.NeedsInstallPermission ->
            NostalgiaActionButton(text = "Instalar", icon = Icons.Default.InstallMobile, onClick = { viewModel.install() })
    }
}

private fun statusText(state: AppUpdateState, current: String): String = when (state) {
    AppUpdateState.Idle -> "Versión instalada v$current"
    AppUpdateState.Checking -> "Buscando en GitHub…"
    is AppUpdateState.UpToDate -> "Estás en la última versión (v${state.currentVersion})"
    is AppUpdateState.Available -> "Disponible v${state.info.versionName}" +
        (if (state.info.sizeBytes > 0) " · ${formatMb(state.info.sizeBytes)}" else "")
    is AppUpdateState.Downloading -> state.progress?.let { "Descargando… ${(it * 100).toInt()} %" } ?: "Descargando…"
    is AppUpdateState.ReadyToInstall -> "Descargada. Confirma la instalación en la pantalla de Android."
    is AppUpdateState.NeedsInstallPermission ->
        "Permite «Instalar apps desconocidas» para DynamicFrame y vuelve; la instalación seguirá sola."
    is AppUpdateState.Error -> state.message
}

private fun formatMb(bytes: Long): String = "%.1f MB".format(bytes / 1_048_576f)
