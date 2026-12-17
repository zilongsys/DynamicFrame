package com.dynamicframe.domain.slideshow

import com.dynamicframe.domain.debug.DebugLevel
import com.dynamicframe.domain.debug.DebugLogEntry
import com.dynamicframe.domain.model.DayPeriod
import com.dynamicframe.domain.model.DayProfile
import com.dynamicframe.domain.model.DeleteMediaResult
import com.dynamicframe.domain.model.MediaAlbum
import com.dynamicframe.domain.model.MediaContentFilter
import com.dynamicframe.domain.model.MediaItem
import com.dynamicframe.domain.model.MediaSource
import com.dynamicframe.domain.model.MediaType
import com.dynamicframe.domain.model.SlideshowConfig
import com.dynamicframe.domain.model.TransitionType
import com.dynamicframe.domain.repository.AppDebugLogger
import com.dynamicframe.domain.repository.MediaDimensionsReader
import com.dynamicframe.domain.repository.MediaRepository
import com.dynamicframe.domain.repository.SettingsRepository
import com.dynamicframe.domain.usecase.GetSlideshowItemsUseCase
import com.dynamicframe.domain.usecase.ObserveSlideshowConfigUseCase
import java.util.concurrent.Executors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Motor del slideshow con dobles de prueba: navegación, parejas de verticales y
 * perfiles por hora. Corre en un hilo propio (sin temporizadores: sesión en pausa).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SlideshowEngineTest {

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "engine-test").apply { isDaemon = true } }
    private val dispatcher = executor.asCoroutineDispatcher()

    @After
    fun tearDown() {
        executor.shutdownNow()
    }

    // ── Dobles ───────────────────────────────────────────────────────────────

    private class FakeSettings(initial: SlideshowConfig) : SettingsRepository {
        val config = MutableStateFlow(initial)
        override fun observeConfig(): Flow<SlideshowConfig> = config
        override suspend fun getConfig(): SlideshowConfig = config.value
        override suspend fun saveConfig(config: SlideshowConfig) { this.config.value = config }
        override suspend fun updateInterval(seconds: Int) = Unit
        override suspend fun updateTransition(type: TransitionType) = Unit
        override suspend fun updateMusicVolume(volume: Float) = Unit
        override suspend fun toggleShuffle(enabled: Boolean) = Unit
        override suspend fun toggleClock(enabled: Boolean) = Unit
        override suspend fun updateSelectedAlbums(albumIds: List<String>) = Unit
    }

    private class FakeMedia(private val items: List<MediaItem>) : MediaRepository {
        override suspend fun getAlbums(source: MediaSource): Result<List<MediaAlbum>> = Result.success(emptyList())
        override suspend fun getMediaItems(albumId: String, source: MediaSource) = Result.success(items)
        override suspend fun getAllMediaItems(sources: List<MediaSource>) = Result.success(items)
        override suspend fun getMediaFromFolders(folderUris: List<String>, filter: MediaContentFilter) =
            Result.success(items)
        override fun observeLocalMedia(): Flow<List<MediaItem>> = emptyFlow()
        override suspend fun deleteMediaItem(item: MediaItem): DeleteMediaResult =
            throw UnsupportedOperationException()
    }

    private object NoLog : AppDebugLogger {
        override val enabled: StateFlow<Boolean> = MutableStateFlow(false)
        override val logs: StateFlow<List<DebugLogEntry>> = MutableStateFlow(emptyList())
        override suspend fun load() = Unit
        override suspend fun setEnabled(enabled: Boolean) = Unit
        override fun clear() = Unit
        override fun log(level: DebugLevel, tag: String, message: String, detail: String?) = Unit
        override fun exportText(): String = ""
    }

    private object NoFileSizes : MediaDimensionsReader {
        override suspend fun readDisplaySize(item: MediaItem): Pair<Int, Int>? = null
    }

    // ── Ayudas ───────────────────────────────────────────────────────────────

    private var order = 1_000L

    /** El orden de llegada se conserva: el caso de uso ordena por fecha de alta descendente. */
    private fun photo(id: String, w: Int, h: Int) = MediaItem(
        id = id, uri = "content://$id", type = MediaType.IMAGE, source = MediaSource.LOCAL,
        name = id, dateAdded = order--, width = w, height = h,
    )

    private fun vertical(id: String) = photo(id, 3000, 4000)
    private fun horizontal(id: String) = photo(id, 4000, 3000)
    private fun video(id: String) = MediaItem(
        id = id, uri = "content://$id", type = MediaType.VIDEO, source = MediaSource.LOCAL,
        name = id, dateAdded = order--,
    )

    private val baseConfig = SlideshowConfig(
        photoShuffle = false,
        videoShuffle = false,
        memoriesFirst = false,
        loop = true,
    )

    private fun engine(items: List<MediaItem>, config: SlideshowConfig = baseConfig): SlideshowEngine {
        val settings = FakeSettings(config)
        val engine = SlideshowEngine(
            getSlideshowItems = GetSlideshowItemsUseCase(FakeMedia(items), settings),
            observeConfig = ObserveSlideshowConfigUseCase(settings),
            dimensionsReader = NoFileSizes,
            debug = NoLog,
            mainDispatcher = dispatcher,
            ioDispatcher = dispatcher,
        )
        onEngine { engine.initialize() }
        settle()
        return engine
    }

    private fun <T> onEngine(block: suspend () -> T): T = runBlocking { withContext(dispatcher) { block() } }

    /** Deja que terminen los trabajos lanzados por el motor en su hilo. */
    private fun settle() = repeat(30) { onEngine { yield() } }

    private fun SlideshowEngine.ids() = state.value.playlistItems.map { it.id }

    // ── Tests ────────────────────────────────────────────────────────────────

    @Test
    fun `sin pareja avanza de uno en uno y da la vuelta`() {
        val e = engine(listOf(horizontal("a"), horizontal("b"), horizontal("c")))
        onEngine { e.beginSession(startPaused = true) }
        settle()
        assertEquals("a", e.state.value.currentItem?.id)
        onEngine { e.next() }; settle()
        assertEquals("b", e.state.value.currentItem?.id)
        onEngine { e.next() }; onEngine { e.next() }; settle()
        assertEquals("a", e.state.value.currentItem?.id)
    }

    @Test
    fun `sin bucle se queda en la ultima`() {
        val e = engine(listOf(horizontal("a"), horizontal("b")), baseConfig.copy(loop = false))
        onEngine { e.beginSession(startPaused = true) }
        onEngine { e.next() }; onEngine { e.next() }; settle()
        assertEquals("b", e.state.value.currentItem?.id)
    }

    @Test
    fun `en horizontal junta dos verticales y salta la pareja`() {
        val e = engine(listOf(vertical("v1"), horizontal("h1"), vertical("v2"), horizontal("h2")))
        onEngine { e.setLandscapeViewport(true) }
        onEngine { e.beginSession(startPaused = true) }
        settle()
        assertEquals(listOf("v1", "v2", "h1", "h2"), e.ids())
        assertEquals("v1", e.state.value.currentItem?.id)
        assertEquals("v2", e.state.value.pairedItem?.id)

        onEngine { e.next() }; settle()
        assertEquals("h1", e.state.value.currentItem?.id)
        assertNull(e.state.value.pairedItem)

        onEngine { e.previous() }; settle()
        assertEquals("v1", e.state.value.currentItem?.id)
        assertEquals("v2", e.state.value.pairedItem?.id)
    }

    @Test
    fun `en vertical o con la opcion apagada no hay parejas`() {
        val items = listOf(vertical("v1"), vertical("v2"), horizontal("h1"))
        val portraitScreen = engine(items)
        onEngine { portraitScreen.beginSession(startPaused = true) }
        settle()
        assertNull(portraitScreen.state.value.pairedItem)

        val disabled = engine(items, baseConfig.copy(pairPortraits = false))
        onEngine { disabled.setLandscapeViewport(true) }
        onEngine { disabled.beginSession(startPaused = true) }
        settle()
        assertNull(disabled.state.value.pairedItem)
        onEngine { disabled.next() }; settle()
        assertEquals("v2", disabled.state.value.currentItem?.id)
    }

    @Test
    fun `el perfil de la hora decide que se muestra`() {
        val onlyVideos = DayPeriod.entries.map { DayProfile(it, it.defaultStartHour, MediaContentFilter.VIDEOS_ONLY) }
        val e = engine(
            listOf(horizontal("a"), video("v"), horizontal("b")),
            baseConfig.copy(dayProfilesEnabled = true, dayProfiles = onlyVideos),
        )
        assertEquals(listOf("v"), e.ids())
        assertEquals(MediaContentFilter.VIDEOS_ONLY, e.config.value.mediaContentFilter)
    }

    @Test
    fun `borrar la actual muestra la siguiente`() {
        val e = engine(listOf(horizontal("a"), horizontal("b"), horizontal("c")))
        onEngine { e.beginSession(startPaused = true) }
        onEngine { e.removeItem("a") }; settle()
        assertEquals("b", e.state.value.currentItem?.id)
        assertEquals(listOf("b", "c"), e.ids())
    }
}
