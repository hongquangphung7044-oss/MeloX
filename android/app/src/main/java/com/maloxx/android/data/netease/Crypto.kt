package com.maloxx.android.data.netease

import java.security.KeyFactory
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * NetEase Cloud Music request crypto primitives.
 * Ported from MeloX/Core/Networking/NeteaseDirectClient.swift.
 *
 * - EAPI uses AES-128-ECB with the static key "e82ckenh8dichen8".
 * - WEAPI uses two-pass AES-128-CBC ("0CoJUm6Qyw8W8jud" then a random secret),
 *   with the random secret RSA-encrypted under NetEase's 1024-bit public key.
 */
internal object Crypto {

    private val secureRandom = SecureRandom()
    private const val ALPHANUMERIC = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private const val HEX_LOWER = "0123456789abcdef"
    private const val HEX_UPPER = "0123456789ABCDEF"

    private val weapiPublicKey: ByteArray by lazy {
        // SubjectPublicKeyInfo (X.509) DER, base64-decoded.
        java.util.Base64.getDecoder().decode(
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDgtQn2JZ34ZC28NWYpAUd98iZ37BUrX/aKzmFbt7clFSs6sXqHauqKWqdtLkF2KexO40H1YTX8z2lSgBBOAxLsvaklV8k4cBFK9snQXE9/DDaFt6Rr7iVZMldczhC0JNgTz+SHXT6CBHuX3e9SdB1Ua44oncaTWz7OBGLbCiK45wIDAQAB"
        )
    }

    fun randomString(length: Int, characters: String = ALPHANUMERIC): String {
        val chars = characters.toCharArray()
        val sb = StringBuilder(length)
        for (i in 0 until length) {
            sb.append(chars[secureRandom.nextInt(chars.size)])
        }
        return sb.toString()
    }

    fun randomHex(byteCount: Int): String =
        randomString(byteCount * 2, HEX_LOWER)

    fun randomDigits(length: Int): String =
        randomString(length, "0123456789")

    fun timestampMilliseconds(): Long = System.currentTimeMillis()

    /** AES-128-ECB with PKCS#7 padding. Returns uppercase hex. */
    fun aesEcbHex(data: String, key: String): String {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"))
        val encrypted = cipher.doFinal(data.toByteArray(Charsets.UTF_8))
        return encrypted.joinToString("") { "%02X".format(it) }
    }

    /** AES-128-CBC with PKCS#7 padding and the fixed NetEase IV. Returns Base64. */
    fun aesCbcBase64(data: String, key: String): String {
        val iv = "0102030405060708".toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(iv)
        )
        val encrypted = cipher.doFinal(data.toByteArray(Charsets.UTF_8))
        return java.util.Base64.getEncoder().encodeToString(encrypted)
    }

    fun makeWeapiSecretKey(): String = randomString(16, ALPHANUMERIC)

    /**
     * RSA-encrypts the (reversed) WEAPI secret key under NetEase's public key.
     * Returns lowercase hex. Mirrors the raw RSA encryption used by the
     * reference client (no padding scheme), with the secret left-padded to
     * the modulus block size.
     */
    fun rsaEncryptWeapiSecret(secret: String): String {
        val keySpec = X509EncodedKeySpec(weapiPublicKey)
        val publicKey = KeyFactory.getInstance("RSA").generatePublic(keySpec)

        val cipher = Cipher.getInstance("RSA/ECB/NoPadding")
        val blockSize = cipher.getOutputSize(0) // modulus byte length
        val reversed = secret.reversed().toByteArray(Charsets.UTF_8)
        require(reversed.size <= blockSize) { "secret too long for RSA block" }
        val padded = ByteArray(blockSize)
        System.arraycopy(reversed, 0, padded, blockSize - reversed.size, reversed.size)

        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        val encrypted = cipher.doFinal(padded)
        return encrypted.joinToString("") { "%02x".format(it) }
    }
}
