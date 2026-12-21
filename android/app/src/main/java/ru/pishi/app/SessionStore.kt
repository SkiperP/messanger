package ru.pishi.app

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SessionStore(context: Context) {
    private val prefs: SharedPreferences = openPrefs(context.applicationContext)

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

        /**
         * Identity and chat keys live in app-private EncryptedSharedPreferences.
         * An in-place update with the same package and signing certificate keeps
         * this file and the Android Keystore master key. Uninstall deletes both.
         *
         * A previous version silently opened an empty fallback file when the
         * encrypted store failed. The next launch could then see no private key
         * and mint a new identity. Keep using the encrypted store when it opens,
         * restore keys from the fallback if that is where they were written, and
         * never treat a failed encrypted open as a brand-new empty store while
         * the encrypted file is still on disk.
         */
        private fun openPrefs(context: Context): SharedPreferences {
            val fallback = context.getSharedPreferences("${PREFS}_fallback", Context.MODE_PRIVATE)
            val encrypted = openEncrypted(context)
            if (encrypted != null) {
                restoreFromFallback(encrypted, fallback)
                return encrypted
            }
            if (hasIdentity(fallback) || !encryptedStoreOnDisk(context)) {
                return fallback
            }
            // Encrypted data is still on disk. Opening an empty fallback here would
            // look like a missing identity and the next login would mint a new key.
            throw IllegalStateException("Не удалось открыть хранилище ключей устройства")
        }

        private fun openEncrypted(context: Context): SharedPreferences? {
            repeat(2) {
                try {
                    return EncryptedSharedPreferences.create(
                        context,
                        PREFS,
                        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                    )
                } catch (_: Exception) {
                }
            }
            return null
        }

        private fun encryptedStoreOnDisk(context: Context): Boolean {
            val prefsFile = java.io.File(context.applicationInfo.dataDir, "shared_prefs/$PREFS.xml")
            return prefsFile.exists() && prefsFile.length() > 0
        }

        private fun hasIdentity(prefs: SharedPreferences): Boolean {
            return !prefs.getString(KEY_PRIVATE, null).isNullOrBlank() &&
                !prefs.getString(KEY_PUBLIC, null).isNullOrBlank()
        }

        private fun restoreFromFallback(encrypted: SharedPreferences, fallback: SharedPreferences) {
            if (fallback.all.isEmpty()) return
            if (hasIdentity(encrypted)) {
                fallback.edit().clear().commit()
                return
            }
            if (!hasIdentity(fallback)) return
            val editor = encrypted.edit()
            for ((key, value) in fallback.all) {
                when (value) {
                    is String -> if (encrypted.getString(key, null) == null) editor.putString(key, value)
                    is Boolean -> if (!encrypted.contains(key)) editor.putBoolean(key, value)
                    is Int -> if (!encrypted.contains(key)) editor.putInt(key, value)
                    is Long -> if (!encrypted.contains(key)) editor.putLong(key, value)
                    is Float -> if (!encrypted.contains(key)) editor.putFloat(key, value)
                }
            }
            if (editor.commit() && hasIdentity(encrypted)) {
                fallback.edit().clear().commit()
            }
        }
    }
}
