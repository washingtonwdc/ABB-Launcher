package com.abb.launcher.utils

import com.abb.launcher.model.GridItem
import com.abb.launcher.model.GridLayout
import com.abb.launcher.model.ItemType
import com.abb.launcher.model.LauncherConfig
import com.abb.launcher.model.Page
import com.abb.launcher.model.SosConfiguration
import com.abb.launcher.model.UserProfile
import com.abb.launcher.model.VisualSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ConfigLoaderTest {

    @Test
    fun `returns null on empty or corrupted config JSON`() {
        assertNull(ConfigLoader.parseConfigJson(""))
        assertNull(ConfigLoader.parseConfigJson("   "))
        assertNull(ConfigLoader.parseConfigJson("{invalid json"))
        assertNull(ConfigLoader.parseConfigJson("{}"))
    }

    @Test
    fun `saves and loads config atomically from file`() {
        val tempDir = java.nio.file.Files.createTempDirectory("abb_config_test").toFile()
        try {
            val file = File(tempDir, "user_config.json")
            val original = LauncherConfig(
                userProfile = UserProfile("low_vision", "tremors", "low"),
                visualSettings = VisualSettings("high_contrast", 1.5f, 1.0f, "normal", true),
                gridLayout = GridLayout(
                    rows = 4,
                    columns = 2,
                    pages = listOf(
                        Page(
                            listOf(
                                GridItem("sos", ItemType.SHORTCUT, "SOS", "ic_sos", null, "SOS", 1, 2, "#B91C1C")
                            )
                        )
                    )
                ),
                sosConfiguration = SosConfiguration(true, 5, listOf("+5511999998888"), "Ajuda!")
            )

            assertTrue(ConfigLoader.saveToFile(file, original))
            val loaded = ConfigLoader.loadFromFile(file)
            assertNotNull(loaded)
            assertEquals("low_vision", loaded!!.userProfile.visionLevel)
            assertEquals(listOf("+5511999998888"), loaded.sosConfiguration.contacts)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
