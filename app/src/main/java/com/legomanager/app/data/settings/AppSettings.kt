package com.legomanager.app.data.settings

import android.content.Context
import java.util.Locale

class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getBrickOwlApiKey(): String = prefs.getString(KEY_BRICKOWL, "").orEmpty().trim()

    fun setBrickOwlApiKey(value: String) {
        prefs.edit().putString(KEY_BRICKOWL, value.trim()).apply()
    }

    fun getCountry(): String {
        val stored = prefs.getString(KEY_COUNTRY, "").orEmpty().trim().uppercase()
        return if (stored.length == 2) stored else defaultCountry()
    }

    fun setCountry(value: String) {
        val normalized = value.trim().uppercase().filter { it.isLetter() }.take(2)
        prefs.edit().putString(KEY_COUNTRY, normalized).apply()
    }

    private fun defaultCountry(): String {
        val country = Locale.getDefault().country.uppercase()
        return if (country.length == 2) country else "DE"
    }

    companion object {
        private const val PREFS_NAME = "settings"
        private const val KEY_BRICKOWL = "brickowl_api_key"
        private const val KEY_COUNTRY = "shipping_country"
    }
}
