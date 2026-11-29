package io.legado.app

import io.legado.app.help.config.ReadBookConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadLineSpacingTest {

    @Test
    fun legacySpacingCannotMakeLinesOverlap() {
        for (savedSpacing in listOf(-10, 0, 5, 9)) {
            val config = ReadBookConfig.Config(lineSpacingExtra = savedSpacing)
            assertEquals(10, config.effectiveLineSpacing)
        }
    }

    @Test
    fun regularSpacingRetainsItsStoredValue() {
        for (savedSpacing in listOf(10, 12, 20, 25)) {
            val config = ReadBookConfig.Config(lineSpacingExtra = savedSpacing)
            assertEquals(savedSpacing, config.effectiveLineSpacing)
        }
    }
}
