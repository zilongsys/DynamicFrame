package com.dynamicframe.domain.slideshow

import com.dynamicframe.domain.model.MediaItem
import com.dynamicframe.domain.model.MediaSource
import com.dynamicframe.domain.model.MediaType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortraitPairingTest {

    private fun photo(id: String, w: Int, h: Int) =
        MediaItem(id = id, uri = "content://$id", type = MediaType.IMAGE, source = MediaSource.LOCAL, width = w, height = h)

    private fun vertical(id: String) = photo(id, 3000, 4000)
    private fun horizontal(id: String) = photo(id, 4000, 3000)
    private fun video(id: String) =
        MediaItem(id = id, uri = "content://$id", type = MediaType.VIDEO, source = MediaSource.LOCAL, width = 1080, height = 1920)

    private fun partner(list: List<MediaItem>, index: Int, lookahead: Int = PortraitPairing.LOOKAHEAD) = runBlocking {
        PortraitPairing.findPartner(list, index, lookahead) { PortraitPairing.knownPortrait(it) ?: false }
    }

    @Test
    fun `solo cuentan las claramente verticales`() {
        assertTrue(PortraitPairing.isPortrait(3000, 4000))
        assertFalse(PortraitPairing.isPortrait(4000, 3000))
        assertFalse(PortraitPairing.isPortrait(1000, 1050))
        assertFalse(PortraitPairing.isPortrait(0, 0))
        assertNull(PortraitPairing.knownPortrait(photo("sin-medidas", 0, 0)))
        assertEquals(false, PortraitPairing.knownPortrait(video("v")))
    }

    @Test
    fun `dos verticales seguidas forman pareja`() {
        val list = listOf(vertical("a"), vertical("b"), horizontal("c"))
        assertEquals(1, partner(list, 0))
    }

    @Test
    fun `horizontal o video no se emparejan`() {
        val list = listOf(horizontal("a"), vertical("b"), video("v"))
        assertNull(partner(list, 0))
        assertNull(partner(list, 2))
    }

    @Test
    fun `busca otra vertical mas adelante saltando videos y horizontales`() {
        val list = listOf(vertical("a"), horizontal("b"), video("v"), vertical("c"))
        assertEquals(3, partner(list, 0))
        assertNull(partner(list, 0, lookahead = 2))
    }

    @Test
    fun `no da la vuelta a la lista`() {
        val list = listOf(vertical("a"), horizontal("b"), vertical("c"))
        assertNull(partner(list, 2))
    }

    @Test
    fun `mover la pareja junto a la primera conserva el resto del orden`() {
        val list = listOf(vertical("a"), horizontal("b"), video("v"), vertical("c"), horizontal("d"))
        val moved = PortraitPairing.moveNextTo(list, anchor = 0, from = 3)
        assertEquals(listOf("a", "c", "b", "v", "d"), moved.map { it.id })
        assertEquals(list, PortraitPairing.moveNextTo(list, anchor = 0, from = 1))
    }

    @Test
    fun `una pareja avanza dos posiciones`() {
        assertEquals(2, PortraitPairing.nextIndex(size = 5, index = 0, paired = true, loop = true))
        assertEquals(1, PortraitPairing.nextIndex(size = 5, index = 0, paired = false, loop = true))
        assertEquals(0, PortraitPairing.nextIndex(size = 5, index = 3, paired = true, loop = true))
        assertNull(PortraitPairing.nextIndex(size = 5, index = 3, paired = true, loop = false))
        assertNull(PortraitPairing.nextIndex(size = 0, index = 0, paired = false, loop = true))
    }
}
