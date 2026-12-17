package com.dynamicframe.domain.slideshow

import com.dynamicframe.domain.model.DayClock
import com.dynamicframe.domain.model.MediaItem
import com.dynamicframe.domain.model.MediaType
import com.dynamicframe.domain.model.PhotoMemories
import com.dynamicframe.domain.model.SlideshowConfig
import com.dynamicframe.domain.model.SlideshowState
import com.dynamicframe.domain.model.withDayProfile
import com.dynamicframe.domain.repository.AppDebugLogger
import com.dynamicframe.domain.repository.MediaDimensionsReader
import com.dynamicframe.domain.usecase.GetSlideshowItemsUseCase
import com.dynamicframe.domain.usecase.ObserveSlideshowConfigUseCase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SlideshowEngine internal constructor(
    private val getSlideshowItems: GetSlideshowItemsUseCase,
    private val observeConfig: ObserveSlideshowConfigUseCase,
    private val dimensionsReader: MediaDimensionsReader,
    private val debug: AppDebugLogger,
    /** Hilo del estado del motor (principal en la app; uno propio en los tests). */
    private val mainDispatcher: CoroutineDispatcher,
    private val ioDispatcher: CoroutineDispatcher,
) {
    @Inject constructor(
        getSlideshowItems: GetSlideshowItemsUseCase,
        observeConfig: ObserveSlideshowConfigUseCase,
        dimensionsReader: MediaDimensionsReader,
        debug: AppDebugLogger,
    ) : this(getSlideshowItems, observeConfig, dimensionsReader, debug, Dispatchers.Main, Dispatchers.IO)

    private val scope = CoroutineScope(mainDispatcher + SupervisorJob())
    private val loadMutex = Mutex()

    private val _state = MutableStateFlow(SlideshowState())
    val state: StateFlow<SlideshowState> = _state.asStateFlow()

    private val _config = MutableStateFlow(SlideshowConfig())
    val config: StateFlow<SlideshowConfig> = _config.asStateFlow()

    private var mediaItems: List<MediaItem> = emptyList()
    private var shuffledItems: List<MediaItem> = emptyList()
    private var timerJob: Job? = null
    private var transitionJob: Job? = null
    private var isInitialized = false
    private var lastMediaKey: String = ""
    private var lastScheduleKey: String = ""
    /** Errores de reproducción consecutivos; evita bucle infinito si todos los medios fallan. */
    private var consecutiveErrors = 0
    /** Se incrementa en cada navegación para forzar el reinicio de un vídeo repetido. */
    private var playTokenCounter = 0
    private var navigationJob: Job? = null

    // ── Encuadre inteligente (verticales en pareja) ──────────────────────────
    /** La pantalla de reproducción es horizontal (en vertical no tiene sentido emparejar). */
    private var landscapeViewport = false
    /** id → vertical, leído del archivo cuando el índice no trae medidas. */
    private val portraitCache = HashMap<String, Boolean>()
    /** Parejas ya mostradas: primera → acompañante y acompañante → primera. */
    private val partnerOf = HashMap<String, String>()
    private val firstOf = HashMap<String, String>()
    private var pairingJob: Job? = null

    init {
        scope.launch {
            // Con perfiles por hora, la configuración efectiva cambia sola al pasar de franja.
            combine(observeConfig(), DayClock.ticks()) { raw, minute -> raw.withDayProfile(minute) }
                .distinctUntilChanged()
                .collect { config ->
                val previousConfig = _config.value
                _config.value = config

                if (previousConfig.pairPortraits != config.pairPortraits && mediaItems.isNotEmpty()) {
                    refreshPairingForCurrent()
                }

                val mediaKey = "${config.photoFolderUris}|${config.videoFolderUris}|" +
                    "${config.disabledPhotoFolderUris}|${config.disabledVideoFolderUris}|" +
                    "${config.mediaContentFilter}|${config.selectedAlbumIds}"
                if (mediaKey != lastMediaKey) {
                    lastMediaKey = mediaKey
                    if (isInitialized) loadMedia()
                } else if (
                    (previousConfig.photoShuffle != config.photoShuffle ||
                        previousConfig.videoShuffle != config.videoShuffle) &&
                    mediaItems.isNotEmpty()
                ) {
                    applyShuffleKeepingCurrent(config)
                }

                val scheduleKey = "${config.intervalSeconds}|${config.videoPlayFull}|${config.loop}"
                if (scheduleKey != lastScheduleKey) {
                    lastScheduleKey = scheduleKey
                    if (_state.value.isPlaying) scheduleNext()
                }
            }
        }
    }

    suspend fun initialize() {
        if (isInitialized) return
        // Configuración real (con el perfil de la hora) antes de la primera carga.
        runCatching { observeConfig().first() }.getOrNull()?.let {
            _config.value = it.withDayProfile(DayClock.minuteOfDay())
        }
        loadMedia()
        isInitialized = true
        lastScheduleKey = scheduleKeyFor(_config.value)
    }

    suspend fun loadMedia() = loadMutex.withLock {
        debug.d("Slideshow", "loadMedia() iniciado")
        val previous = _state.value
        val result = withContext(ioDispatcher) { getSlideshowItems(
                _config.value.takeIf { it.dayProfilesEnabled }?.mediaContentFilter
            ) }
        withContext(mainDispatcher) {
            result.onSuccess { items ->
                mediaItems = items
                shuffledItems = buildPlaylist(items, _config.value, System.currentTimeMillis())

                if (shuffledItems.isEmpty()) {
                    timerJob?.cancel()
                    debug.w("Slideshow", "loadMedia: sin medios")
                    _state.value = previous.copy(
                        totalItems = 0,
                        allItems = emptyList(),
                        playlistItems = emptyList(),
                        currentItem = null,
                        currentIndex = 0,
                        nextItem = null,
                        error = "No hay fotos o videos. Configura carpetas en Ajustes."
                    )
                    return@withContext
                }

                val previousId = previous.currentItem?.id
                val newIndex = when {
                    previousId != null -> {
                        val idx = shuffledItems.indexOfFirst { it.id == previousId }
                        if (idx >= 0) idx else previous.currentIndex.coerceIn(0, shuffledItems.lastIndex)
                    }
                    else -> previous.currentIndex.coerceIn(0, shuffledItems.lastIndex)
                }

                _state.value = previous.copy(
                    totalItems = items.size,
                    allItems = items,
                    playlistItems = shuffledItems,
                    currentIndex = newIndex,
                    currentItem = shuffledItems[newIndex],
                    pairedItem = null,
                    error = null,
                    isTransitioning = false
                )
                preloadNext(newIndex)
                refreshPairingForCurrent()
                if (_state.value.isPlaying) scheduleNext()
                debug.i("Slideshow", "loadMedia OK: ${items.size} medios, índice $newIndex")
            }.onFailure { e ->
                debug.e("Slideshow", "loadMedia falló", e.message)
                _state.value = previous.copy(error = e.message ?: "Error al cargar medios")
            }
        }
    }

    private fun applyShuffleKeepingCurrent(config: SlideshowConfig) {
        val current = _state.value.currentItem ?: return
        shuffledItems = buildPlaylist(mediaItems, config, System.currentTimeMillis())
        val newIndex = shuffledItems.indexOfFirst { it.id == current.id }.let {
            if (it >= 0) it else 0
        }
        _state.value = _state.value.copy(
            playlistItems = shuffledItems,
            currentIndex = newIndex,
            currentItem = shuffledItems.getOrNull(newIndex),
            pairedItem = null,
        )
        preloadNext(newIndex)
        refreshPairingForCurrent()
    }

    fun start() {
        if (_state.value.isPlaying) return
        _state.value = _state.value.copy(isPlaying = true)
        scheduleNext()
    }

    fun beginSession(startPaused: Boolean = false) {
        timerJob?.cancel()
        transitionJob?.cancel()
        consecutiveErrors = 0
        if (mediaItems.isEmpty()) {
            debug.w("Slideshow", "beginSession: playlist vacía")
            _state.value = _state.value.copy(
                isPlaying = false,
                error = "No hay fotos o videos. Configura carpetas en Ajustes."
            )
            return
        }
        val config = _config.value
        shuffledItems = buildPlaylist(mediaItems, config, System.currentTimeMillis())
        val startsWithMemory = config.memoriesFirst &&
            PhotoMemories.isMemory(shuffledItems.first(), System.currentTimeMillis())
        val startIndex = if (startsWithMemory) {
            0
        } else if (config.photoShuffle || config.videoShuffle) {
            shuffledItems.indices.random()
        } else {
            0
        }
        val item = shuffledItems[startIndex]
        _state.value = _state.value.copy(
            playlistItems = shuffledItems,
            currentIndex = startIndex,
            currentItem = item,
            pairedItem = null,
            isPlaying = !startPaused,
            isTransitioning = false,
            playToken = ++playTokenCounter
        )
        preloadNext(startIndex)
        refreshPairingForCurrent()
        if (!startPaused) scheduleNext()
        debug.i("Slideshow", "beginSession índice=$startIndex tipo=${item.type} paused=$startPaused")
    }

    /** Si devuelve suspend, se espera antes de cambiar de diapositiva (p. ej. fondo dinámico listo). */
    private var beforeNavigate: (suspend (MediaItem) -> Unit)? = null

    fun setBeforeNavigate(block: (suspend (MediaItem) -> Unit)?) {
        beforeNavigate = block
    }

    fun pause() {
        _state.value = _state.value.copy(isPlaying = false)
        timerJob?.cancel()
    }

    fun releaseCurrentForDelete() {
        timerJob?.cancel()
        transitionJob?.cancel()
        pairingJob?.cancel()
        _state.value = _state.value.copy(
            currentItem = null,
            pairedItem = null,
            nextItem = null,
            isTransitioning = false
        )
    }

    fun stop() {
        pause()
        transitionJob?.cancel()
        pairingJob?.cancel()
        navigationJob?.cancel()
        _state.value = SlideshowState()
        mediaItems = emptyList()
        shuffledItems = emptyList()
        partnerOf.clear()
        firstOf.clear()
    }

    fun next() {
        consecutiveErrors = 0
        val nextIdx = nextIndex() ?: return
        navigateTo(nextIdx)
    }

    fun previous() {
        if (shuffledItems.isEmpty()) return
        consecutiveErrors = 0
        val currentIndex = _state.value.currentIndex
        val prevIndex = if (currentIndex > 0) currentIndex - 1 else shuffledItems.lastIndex
        navigateTo(pairStartFor(prevIndex))
    }

    fun jumpTo(index: Int) {
        if (shuffledItems.isEmpty()) return
        consecutiveErrors = 0
        navigateTo(pairStartFor(index.coerceIn(0, shuffledItems.lastIndex)))
    }

    /** La pantalla de reproducción indica si es horizontal; solo ahí se emparejan verticales. */
    fun setLandscapeViewport(landscape: Boolean) {
        if (landscapeViewport == landscape) return
        landscapeViewport = landscape
        if (mediaItems.isNotEmpty()) refreshPairingForCurrent()
    }

    fun selectPreviewIndex(index: Int) = jumpTo(index)

    fun removeItem(itemId: String) {
        val removeIndex = _state.value.currentIndex
        mediaItems = mediaItems.filter { it.id != itemId }
        // Filtramos shuffledItems directamente para PRESERVAR el orden aleatorio actual.
        // Si llamáramos a buildPlaylist() se volvería a barajar y el resto de la sesión
        // cambiaría de orden de forma inesperada para el usuario.
        shuffledItems = shuffledItems.filter { it.id != itemId }

        if (shuffledItems.isEmpty()) {
            timerJob?.cancel()
            _state.value = _state.value.copy(
                currentItem = null,
                currentIndex = 0,
                totalItems = 0,
                allItems = emptyList(),
                playlistItems = emptyList(),
                nextItem = null,
                error = "No hay fotos o videos. Configura carpetas en Ajustes."
            )
            return
        }

        val newIndex = removeIndex.coerceIn(0, shuffledItems.lastIndex)
        _state.value = _state.value.copy(
            totalItems = mediaItems.size,
            allItems = mediaItems,
            playlistItems = shuffledItems,
            currentIndex = newIndex,
            currentItem = shuffledItems[newIndex],
            pairedItem = null,
            isTransitioning = false
        )
        preloadNext(newIndex)
        refreshPairingForCurrent()
        if (_state.value.isPlaying) scheduleNext()
    }

    fun onVideoCompleted() {
        if (!_state.value.isPlaying) return
        if (!_config.value.videoPlayFull) return
        consecutiveErrors = 0
        skipToNextOrPause()
    }

    /** Error de reproducción o carga: saltar al siguiente medio sin detener el slideshow. */
    fun onPlaybackError() {
        if (!_state.value.isPlaying) return
        consecutiveErrors++
        debug.w("Slideshow", "onPlaybackError #$consecutiveErrors → saltar", _state.value.currentItem?.uri)

        // Si han fallado tantos medios como hay en la lista, todos están rotos: parar.
        if (shuffledItems.isNotEmpty() && consecutiveErrors >= shuffledItems.size) {
            debug.e("Slideshow", "Todos los medios fallaron ($consecutiveErrors), pausando")
            pause()
            transitionJob?.cancel()
            _state.value = _state.value.copy(
                isTransitioning = false,
                error = "No se pudieron reproducir los medios. Revisa las carpetas en Ajustes."
            )
            consecutiveErrors = 0
            return
        }
        skipToNextOrPause()
    }

    private fun skipToNextOrPause() {
        val nextIdx = nextIndex()
        if (nextIdx == null) pause() else navigateTo(nextIdx)
    }

    private fun scheduleNext() {
        timerJob?.cancel()
        val currentItem = _state.value.currentItem ?: return

        if (currentItem.type == MediaType.VIDEO && _config.value.videoPlayFull) {
            return
        }

        val intervalMs = _config.value.intervalSeconds * 1000L
        // Si hay una transición en curso (navigateTo la marca como isTransitioning=true),
        // esperar a que termine antes de empezar a contar el intervalo. Así el usuario
        // ve cada foto el tiempo configurado sin que la transición "robe" tiempo de display.
        // beginSession establece isTransitioning=false, por lo que el primer slide no
        // acumula este retardo extra.
        val transMs = if (_state.value.isTransitioning) {
            transitionMillis(_config.value.transition, _config.value.transitionDurationMs)
                .coerceAtLeast(0).toLong()
        } else 0L

        timerJob = scope.launch {
            delay(transMs + intervalMs)
            if (_state.value.isPlaying) {
                // El medio actual se mostró durante todo el intervalo sin error → reset.
                consecutiveErrors = 0
                skipToNextOrPause()
            }
        }
    }

    private fun navigateTo(index: Int) {
        timerJob?.cancel()
        transitionJob?.cancel()
        pairingJob?.cancel()
        if (shuffledItems.isEmpty()) return

        val safeIndex = index.coerceIn(0, shuffledItems.lastIndex)
        val hook = beforeNavigate
        if (hook == null && !pairingActive()) {
            applyNavigation(safeIndex, shuffledItems[safeIndex], pairedItem = null)
            return
        }
        navigationJob?.cancel()
        navigationJob = scope.launch {
            val partner = resolvePartner(safeIndex)
            if (shuffledItems.isEmpty()) return@launch
            val item = shuffledItems[safeIndex.coerceIn(0, shuffledItems.lastIndex)]
            hook?.invoke(item)
            if (shuffledItems.isEmpty()) return@launch
            val stillSafe = safeIndex.coerceIn(0, shuffledItems.lastIndex)
            applyNavigation(stillSafe, shuffledItems[stillSafe], validPartner(stillSafe, partner))
        }
    }

    private fun applyNavigation(safeIndex: Int, item: MediaItem, pairedItem: MediaItem?) {
        debug.d(
            "Slideshow",
            "navigateTo $safeIndex/${shuffledItems.lastIndex} ${item.type} ${item.name}" +
                (pairedItem?.let { " + ${it.name}" } ?: ""),
        )

        _state.value = _state.value.copy(
            playlistItems = shuffledItems,
            currentIndex = safeIndex,
            currentItem = item,
            pairedItem = pairedItem,
            isTransitioning = true,
            playToken = ++playTokenCounter
        )

        val itemId = item.id
        transitionJob = scope.launch {
            val ms = transitionMillis(_config.value.transition, _config.value.transitionDurationMs)
            delay(ms.coerceAtLeast(300).toLong())
            if (_state.value.currentItem?.id == itemId) {
                _state.value = _state.value.copy(isTransitioning = false)
            }
        }

        preloadNext(safeIndex)
        if (_state.value.isPlaying) {
            scheduleNext()
        }
    }

    private fun nextIndex(): Int? {
        if (shuffledItems.isEmpty()) return null
        val current = _state.value.currentIndex
        return PortraitPairing.nextIndex(shuffledItems.size, current, isCurrentPaired(current), _config.value.loop)
    }

    private fun preloadNext(currentIndex: Int) {
        if (shuffledItems.isEmpty()) return
        val nextIndex = PortraitPairing.nextIndex(
            shuffledItems.size, currentIndex, isCurrentPaired(currentIndex), loop = true,
        ) ?: 0
        _state.value = _state.value.copy(
            nextItem = shuffledItems.getOrNull(nextIndex)
        )
    }

    // ── Encuadre inteligente ─────────────────────────────────────────────────

    private fun pairingActive(): Boolean = landscapeViewport && _config.value.pairPortraits

    private fun isCurrentPaired(index: Int): Boolean {
        val paired = _state.value.pairedItem ?: return false
        return shuffledItems.getOrNull(index + 1)?.id == paired.id
    }

    /** Pareja solo si sigue justo detrás en la lista actual. */
    private fun validPartner(index: Int, partner: MediaItem?): MediaItem? =
        partner?.takeIf { shuffledItems.getOrNull(index + 1)?.id == it.id }

    /** Si [index] es la acompañante de una pareja ya vista, vuelve a la primera de la pareja. */
    private fun pairStartFor(index: Int): Int {
        val id = shuffledItems.getOrNull(index)?.id ?: return index
        val firstId = firstOf[id] ?: return index
        return if (shuffledItems.getOrNull(index - 1)?.id == firstId) index - 1 else index
    }

    private suspend fun isPortrait(item: MediaItem): Boolean {
        PortraitPairing.knownPortrait(item)?.let { return it }
        portraitCache[item.id]?.let { return it }
        val size = dimensionsReader.readDisplaySize(item)
        val portrait = size?.let { (w, h) -> PortraitPairing.isPortrait(w, h) } ?: false
        if (portraitCache.size > MAX_PORTRAIT_CACHE) portraitCache.clear()
        portraitCache[item.id] = portrait
        return portrait
    }

    /**
     * Busca otra vertical cerca y la coloca justo detrás de [index]. Solo reordena
     * hacia delante, para no mover lo que ya está en pantalla.
     */
    private suspend fun resolvePartner(index: Int): MediaItem? {
        if (!pairingActive()) return null
        val snapshot = shuffledItems
        val lookahead = if (index < _state.value.currentIndex) 1 else PortraitPairing.LOOKAHEAD
        val found = runCatching {
            PortraitPairing.findPartner(snapshot, index, lookahead) { isPortrait(it) }
        }.getOrNull() ?: return null
        if (shuffledItems !== snapshot) return null
        if (found != index + 1) {
            shuffledItems = PortraitPairing.moveNextTo(snapshot, index, found)
        }
        val first = shuffledItems[index]
        val partner = shuffledItems[index + 1]
        partnerOf[first.id] = partner.id
        firstOf[partner.id] = first.id
        return partner
    }

    /** Recalcula la pareja de la diapositiva actual (al empezar, al recargar o al borrar). */
    private fun refreshPairingForCurrent() {
        pairingJob?.cancel()
        val state = _state.value
        val current = state.currentItem ?: return
        if (!pairingActive()) {
            if (state.pairedItem != null) {
                _state.value = state.copy(pairedItem = null)
                preloadNext(state.currentIndex)
            }
            return
        }
        val index = state.currentIndex
        pairingJob = scope.launch {
            val partner = resolvePartner(index)
            val now = _state.value
            if (now.currentItem?.id != current.id || now.currentIndex != index) return@launch
            _state.value = now.copy(
                playlistItems = shuffledItems,
                pairedItem = validPartner(index, partner),
            )
            preloadNext(index)
        }
    }

    private fun scheduleKeyFor(config: SlideshowConfig): String =
        "${config.intervalSeconds}|${config.videoPlayFull}|${config.loop}"

    private companion object {
        const val MAX_PORTRAIT_CACHE = 2_000
    }
}
