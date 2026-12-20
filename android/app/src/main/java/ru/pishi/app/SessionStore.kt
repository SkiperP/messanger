package ru.pishi.app

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SessionStore(context: Context) {
    private val prefs: SharedPreferences = openPrefs(context)

    var token: String?
        get() = prefs.getString(KEY_TOKEN, null)
        set(value) { put(KEY_TOKEN, value) }

    var phone: String?
        get() = prefs.getString(KEY_PHONE, null)
        set(value) { put(KEY_PHONE, value) }

    var rememberedPassword: String?
        get() = prefs.getString(KEY_PASSWORD, null)
        set(value) { put(KEY_PASSWORD, value) }

    var rememberPassword: Boolean
        get() = prefs.getBoolean(KEY_REMEMBER, true)
        set(value) { prefs.edit().putBoolean(KEY_REMEMBER, value).commit() }

    var privateKey: String?
        get() = prefs.getString(KEY_PRIVATE, null)
        set(value) { put(KEY_PRIVATE, value) }

    var publicKey: String?
        get() = prefs.getString(KEY_PUBLIC, null)
        set(value) { put(KEY_PUBLIC, value) }

    fun chatKey(chatId: Int): String? = prefs.getString("chat_key_$chatId", null)

    fun saveChatKey(chatId: Int, key: String) {
        prefs.edit().putString("chat_key_$chatId", key).commit()
    }

    fun lastSeen(chatId: Int): Int = prefs.getInt("seen_$chatId", 0)

    fun markSeen(chatId: Int, messageId: Int) {
        if (messageId > lastSeen(chatId)) {
            prefs.edit().putInt("seen_$chatId", messageId).commit()
        }
    }

    fun saveLogin(token: String, phone: String, password: String, remember: Boolean) {
        val editor = prefs.edit()
            .putString(KEY_TOKEN, token)
            .putString(KEY_PHONE, phone)
            .putBoolean(KEY_REMEMBER, remember)
        if (remember) editor.putString(KEY_PASSWORD, password) else editor.remove(KEY_PASSWORD)
        editor.commit()
    }

    fun clearSession() {
        prefs.edit().remove(KEY_TOKEN).commit()
    }

    private fun put(key: String, value: String?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(key) else editor.putString(key, value)
        editor.commit()
    }

    companion object {
        private const val PREFS = "pishi_secure"
        private const val KEY_TOKEN = "token"
        private const val KEY_PHONE = "phone"
        private const val KEY_PASSWORD = "remembered_password"
        private const val KEY_REMEMBER = "remember_password"
        private const val KEY_PRIVATE = "private_key"
        private const val KEY_PUBLIC = "public_key"

        private fun openPrefs(context: Context): SharedPreferences {
            return try {
                EncryptedSharedPreferences.create(
                    context,
                    PREFS,
                    MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (_: Exception) {
                context.getSharedPreferences("${PREFS}_fallback", Context.MODE_PRIVATE)
            }
        }
    }
}
