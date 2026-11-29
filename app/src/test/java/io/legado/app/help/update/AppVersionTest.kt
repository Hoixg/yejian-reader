package io.legado.app.help.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    @Test
    fun comparesVersionPartsNumerically() {
        assertTrue(isNewerVersion("1.10.0", "1.9.9"))
        assertTrue(isNewerVersion("2.0.0", "1.99.99"))
        assertFalse(isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(isNewerVersion("1.2.0", "1.10.0"))
    }

    @Test
    fun ignoresInvalidOrPreviewVersions() {
        assertFalse(isNewerVersion("2.0.0-beta", "1.0.0"))
        assertFalse(isNewerVersion("latest", "1.0.0"))
        assertFalse(isNewerVersion("2.0.0", "1.0"))
    }
}
