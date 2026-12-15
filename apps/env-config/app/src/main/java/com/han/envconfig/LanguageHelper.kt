package com.han.envconfig

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * 应用界面语言：简体中文（默认）/ English (US)。
 * 选择保存在 SharedPreferences；Android 13+ 用系统 LocaleManager 应用，
 * 旧版本通过 attachBaseContext 手动包装 Locale 后重建界面。
 */
object LanguageHelper {

    const val LANG_ZH = "zh"
    const val LANG_EN = "en"

    private const val PREFS = "envconfig"
    private const val KEY_LANGUAGE = "ui_language"

    fun currentLanguage(context: Context): String {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, null)
        return if (saved == LANG_EN) LANG_EN else LANG_ZH
    }

    fun isEnglish(context: Context): Boolean = currentLanguage(context) == LANG_EN

    private fun localeFor(lang: String): Locale {
        return if (lang == LANG_EN) Locale.forLanguageTag("en-US")
        else Locale.forLanguageTag("zh-CN")
    }

    private fun tagFor(lang: String): String {
        return if (lang == LANG_EN) "en-US" else "zh-CN"
    }

    /**
     * 在 Activity.attachBaseContext 中调用：旧版本手动应用所选语言；
     * Android 13+ 由系统 LocaleManager 管理，直接返回原 context。
     */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return base
        }
        val lang = currentLanguage(base)
        val locale = localeFor(lang)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    /** 保存并应用新语言；系统会自动重建界面（旧版本手动 recreate） */
    fun setLanguage(activity: Activity, lang: String) {
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, lang)
            .apply()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager =
                activity.getSystemService(LocaleManager::class.java)
            localeManager?.applicationLocales =
                LocaleList.forLanguageTags(tagFor(lang))
            // LocaleManager 变更后系统会自动重建 Activity
        } else {
            activity.recreate()
        }
    }
}
