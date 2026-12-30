package io.github.kouseki224.petitdiary.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CatalogVersionTest {
    @Test
    fun legacyBundledVersionsNormalizeTo10() {
        assertEquals("1.0", CatalogRepository.normalizeCatalogVersion("内置图鉴 旧版"))
        assertEquals("1.0", CatalogRepository.normalizeCatalogVersion("内置图鉴 1.0"))
        assertEquals("1.0", CatalogRepository.normalizeCatalogVersion(""))
        assertEquals("1.0", CatalogRepository.normalizeCatalogVersion(null))
    }

    @Test
    fun importedCustomCatalogVersionIsPreserved() {
        assertEquals("custom-2.1", CatalogRepository.normalizeCatalogVersion("custom-2.1"))
    }
}
