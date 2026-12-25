package com.fossnotes.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AppLocalizationTest {

    @Test
    fun `language resolution honors explicit en, bn, and system default`() {
        assertEquals(AppLanguage.BN, resolveAppLanguage("bn", Locale.US))
        assertEquals(AppLanguage.EN, resolveAppLanguage("en", Locale("bn", "BD")))
        assertEquals(AppLanguage.BN, resolveAppLanguage("system", Locale("bn", "BD")))
        assertEquals(AppLanguage.EN, resolveAppLanguage("system", Locale.US))
    }

    @Test
    fun `bangla translations cover key UI phrases and dynamic patterns`() {
        assertEquals("Settings", AppStrings.translate("Settings", AppLanguage.EN))
        assertEquals("সেটিংস", AppStrings.translate("Settings", AppLanguage.BN))
        assertEquals("ভার্টিক্যাল স্ক্রল", AppStrings.translate("Vertical Scroll", AppLanguage.BN))
        assertEquals("প্রেশার সেন্সিটিভিটি", AppStrings.translate("Pressure Sensitivity", AppLanguage.BN))
        assertEquals("প্রতি 3 দিন পরপর", AppStrings.translate("Every 3 days", AppLanguage.BN))
        assertEquals("5টি নির্বাচিত", AppStrings.translate("5 selected", AppLanguage.BN))
        assertEquals("পৃষ্ঠা 2 / 10", AppStrings.translate("Page 2 of 10", AppLanguage.BN))
        assertEquals("চাপ: 72%", AppStrings.translate("P: 72%", AppLanguage.BN))
    }

    @Test
    fun `all Bangla translation map entries are non-blank`() {
        assertTrue("Expected rich Bangla translation dictionary", AppStrings.bnMap.size >= 250)
        for ((k, v) in AppStrings.bnMap) {
            assertTrue("Empty Bangla value for key: $k", v.isNotBlank())
        }
    }
}
