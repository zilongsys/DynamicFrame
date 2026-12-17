package com.dynamicframe.presentation.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dynamicframe.domain.pairing.PhonePairing
import com.dynamicframe.domain.pairing.ReceiveTarget
import com.dynamicframe.domain.repository.PhotoReceiver
import com.dynamicframe.domain.slideshow.SlideshowEngine
import com.dynamicframe.domain.usecase.GetSlideshowConfigUseCase
import com.dynamicframe.domain.usecase.UpdateSlideshowConfigUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ReceiveUiState {
    data object Idle : ReceiveUiState
    data object Starting : ReceiveUiState
    data class Ready(
        val url: String,
        val code: String,
        val target: ReceiveTarget,
        /** Al llegar la primera foto, el marco dejará de mostrar la galería y usará carpetas. */
        val switchesFromGallery: Boolean,
        val receivedCount: Int = 0,
        val lastName: String? = null,
    ) : ReceiveUiState
    data class Error(val message: String) : ReceiveUiState
}

@HiltViewModel
class ReceiveFromPhoneViewModel @Inject constructor(
    private val receiver: PhotoReceiver,
    private val getConfig: GetSlideshowConfigUseCase,
    private val updateConfig: UpdateSlideshowConfigUseCase,
    private val slideshowEngine: SlideshowEngine,
) : ViewModel() {

    private val _state = MutableStateFlow<ReceiveUiState>(ReceiveUiState.Idle)
    val state: StateFlow<ReceiveUiState> = _state.asStateFlow()

    private var collectJob: Job? = null
    private var reloadJob: Job? = null
    private var folderRegistered = false

    fun start() {
        if (_state.value is ReceiveUiState.Starting || _state.value is ReceiveUiState.Ready) return
        _state.value = ReceiveUiState.Starting
        viewModelScope.launch {
            val config = runCatching { getConfig() }.getOrNull()
            if (config == null) {
                _state.value = ReceiveUiState.Error("No se pudo leer la configuración.")
                return@launch
            }
            val target = PhonePairing.targetFor(config, receiver.canWriteGallery)
            val code = PhonePairing.newCode()
            folderRegistered = false
            receiver.start(code, target)
                .onSuccess { url ->
                    _state.value = ReceiveUiState.Ready(
                        url = url,
                        code = code,
                        target = target,
                        switchesFromGallery = PhonePairing.switchesFromGallery(config, target),
                    )
                    collectReceived(target)
                }
                .onFailure { e ->
                    _state.value = ReceiveUiState.Error(e.message ?: "No se pudo abrir la conexión.")
                }
        }
    }

    private fun collectReceived(target: ReceiveTarget) {
        collectJob?.cancel()
        collectJob = viewModelScope.launch {
            receiver.received.collect { file ->
                if (target == ReceiveTarget.APP_FOLDER && !folderRegistered) {
                    registerAppFolder()
                    folderRegistered = true
                }
                val current = _state.value as? ReceiveUiState.Ready ?: return@collect
                _state.value = current.copy(receivedCount = current.receivedCount + 1, lastName = file.name)
                scheduleReload()
            }
        }
    }

    /** Añade «Desde el móvil» como carpeta de fotos y de vídeos (solo una vez). */
    private suspend fun registerAppFolder() {
        val uri = receiver.appFolderUri()
        updateConfig { c ->
            c.copy(
                photoFolderUris = if (uri in c.photoFolderUris) c.photoFolderUris else c.photoFolderUris + uri,
                videoFolderUris = if (uri in c.videoFolderUris) c.videoFolderUris else c.videoFolderUris + uri,
                disabledPhotoFolderUris = c.disabledPhotoFolderUris - uri,
                disabledVideoFolderUris = c.disabledVideoFolderUris - uri,
            )
        }
    }

    /** Recarga la lista del marco cuando dejan de llegar archivos unos segundos. */
    private fun scheduleReload() {
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            delay(RELOAD_QUIET_MS)
            runCatching { slideshowEngine.loadMedia() }
        }
    }

    fun stop() {
        collectJob?.cancel()
        receiver.stop()
        if (_state.value is ReceiveUiState.Ready && (_state.value as ReceiveUiState.Ready).receivedCount > 0) {
            reloadJob?.cancel()
            viewModelScope.launch { runCatching { slideshowEngine.loadMedia() } }
        }
        _state.value = ReceiveUiState.Idle
    }

    override fun onCleared() {
        receiver.stop()
        super.onCleared()
    }

    private companion object {
        const val RELOAD_QUIET_MS = 2_500L
    }
}
