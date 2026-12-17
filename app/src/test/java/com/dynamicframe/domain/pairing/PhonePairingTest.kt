package com.dynamicframe.domain.pairing

import com.dynamicframe.domain.model.MediaType
import com.dynamicframe.domain.model.SlideshowConfig
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhonePairingTest {

    @Test
    fun `el codigo tiene 6 cifras`() {
        repeat(50) {
            val code = PhonePairing.newCode(Random(it))
            assertEquals(6, code.length)
            assertTrue(code.all { c -> c.isDigit() })
        }
    }

    @Test
    fun `el codigo se compara ignorando espacios y rechaza el resto`() {
        assertTrue(PhonePairing.codeMatches("482913", "482913"))
        assertTrue(PhonePairing.codeMatches("482913", "482 913"))
        assertFalse(PhonePairing.codeMatches("482913", "482914"))
        assertFalse(PhonePairing.codeMatches("482913", "48291"))
        assertFalse(PhonePairing.codeMatches("482913", null))
        assertFalse(PhonePairing.codeMatches("482913", ""))
    }

    @Test
    fun `solo se aceptan fotos y videos`() {
        assertEquals(MediaType.IMAGE, PhonePairing.mediaTypeOf("IMG_0001.JPG"))
        assertEquals(MediaType.IMAGE, PhonePairing.mediaTypeOf("foto.heic"))
        assertEquals(MediaType.VIDEO, PhonePairing.mediaTypeOf("video.MOV"))
        assertNull(PhonePairing.mediaTypeOf("virus.apk"))
        assertNull(PhonePairing.mediaTypeOf("sin_extension"))
        assertNull(PhonePairing.mediaTypeOf("foto.jpg.exe"))
    }

    @Test
    fun `el nombre guardado no puede salir de la carpeta`() {
        val name = PhonePairing.safeFileName("../../etc/passwd.jpg", 1000L)
        assertEquals("1000_passwd.jpg", name)
        assertFalse(name.contains('/'))
        assertEquals("1000_mi_foto_de_verano.jpg", PhonePairing.safeFileName("mi foto de verano.JPG", 1000L))
        assertEquals("1000_foto.png", PhonePairing.safeFileName("....png", 1000L))
        assertEquals("1000_a.jpg", PhonePairing.safeFileName("C:\\fotos\\a.jpg", 1000L))
    }

    @Test
    fun `nombres muy largos se recortan`() {
        val name = PhonePairing.safeFileName("x".repeat(500) + ".jpg", 1L)
        assertTrue(name.length <= PhonePairing.MAX_NAME_LENGTH + 10)
        assertTrue(name.endsWith(".jpg"))
    }

    @Test
    fun `destino segun carpetas y version de Android`() {
        val gallery = SlideshowConfig()
        val folders = SlideshowConfig(photoFolderUris = listOf("content://tree/fotos"))
        assertEquals(ReceiveTarget.GALLERY, PhonePairing.targetFor(gallery, canWriteGallery = true))
        assertEquals(ReceiveTarget.APP_FOLDER, PhonePairing.targetFor(gallery, canWriteGallery = false))
        assertEquals(ReceiveTarget.APP_FOLDER, PhonePairing.targetFor(folders, canWriteGallery = true))

        assertTrue(PhonePairing.switchesFromGallery(gallery, ReceiveTarget.APP_FOLDER))
        assertFalse(PhonePairing.switchesFromGallery(folders, ReceiveTarget.APP_FOLDER))
        assertFalse(PhonePairing.switchesFromGallery(gallery, ReceiveTarget.GALLERY))
    }
}
