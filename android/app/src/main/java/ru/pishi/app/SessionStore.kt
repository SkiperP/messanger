package ru.pishi.app

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SessionStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "pishi_secure",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    var token: String?
        get() = prefs.getString("token", null)
        set(value) { prefs.edit().putString("token", value).apply() }

    var phone: String?
        get() = prefs.getString("phone", null)
        set(value) { prefs.edit().putString("phone", value).apply() }

    var rememberedPassword: String?
        get() = prefs.getString("remembered_password", null)
        set(value) { prefs.edit().putString("remembered_password", value).apply() }

    var privateKey: String?
        get() = prefs.getString("private_key", null)
        set(value) { prefs.edit().putString("private_key", value).apply() }

    var publicKey: String?
        get() = prefs.getString("public_key", null)
        set(value) { prefs.edit().putString("public_key", value).apply() }

    fun chatKey(chatId: Int): String? = prefs.getString("chat_key_$chatId", null)
    fun saveChatKey(chatId: Int, key: String) {
        prefs.edit().putString("chat_key_$chatId", key).apply()
    }

    fun clearSession() {
        prefs.edit().remove("token").apply()
    }
}
