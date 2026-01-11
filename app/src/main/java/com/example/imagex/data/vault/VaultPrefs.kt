package com.example.imagex.data.vault

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.vaultDataStore by preferencesDataStore(name = "vault_prefs")

object VaultPrefs {
    private val KEY_SALT = stringPreferencesKey("salt_b64")
    private val KEY_HASH = stringPreferencesKey("pass_hash_b64")

    suspend fun isSetup(context: Context): Boolean {
        val prefs = context.vaultDataStore.data.first()
        return prefs[KEY_HASH] != null && prefs[KEY_SALT] != null
    }

    suspend fun setupPassword(context: Context, password: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = sha256(salt + password.toByteArray())

        context.vaultDataStore.edit { p ->
            p[KEY_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
            p[KEY_HASH] = Base64.encodeToString(hash, Base64.NO_WRAP)
        }
    }

    suspend fun verify(context: Context, password: String): Boolean {
        val prefs = context.vaultDataStore.data.first()
        val saltB64 = prefs[KEY_SALT] ?: return false
        val hashB64 = prefs[KEY_HASH] ?: return false

        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val actual = sha256(salt + password.toByteArray())

        return expected.contentEquals(actual)
    }

    private fun sha256(bytes: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(bytes)
    }

    private operator fun ByteArray.plus(other: ByteArray): ByteArray {
        val out = ByteArray(this.size + other.size)
        System.arraycopy(this, 0, out, 0, this.size)
        System.arraycopy(other, 0, out, this.size, other.size)
        return out
    }
}
