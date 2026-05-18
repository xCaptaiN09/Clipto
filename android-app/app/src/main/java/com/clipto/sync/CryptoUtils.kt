package com.clipto.sync

import android.util.Base64
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {
    private const val ALGORITHM = "AES"
    private const val TRANSFORMATION = "AES/CBC/PKCS5Padding"

    fun deriveKey(secret: String): SecretKeySpec {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(secret.toByteArray(Charsets.UTF_8))
        return SecretKeySpec(digest, ALGORITHM)
    }

    fun encrypt(message: String, secret: String): String {
        val key = deriveKey(secret)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(message.toByteArray(Charsets.UTF_8))
        val combined = iv + encrypted
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decrypt(encryptedMessage: String, secret: String): String {
        val key = deriveKey(secret)
        val combined = Base64.decode(encryptedMessage, Base64.NO_WRAP)
        val iv = combined.copyOfRange(0, 16)
        val encrypted = combined.copyOfRange(16, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(iv))
        val decrypted = cipher.doFinal(encrypted)
        return String(decrypted, Charsets.UTF_8)
    }
}
fun String.sha256(): String {
    val md = java.security.MessageDigest.getInstance("SHA-256")
    val digest = md.digest(this.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}