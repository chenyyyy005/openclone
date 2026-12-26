package dev.bill.openclone

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * Manages the in-app language preference ("简体中文" / "Bahasa Indonesia" / "跟随系统").
 *
 * Uses AndroidX [AppCompatDelegate.setApplicationLocales] together with a local
 * preference mirror so Android 8–12 and OEM ROMs reliably keep the selected
 * language across cold starts while Android 13+ integrates with system per-app locales.
 */
object AppLanguage {

    private const val PREFS_NAME = "openclone_settings"
    private const val KEY_LANGUAGE = "app_language"

    enum class Option(val tag: String) {
        CHINESE("zh-CN"),
        INDONESIAN("id"),
        SYSTEM("");

        companion object {
            fun fromTag(raw: String?): Option {
                val normalized = raw?.trim().orEmpty().lowercase(Locale.ROOT)
                return when {
                    normalized.startsWith("zh") -> CHINESE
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
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
