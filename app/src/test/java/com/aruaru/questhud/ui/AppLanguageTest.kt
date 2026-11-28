package com.aruaru.questhud.ui

import com.aruaru.questhud.R
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {
    @Test
    fun emptyOrMissingTagsFollowTheSystem() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTags(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTags(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTags("  "))
    }

    @Test
    fun supportedLanguagesMatchByLanguageIgnoringRegionAndCase() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLanguageTags("en-US"))
        assertEquals(AppLanguage.KOREAN, AppLanguage.fromLanguageTags("ko-KR"))
        assertEquals(AppLanguage.JAPANESE, AppLanguage.fromLanguageTags("JA"))
        assertEquals(AppLanguage.KOREAN, AppLanguage.fromLanguageTags("ko_KR"))
    }

    @Test
    fun onlyTheFirstPreferredTagCounts() {
        assertEquals(AppLanguage.JAPANESE, AppLanguage.fromLanguageTags("ja-JP,en-US"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTags("fr-FR,ko-KR"))
    }

    @Test
    fun everyOptionRoundTripsThroughItsLanguageTag() {
        AppLanguage.entries.forEach { language ->
            assertEquals(language, AppLanguage.fromLanguageTags(language.languageTag))
        }
    }

    @Test
    fun settingsShowFourOptionsWithTheirLabels() {
        assertEquals(
            listOf(
                R.string.hud_language_system,
                R.string.hud_language_english,
                R.string.hud_language_korean,
                R.string.hud_language_japanese,
            ),
            AppLanguage.entries.map { it.labelRes },
        )
        assertEquals(listOf("", "en", "ko", "ja"), AppLanguage.entries.map { it.languageTag })
    }
}
