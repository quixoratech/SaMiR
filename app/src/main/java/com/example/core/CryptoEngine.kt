package com.example.core

import android.content.Context
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Provides real client-side End-to-End Encryption (ECDH P-256 + AES-256-GCM),
 * irreversible SHA-256 Gmail hashing for zero-PII discovery, and PIN hashing.
 */
object CryptoEngine {
    private const val PREFS_NAME = "samir_e2ee_keystore"
    private const val KEY_PRIV = "ecdh_private_key"
    private const val KEY_PUB = "ecdh_public_key"
    private const val AES_GCM_NO_PADDING = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.trim().lowercase().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun getOrCreateKeyPair(context: Context, uid: String): Pair<String, String> {
        val prefs = context.getSharedPreferences("${PREFS_NAME}_$uid", Context.MODE_PRIVATE)
        val existingPub = prefs.getString(KEY_PUB, null)
        val existingPriv = prefs.getString(KEY_PRIV, null)
        if (!existingPub.isNullOrBlank() && !existingPriv.isNullOrBlank()) {
            return existingPub to existingPriv
        }

        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair: KeyPair = generator.generateKeyPair()
        val pubB64 = Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP)
        val privB64 = Base64.encodeToString(pair.private.encoded, Base64.NO_WRAP)
        prefs.edit().putString(KEY_PUB, pubB64).putString(KEY_PRIV, privB64).commit()
        return pubB64 to privB64
    }

    private fun decodePublicKey(pubB64: String): PublicKey {
        val bytes = Base64.decode(pubB64, Base64.NO_WRAP)
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    }

    private fun decodePrivateKey(privB64: String): PrivateKey {
        val bytes = Base64.decode(privB64, Base64.NO_WRAP)
        return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes))
    }

    private fun deriveSharedAesKey(myPrivateB64: String, peerPublicB64: String): SecretKey {
        val keyAgreement = KeyAgreement.getInstance("ECDH")
        keyAgreement.init(decodePrivateKey(myPrivateB64))
        keyAgreement.doPhase(decodePublicKey(peerPublicB64), true)
        val sharedSecret = keyAgreement.generateSecret()
        val aesBytes = MessageDigest.getInstance("SHA-256").digest(sharedSecret)
        return SecretKeySpec(aesBytes, "AES")
    }

    /**
     * Encrypts plaintext using ECDH shared secret with peerPublicB64.
     * Returns Pair(ciphertextBase64, ivBase64) or null on failure.
     */
    fun encryptForPeer(
        context: Context,
        myUid: String,
        peerPublicB64: String,
        plaintext: String
    ): Pair<String, String>? {
        return try {
            val (_, privB64) = getOrCreateKeyPair(context, myUid)
            val key = deriveSharedAesKey(privB64, peerPublicB64)
            val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(encrypted, Base64.NO_WRAP) to
                Base64.encodeToString(iv, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    fun decryptFromPeer(
        context: Context,
        myUid: String,
        peerPublicB64: String,
        ciphertextB64: String,
        ivB64: String
    ): String? {
        return try {
            val (_, privB64) = getOrCreateKeyPair(context, myUid)
            val key = deriveSharedAesKey(privB64, peerPublicB64)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(ciphertextB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun encryptBackupWithPassphrase(passphrase: String, jsonPayload: String): String {
        val keyBytes = MessageDigest.getInstance("SHA-256")
            .digest(passphrase.toByteArray(Charsets.UTF_8))
        val key = SecretKeySpec(keyBytes, "AES")
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(jsonPayload.toByteArray(Charsets.UTF_8))
        val ivStr = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataStr = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$ivStr:$dataStr"
    }

    fun decryptBackupWithPassphrase(passphrase: String, encryptedBlob: String): String? {
        return try {
            val parts = encryptedBlob.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val keyBytes = MessageDigest.getInstance("SHA-256")
                .digest(passphrase.toByteArray(Charsets.UTF_8))
            val key = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun safetyFingerprint(keyA: String, keyB: String): String {
        val sorted = listOf(keyA, keyB).sorted().joinToString("|")
        return sha256Hex(sorted).take(24).chunked(4).joinToString(" ")
    }
}
