package com.aruaru.questhud.ui

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import com.aruaru.questhud.R
import java.util.Locale

/** App languages offered in HUD settings. [SYSTEM] follows the device language. */
enum class AppLanguage(val languageTag: String, @StringRes val labelRes: Int) {
    SYSTEM("", R.string.hud_language_system),
    ENGLISH("en", R.string.hud_language_english),
    KOREAN("ko", R.string.hud_language_korean),
    JAPANESE("ja", R.string.hud_language_japanese),
    ;

    companion object {
        /**
         * Maps a BCP 47 language tag list (for example "ko-KR,en") to the offered language.
         * Only the first, preferred tag counts; unsupported or empty lists mean [SYSTEM].
         */
        fun fromLanguageTags(tags: String?): AppLanguage {
            val first = tags?.split(',')?.firstOrNull()?.trim().orEmpty()
            if (first.isEmpty()) return SYSTEM
            val language = first.substringBefore('-').substringBefore('_').lowercase(Locale.ROOT)
            return entries.firstOrNull { it != SYSTEM && it.languageTag == language } ?: SYSTEM
        }
    }
}

/**
 * Per-app language. Android 13+ uses the platform per-app locale ([LocaleManager]), which also
 * appears in system settings through `res/xml/locales_config.xml`. Older versions keep the choice
 * in app preferences and apply it to each activity's base context.
 */
object AppLocales {
    private const val PREFERENCES = "app_language"
    private const val KEY_LANGUAGE_TAG = "language_tag"

    fun current(context: Context): AppLanguage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AppLanguage.fromLanguageTags(
            context.getSystemService(LocaleManager::class.java)?.applicationLocales?.toLanguageTags(),
        )
    } else {
        AppLanguage.fromLanguageTags(storedTag(context))
    }

    /** Applies [language]; the hosting activity shows the new language right away. */
    fun apply(context: Context, language: AppLanguage) {
        if (current(context) == language) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The platform delivers a locale configuration change; Compose re-reads resources.
            context.getSystemService(LocaleManager::class.java)?.applicationLocales =
                LocaleList.forLanguageTags(language.languageTag)
        } else {
            context.applicationContext
                .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANGUAGE_TAG, language.languageTag)
                .apply()
            context.findActivity()?.recreate()
        }
    }

    /** Wraps an activity base context with the stored language on Android 12 and older. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = AppLanguage.fromLanguageTags(storedTag(base)).languageTag
        if (tag.isEmpty()) return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocales(LocaleList(locale))
        return base.createConfigurationContext(configuration)
    }

    private fun storedTag(context: Context): String? =
        context.applicationContext
            .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE_TAG, null)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
