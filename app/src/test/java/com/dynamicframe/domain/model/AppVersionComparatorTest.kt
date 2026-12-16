package com.dynamicframe.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionComparatorTest {

    @Test
    fun `parsea con y sin prefijo v`() {
        assertEquals(listOf(0, 1, 97), AppVersionComparator.parse("v0.1.97"))
        assertEquals(listOf(0, 1, 97), AppVersionComparator.parse("0.1.97"))
    }

    @Test
    fun `detecta version mayor`() {
        assertTrue(AppVersionComparator.isNewer("v0.1.98", "0.1.97"))
        assertTrue(AppVersionComparator.isNewer("0.2.0", "0.1.100"))
        assertTrue(AppVersionComparator.isNewer("1.0.0", "0.99.99"))
    }

    @Test
    fun `no ofrece la misma version ni una anterior`() {
        assertFalse(AppVersionComparator.isNewer("0.1.97", "0.1.97"))
        assertFalse(AppVersionComparator.isNewer("v0.1.96", "0.1.97"))
        assertFalse(AppVersionComparator.isNewer("0.1", "0.1.0"))
    }

    @Test
    fun `ignora etiquetas sin numero`() {
        assertFalse(AppVersionComparator.isNewer("latest", "0.1.97"))
    }
}
