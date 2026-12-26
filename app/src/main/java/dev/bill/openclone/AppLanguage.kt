package dev.bill.openclone

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * Manages the in-app language preference
 * ("简体中文" / "English" / "Bahasa Indonesia" / "跟随系统").
 *
 * Uses AndroidX [AppCompatDelegate.setApplicationLocales] together with a local
 * preference mirror and [Activity] base-context pinning (adapted from upstream PR #4)
 * so Android 8–12 and OEM ROMs reliably keep the selected language across frames
 * and cold starts while Android 13+ integrates with system per-app locales.
 */
object AppLanguage {

    private const val PREFS_NAME = "openclone_settings"
    private const val KEY_LANGUAGE = "app_language"

    enum class Option(val tag: String) {
        CHINESE("zh-CN"),
        ENGLISH("en"),
        INDONESIAN("id"),
        SYSTEM("");

        companion object {
            fun fromTag(raw: String?): Option {
                val normalized = raw?.trim().orEmpty().lowercase(Locale.ROOT)
                return when {
                    normalized.startsWith("zh") -> CHINESE
                    normalized == "en" || normalized.startsWith("en-") -> ENGLISH
                    normalized == "id" || normalized == "in" ||
                        normalized.startsWith("id-") || normalized.startsWith("in-") -> INDONESIAN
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
     * Base activity pinning the selected locale onto the base context so
     * resource lookup, dialogs, and formatting agree even on OEM ROMs where
     * the platform and AppCompat delegate momentarily diverge.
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
            val config = Configuration(base.resources.configuration)
            config.setLocale(Locale.forLanguageTag(option.tag))
            return base.createConfigurationContext(config)
        }
    }
}
