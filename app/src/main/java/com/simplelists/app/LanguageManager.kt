package com.simplelists.app

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import java.util.Locale

object LanguageManager {
    const val ENGLISH = "en"
    const val SPANISH = "es"

    private const val PREFS_NAME = "simplelists_prefs"
    private const val KEY_LANGUAGE = "language"

    fun getLanguage(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, ENGLISH)
            ?: ENGLISH

    fun setLanguage(context: Context, language: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit { putString(KEY_LANGUAGE, language) }
    }

    fun wrapContext(context: Context): Context {
        val language = getLanguage(context)
        val locale = Locale.forLanguageTag(language)
        Locale.setDefault(locale)
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        return context.createConfigurationContext(configuration)
    }
}
