package dev.bill.openclone

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * Manages the in-app language preference across 14 global languages plus Follow system.
 *
 * Uses AndroidX [AppCompatDelegate.setApplicationLocales] together with a local
 * preference mirror and [Activity] base-context pinning (including RTL layout direction)
 * so Android 8–12 and OEM ROMs keep the selected language across frames and cold starts
 * while Android 13+ integrates with system per-app locales via `locales_config.xml`.
 */
object AppLanguage {

    private const val PREFS_NAME = "openclone_settings"
    private const val KEY_LANGUAGE = "app_language"

    enum class Option(val tag: String, val nativeLabel: String?) {
        SYSTEM("", null),
        ENGLISH("en", "English"),
        CHINESE_SIMPLIFIED("zh-CN", "简体中文"),
        CHINESE_TRADITIONAL("zh-TW", "繁體中文"),
        INDONESIAN("id", "Bahasa Indonesia"),
        SPANISH("es", "Español"),
        PORTUGUESE("pt-BR", "Português"),
        RUSSIAN("ru", "Русский"),
        JAPANESE("ja", "日本語"),
        KOREAN("ko", "한국어"),
        HINDI("hi", "हिन्दी"),
        GERMAN("de", "Deutsch"),
        FRENCH("fr", "Français"),
        VIETNAMESE("vi", "Tiếng Việt"),
        ARABIC("ar", "العربية");

        fun displayName(context: Context): String =
            nativeLabel ?: context.getString(R.string.language_system)

        companion object {
            fun fromTag(raw: String?): Option {
                val normalized = raw?.trim().orEmpty().lowercase(Locale.ROOT).replace('_', '-')
                return when {
                    normalized.isEmpty() -> SYSTEM
                    normalized == "zh-tw" || normalized == "zh-hk" || normalized == "zh-mo" ||
                        normalized.startsWith("zh-hant") -> CHINESE_TRADITIONAL
                    normalized.startsWith("zh") -> CHINESE_SIMPLIFIED
                    normalized == "en" || normalized.startsWith("en-") -> ENGLISH
                    normalized == "id" || normalized == "in" ||
                        normalized.startsWith("id-") || normalized.startsWith("in-") -> INDONESIAN
                    normalized == "es" || normalized.startsWith("es-") -> SPANISH
                    normalized == "pt" || normalized.startsWith("pt-") -> PORTUGUESE
                    normalized == "ru" || normalized.startsWith("ru-") -> RUSSIAN
                    normalized == "ja" || normalized.startsWith("ja-") -> JAPANESE
                    normalized == "ko" || normalized.startsWith("ko-") -> KOREAN
                    normalized == "hi" || normalized.startsWith("hi-") -> HINDI
                    normalized == "de" || normalized.startsWith("de-") -> GERMAN
                    normalized == "fr" || normalized.startsWith("fr-") -> FRENCH
                    normalized == "vi" || normalized.startsWith("vi-") -> VIETNAMESE
                    normalized == "ar" || normalized.startsWith("ar-") -> ARABIC
                    else -> SYSTEM
                }
            }
        }
    }

    fun current(context: Context): Option {
        val activeTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        if (activeTags.isNotBlank()) {
            return Option.fromTag(activeTags.substringBefore(','))
        }
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, null)
        return Option.fromTag(saved)
    }

    fun applySaved(context: Context) {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, null) ?: return
        val option = Option.fromTag(saved)
        val currentTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val currentOption = Option.fromTag(currentTags.substringBefore(','))
        if (option != currentOption) {
            applyOption(option)
        }
    }

    fun select(context: Context, option: Option) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, option.tag)
            .apply()
        applyOption(option)
    }

    fun activeLocale(context: Context): Locale {
        val locales = context.resources.configuration.locales
        return if (!locales.isEmpty) locales[0] else Locale.getDefault()
    }

    private fun applyOption(option: Option) {
        val locales = if (option.tag.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(option.tag)
        }
        @Suppress("AppBundleLocaleChanges")
        AppCompatDelegate.setApplicationLocales(locales)
    }

    /**
     * Base activity pinning the selected locale and layout direction onto the base context
     * so resource lookup, RTL mirroring, dialogs, and formatting stay consistent across OEMs.
     */
    abstract class Activity : AppCompatActivity() {
        override fun attachBaseContext(newBase: Context) {
            super.attachBaseContext(withLanguage(newBase))
        }

        private fun withLanguage(base: Context): Context {
            val activeTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            val option = if (activeTags.isNotBlank()) {
                Option.fromTag(activeTags.substringBefore(','))
            } else {
                val saved = base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_LANGUAGE, null)
                Option.fromTag(saved)
            }
            if (option == Option.SYSTEM) return base
            val locale = Locale.forLanguageTag(option.tag)
            val config = Configuration(base.resources.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            return base.createConfigurationContext(config)
        }
    }
}
