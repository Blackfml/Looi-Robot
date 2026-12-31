package com.looi.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.looi.app.util.LooiLog

object SecurePrefs {
    private const val LEGACY_MARKER = "__legacy_prefs_migrated_v3"

    fun open(context: Context, name: String): SharedPreferences {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context.applicationContext,
            name,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun migrateLegacy(
        context: Context,
        legacyName: String,
        targetName: String,
        secure: SharedPreferences,
        decryptKeys: Set<String> = emptySet()
    ) {
        val legacy = context.applicationContext.getSharedPreferences(legacyName, Context.MODE_PRIVATE)
        if (secure.getBoolean(LEGACY_MARKER, false) || legacy.all.isEmpty()) {
            if (!legacy.all.isEmpty()) legacy.edit().clear().apply()
            secure.edit().putBoolean(LEGACY_MARKER, true).apply()
            return
        }
        try {
            val editor = secure.edit()
            legacy.all.forEach { (key, value) ->
                when (value) {
                    is String -> editor.putString(key, if (key in decryptKeys) SecretCipher.decrypt(value) else value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is Set<*> -> {
                        val strings = value.filterIsInstance<String>().toSet()
                        editor.putStringSet(key, strings)
                    }
                }
            }
            editor.putBoolean(LEGACY_MARKER, true).apply()
            legacy.edit().clear().apply()
        } catch (error: Exception) {
            LooiLog.e("SecurePrefs", "Falha ao migrar preferências legadas", error)
        }
    }
}
