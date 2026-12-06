package ru.blizhe.app

import android.content.Context

/** Токен входа хранится на телефоне и переживает закрытие приложения. */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("blizhe_session", Context.MODE_PRIVATE)

    var token: String?
        get() = prefs.getString(KEY, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().putString(KEY, value).apply()
        }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    private companion object {
        const val KEY = "token"
    }
}
