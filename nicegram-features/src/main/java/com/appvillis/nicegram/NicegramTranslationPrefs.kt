package com.appvillis.nicegram

import android.content.SharedPreferences
import androidx.core.content.edit

object NicegramTranslationPrefs {

    fun migrateQuickTranslate(prefs: SharedPreferences) {
        if (prefs.getBoolean(NicegramPrefs.PREF_QUICK_TRANSLATE_MIGRATED, false)) return
        prefs.edit {
            putBoolean(NicegramPrefs.PREF_QUICK_TRANSLATE, true)
            putBoolean(NicegramPrefs.PREF_QUICK_TRANSLATE_MIGRATED, true)
        }
    }

    fun messageTranslationTarget(prefs: SharedPreferences, appLanguage: String): String =
        savedMessageTranslationTarget(prefs) ?: appLanguage

    fun messageTranslationTargetLanguageCode(prefs: SharedPreferences, appLanguageCode: String): String =
        savedMessageTranslationTarget(prefs)?.let(::languageCode) ?: appLanguageCode

    fun setMessageTranslationTarget(prefs: SharedPreferences, language: String, appLanguage: String) {
        prefs.edit {
            if (language.isBlank() || language.equals(appLanguage, ignoreCase = true)) {
                remove(NicegramPrefs.PREF_MESSAGE_TRANSLATION_TARGET)
            } else {
                putString(NicegramPrefs.PREF_MESSAGE_TRANSLATION_TARGET, language)
            }
        }
    }

    private fun savedMessageTranslationTarget(prefs: SharedPreferences): String? =
        prefs.getString(NicegramPrefs.PREF_MESSAGE_TRANSLATION_TARGET, null)?.takeIf { it.isNotBlank() }

    private fun languageCode(language: String): String =
        language.substringBefore('_').substringBefore('-').lowercase()
}
