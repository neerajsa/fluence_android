package com.fluence.android.data.session

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class AccessKeyStore(context: Context) {
    private val preferences = context.getSharedPreferences("access_keys", Context.MODE_PRIVATE)

    fun get(origin: String): String {
        val stored = preferences.getString(origin, null) ?: return ""
        val (iv, encrypted) = stored.split(':', limit = 2)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key(create = false), GCMParameterSpec(128, decode(iv)))
            updateAAD(origin.toByteArray())
        }
        return cipher.doFinal(decode(encrypted)).decodeToString()
    }

    fun set(origin: String, value: String) {
        if (value.isEmpty()) {
            preferences.edit().remove(origin).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, key(create = true))
            updateAAD(origin.toByteArray())
        }
        val encrypted = cipher.doFinal(value.encodeToByteArray())
        preferences.edit().putString(origin, "${encode(cipher.iv)}:${encode(encrypted)}").apply()
    }

    private fun key(create: Boolean): SecretKey {
        val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keystore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) throw GeneralSecurityException("Access key is no longer available.")
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
        }.generateKey()
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(value: String) = Base64.decode(value, Base64.NO_WRAP)

    private companion object {
        const val ALIAS = "fluence_server_access"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
