package dev.emassey0135.braillesense.braille

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsUriTest {
    @Test fun theSixesUseHanSettings() {
        for (model in listOf("H632B", "H620B")) {
            assertEquals("content://com.jawon.han.settings/han_settings", settingsUri(model))
        }
    }

    @Test fun miniUsesHanSettings() {
        assertEquals("content://com.jawon.han.settings/han_settings", settingsUri("H620B"))
    }

    @Test fun sevenAndUnknownModelsKeepTheExistingProvider() {
        for (model in listOf("H732B", "", null)) {
            assertEquals("content://com.selvashc.settingsprovider/braille_settings", settingsUri(model))
        }
    }
}
