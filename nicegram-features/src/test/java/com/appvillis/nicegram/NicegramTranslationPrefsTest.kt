package com.appvillis.nicegram

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NicegramTranslationPrefsTest {

    private val prefs = InMemoryPreferences()

    @Test
    fun `migration switches quick translate on for a user who had it off`() {
        prefs.edit().putBoolean(NicegramPrefs.PREF_QUICK_TRANSLATE, false).apply()

        NicegramTranslationPrefs.migrateQuickTranslate(prefs)

        assertTrue(prefs.getBoolean(NicegramPrefs.PREF_QUICK_TRANSLATE, false))
        assertTrue(prefs.getBoolean(NicegramPrefs.PREF_QUICK_TRANSLATE_MIGRATED, false))
    }

    @Test
    fun `migration runs only once and keeps the user's later choice`() {
        NicegramTranslationPrefs.migrateQuickTranslate(prefs)
        prefs.edit().putBoolean(NicegramPrefs.PREF_QUICK_TRANSLATE, false).apply()

        NicegramTranslationPrefs.migrateQuickTranslate(prefs)

        assertFalse(prefs.getBoolean(NicegramPrefs.PREF_QUICK_TRANSLATE, true))
    }

    @Test
    fun `quick translate is on by default`() {
        assertTrue(NicegramPrefs.PREF_QUICK_TRANSLATE_DEFAULT)
    }

    @Test
    fun `target falls back to the app language without a choice`() {
        assertEquals("en", NicegramTranslationPrefs.messageTranslationTarget(prefs, "en"))
        assertEquals("en", NicegramTranslationPrefs.messageTranslationTargetLanguageCode(prefs, "en"))
    }

    @Test
    fun `target uses the chosen language`() {
        NicegramTranslationPrefs.setMessageTranslationTarget(prefs, "pt_br", "en")

        assertEquals("pt_br", NicegramTranslationPrefs.messageTranslationTarget(prefs, "en"))
        assertEquals("pt", NicegramTranslationPrefs.messageTranslationTargetLanguageCode(prefs, "en"))
    }

    @Test
    fun `choosing the app language clears the choice`() {
        NicegramTranslationPrefs.setMessageTranslationTarget(prefs, "de", "en")

        NicegramTranslationPrefs.setMessageTranslationTarget(prefs, "EN", "en")

        assertNull(prefs.getString(NicegramPrefs.PREF_MESSAGE_TRANSLATION_TARGET, null))
        assertEquals("ru", NicegramTranslationPrefs.messageTranslationTarget(prefs, "ru"))
    }

    private class InMemoryPreferences : SharedPreferences {
        private val values = mutableMapOf<String, Any?>()

        override fun getAll(): Map<String, *> = values.toMap()
        override fun getString(key: String, defValue: String?): String? = values[key] as? String ?: defValue
        override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
            @Suppress("UNCHECKED_CAST") (values[key] as? Set<String>) ?: defValues
        override fun getInt(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
        override fun contains(key: String): Boolean = values.containsKey(key)
        override fun edit(): SharedPreferences.Editor = Editor()
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) = Unit

        private inner class Editor : SharedPreferences.Editor {
            private val changes = mutableMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clear = false

            override fun putString(key: String, value: String?): SharedPreferences.Editor = also { changes[key] = value }
            override fun putStringSet(key: String, values: Set<String>?): SharedPreferences.Editor = also { changes[key] = values }
            override fun putInt(key: String, value: Int): SharedPreferences.Editor = also { changes[key] = value }
            override fun putLong(key: String, value: Long): SharedPreferences.Editor = also { changes[key] = value }
            override fun putFloat(key: String, value: Float): SharedPreferences.Editor = also { changes[key] = value }
            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = also { changes[key] = value }
            override fun remove(key: String): SharedPreferences.Editor = also { removals += key }
            override fun clear(): SharedPreferences.Editor = also { clear = true }
            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clear) values.clear()
                removals.forEach(values::remove)
                values.putAll(changes)
            }
        }
    }
}
