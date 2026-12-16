package com.dynamicframe.domain.slideshow

import com.dynamicframe.domain.model.MediaItem
import com.dynamicframe.domain.model.MediaSource
import com.dynamicframe.domain.model.MediaType
import com.dynamicframe.domain.model.SlideshowConfig
import com.dynamicframe.domain.model.TransitionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlideshowPlaylistTest {

    private fun item(id: String, type: MediaType) =
        MediaItem(id = id, uri = "content://$id", type = type, source = MediaSource.LOCAL)

    private val mixed = listOf(
        item("p1", MediaType.IMAGE), item("v1", MediaType.VIDEO),
        item("p2", MediaType.IMAGE), item("p3", MediaType.IMAGE),
        item("v2", MediaType.VIDEO),
    )

    @Test
    fun `sin aleatorio conserva el orden`() {
        val config = SlideshowConfig(photoShuffle = false, videoShuffle = false)
        assertEquals(mixed, buildPlaylist(mixed, config))
    }

    @Test
    fun `con aleatorio conserva los huecos de foto y video`() {
        val config = SlideshowConfig(photoShuffle = true, videoShuffle = true)
        repeat(20) {
            val result = buildPlaylist(mixed, config)
            assertEquals(mixed.map { it.type }, result.map { it.type })
            assertEquals(mixed.map { it.id }.toSet(), result.map { it.id }.toSet())
        }
    }

    @Test
    fun `lista vacia`() {
        assertTrue(buildPlaylist(emptyList(), SlideshowConfig()).isEmpty())
    }

    @Test
    fun `duracion de transicion acotada`() {
        assertEquals(0, transitionMillis(TransitionType.NONE, 1400))
        assertEquals(900, transitionMillis(TransitionType.CROSSFADE, 100))
        assertEquals(3200, transitionMillis(TransitionType.SLIDE_LEFT, 99_000))
        assertEquals(1540, transitionMillis(TransitionType.BLUR_FADE, 1400))
    }
}
