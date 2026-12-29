package eu.kanade.tachiyomi.util.system

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.core.os.LocaleListCompat
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.ui.browse.source.SourcesViewModel
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import java.util.Locale

/**
 * Utility class to change the application's language in runtime.
 */
object LocaleHelper {

    /**
     * Sorts by display name, except keeps the "all" (displayed as "Multi") locale at the top.
     */
    val comparator = { a: String, b: String ->
        if (a == "all") {
            -1
        } else if (b == "all") {
            1
        } else {
            getLocalizedDisplayName(a).compareTo(getLocalizedDisplayName(b))
        }
    }

    /**
     * Returns display name of a string language code.
     */
    fun getSourceDisplayName(lang: String?, context: Context): String {
        return when (lang) {
            SourcesViewModel.LAST_USED_KEY -> context.stringResource(MR.strings.last_used_source)
            SourcesViewModel.PINNED_KEY -> context.stringResource(MR.strings.pinned_sources)
            "other" -> context.stringResource(MR.strings.other_source)
            "all" -> context.stringResource(MR.strings.multi_lang)
            else -> getLocalizedDisplayName(lang)
        }
    }

    fun getDisplayName(lang: String): String {
        val normalizedLang = when (lang) {
            "zh-CN" -> "zh-Hans"
            "zh-TW" -> "zh-Hant"
            else -> lang
        }

        return Locale.forLanguageTag(normalizedLang).displayName
    }

    fun getShortDisplayName(lang: String?, uppercase: Boolean = false): String {
        return when (lang) {
            null -> ""
            "es-419" -> "es-la"
            "zh-CN" -> "zh-hans"
            "zh-TW" -> "zh-hant"
            else -> lang
        }
            .let { if (uppercase) it.uppercase(Locale.ENGLISH) else it }
    }

    /**
     * Returns display name of a string language code.
     *
     * @param lang empty for system language
     */
    fun getLocalizedDisplayName(lang: String?): String {
        if (lang == null) {
            return ""
        }

        val locale = when (lang) {
            "" -> LocaleListCompat.getAdjustedDefault()[0]
            "zh-CN" -> Locale.forLanguageTag("zh-Hans")
            "zh-TW" -> Locale.forLanguageTag("zh-Hant")
            else -> Locale.forLanguageTag(lang)
        }
        return locale!!.getDisplayName(locale).replaceFirstChar { it.uppercase(locale) }
    }

    /**
     * Return the default languages enabled for the sources.
     */
    fun getDefaultEnabledLanguages(): Set<String> {
        return setOf("all", "id", "en", Locale.getDefault().language)
    }

    /**
     * Normalizes Android's legacy Indonesian tag ("in") and ISO 639-1 ("id") so UI pickers match.
     */
    fun normalizeAppLocaleTag(tag: String?): String {
        return when (tag?.lowercase(Locale.ROOT)) {
            null, "" -> ""
            "id", "in" -> "in"
            else -> tag
        }
    }

    internal fun resolveTargetLocale(appLocalePref: String): Locale? {
        val normalized = normalizeAppLocaleTag(appLocalePref)
        if (normalized.isEmpty()) return null
        val bcp47 = if (normalized == "in") "id" else normalized
        return Locale.forLanguageTag(bcp47)
    }

    @Suppress("DEPRECATION")
    fun applyProcessLocale(context: Context, basePreferences: BasePreferences) {
        val target = resolveTargetLocale(basePreferences.appLocale.get())
            ?: Resources.getSystem().configuration.locales[0]
        Locale.setDefault(target)
        val res = context.resources
        val current = res.configuration.locales[0]
        if (normalizeAppLocaleTag(current.language) != normalizeAppLocaleTag(target.language)) {
            val conf = Configuration(res.configuration)
            conf.setLocale(target)
            res.updateConfiguration(conf, res.displayMetrics)
        }
    }

    fun prepareLocaleContext(context: Context, basePreferences: BasePreferences): Context {
        val target = resolveTargetLocale(basePreferences.appLocale.get()) ?: return context
        Locale.setDefault(target)
        val currentLocale = context.resources.configuration.locales[0]
        if (normalizeAppLocaleTag(currentLocale.language) == normalizeAppLocaleTag(target.language)) {
            return context
        }
        val overrideConf = Configuration(context.resources.configuration)
        overrideConf.setLocale(target)
        return context.createConfigurationContext(overrideConf)
    }
}
