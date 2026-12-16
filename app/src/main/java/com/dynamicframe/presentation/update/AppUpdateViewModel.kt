package com.dynamicframe.presentation.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dynamicframe.domain.model.AppUpdateDownload
import com.dynamicframe.domain.model.AppUpdateInfo
import com.dynamicframe.domain.model.AppUpdateState
import com.dynamicframe.domain.usecase.CheckAppUpdateUseCase
import com.dynamicframe.domain.usecase.DownloadAppUpdateUseCase
import com.dynamicframe.domain.usecase.InstallAppUpdateUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Actualización desde GitHub Releases. Se usa con alcance de Activity para que
 * el aviso al abrir (AppRoot) y Ajustes › Sistema compartan el mismo estado.
 */
@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val checkUpdate: CheckAppUpdateUseCase,
    private val downloadUpdate: DownloadAppUpdateUseCase,
    private val installUpdate: InstallAppUpdateUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    /** El aviso emergente se cerró con «Más tarde» en esta sesión. */
    private val _promptDismissed = MutableStateFlow(false)
    val promptDismissed: StateFlow<Boolean> = _promptDismissed.asStateFlow()

    val currentVersion: String get() = checkUpdate.currentVersion
    val isDebugBuild: Boolean get() = checkUpdate.isDebugBuild

    private var startupChecked = false
    private var job: Job? = null

    /** Comprobación silenciosa al abrir la app (solo release; errores no se muestran). */
    fun checkOnStartup() {
        if (startupChecked || isDebugBuild) return
        startupChecked = true
        check(silent = true)
    }

    fun check(silent: Boolean = false) {
        if (_state.value is AppUpdateState.Downloading) return
        job?.cancel()
        job = viewModelScope.launch {
            if (!silent) _state.value = AppUpdateState.Checking
            checkUpdate()
                .onSuccess { info ->
                    _state.value = if (info != null) AppUpdateState.Available(info)
                    else if (silent) AppUpdateState.Idle
                    else AppUpdateState.UpToDate(currentVersion)
                }
                .onFailure { e ->
                    _state.value = if (silent) AppUpdateState.Idle
                    else AppUpdateState.Error(e.message ?: "No se pudo comprobar la versión.")
                }
        }
    }

    fun download() {
        val info = currentInfo() ?: return
        job?.cancel()
        job = viewModelScope.launch {
            _state.value = AppUpdateState.Downloading(info, 0f)
            runCatching {
                downloadUpdate(info).collect { step ->
                    when (step) {
                        is AppUpdateDownload.InProgress ->
                            _state.value = AppUpdateState.Downloading(info, step.progress)
                        is AppUpdateDownload.Completed -> {
                            _state.value = AppUpdateState.ReadyToInstall(info, step.filePath)
                            install()
                        }
                    }
                }
            }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.value = AppUpdateState.Error(e.message ?: "La descarga falló.")
            }
        }
    }

    fun cancelDownload() {
        val info = currentInfo()
        job?.cancel()
        _state.value = if (info != null) AppUpdateState.Available(info) else AppUpdateState.Idle
    }

    /** Lanza el instalador; si falta el permiso, abre el ajuste del sistema. */
    fun install() {
        val (info, path) = when (val s = _state.value) {
            is AppUpdateState.ReadyToInstall -> s.info to s.filePath
            is AppUpdateState.NeedsInstallPermission -> s.info to s.filePath
            else -> return
        }
        if (!installUpdate.canInstall()) {
            _state.value = AppUpdateState.NeedsInstallPermission(info, path)
            installUpdate.openPermissionSettings().onFailure { e ->
                _state.value = AppUpdateState.Error(e.message ?: "Activa «Instalar apps desconocidas» para DynamicFrame.")
            }
            return
        }
        _state.value = AppUpdateState.ReadyToInstall(info, path)
        installUpdate(path).onFailure { e ->
            _state.value = AppUpdateState.Error(e.message ?: "No se pudo abrir el instalador.")
        }
    }

    /** Al volver del ajuste de permisos, continúa la instalación si ya se concedió. */
    fun onResume() {
        val s = _state.value
        if (s is AppUpdateState.NeedsInstallPermission && installUpdate.canInstall()) install()
    }

    fun dismissPrompt() {
        _promptDismissed.value = true
    }

    private fun currentInfo(): AppUpdateInfo? = when (val s = _state.value) {
        is AppUpdateState.Available -> s.info
        is AppUpdateState.Downloading -> s.info
        is AppUpdateState.ReadyToInstall -> s.info
        is AppUpdateState.NeedsInstallPermission -> s.info
        else -> null
    }
}
