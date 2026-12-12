package com.arrullo.app.sync

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifrado de la sincronización por Wi-Fi e internet.
 *
 * Cada familia tiene un secreto aleatorio de 32 bytes que nunca sale de los teléfonos
 * (solo viaja, cifrado con el código de 6 letras, en el momento de unirse). De él salen
 * la llave AES-256-GCM, el canal de ntfy y la etiqueta con la que los teléfonos se
 * reconocen en el Wi-Fi. El servicio público solo ve texto cifrado.
 */
object SyncCrypto {
    private val random = SecureRandom()

    fun randomBytes(n: Int): ByteArray = ByteArray(n).also { random.nextBytes(it) }

    fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    fun unb64(text: String): ByteArray = Base64.decode(text, Base64.NO_WRAP)

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    fun hmac(key: ByteArray, message: String): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(message.toByteArray())
        }

    fun sha256(text: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())

    /** Llaves derivadas del secreto familiar. */
    class FamilyKeys(secret: ByteArray) {
        val enc = SecretKeySpec(hmac(secret, "arrullo-enc-v1"), "AES")
        /** Canal de ntfy: imposible de adivinar sin el secreto. */
        val topic = "arrullo_" + hex(hmac(secret, "arrullo-topic-v1")).take(40)
        /** Etiqueta con la que se anuncian en el Wi-Fi los teléfonos de la misma familia. */
        val lanTag = hex(hmac(secret, "arrullo-lan-v1")).take(8)
    }

    /** Canal donde quien se une pide el secreto. Se deriva del código de 6 letras. */
    fun inviteTopic(code: String) = "arrullo_inv_" + hex(sha256("arrullo-invite-v1:" + code.uppercase())).take(32)

    /** Llave a partir del código de 6 letras (lenta a propósito para frenar adivinanzas). */
    fun codeKey(code: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(code.uppercase().toCharArray(), salt, 60_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    /** AES-GCM: devuelve base64(iv ‖ texto cifrado). */
    fun seal(key: SecretKeySpec, plain: ByteArray): String {
        val iv = randomBytes(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        return b64(iv + cipher.doFinal(plain))
    }

    /** Lanza excepción si la llave no corresponde o el mensaje fue alterado. */
    fun open(key: SecretKeySpec, sealed: String): ByteArray {
        val all = unb64(sealed)
        require(all.size > 12 + 16) { "Mensaje demasiado corto" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, all, 0, 12))
        return cipher.doFinal(all, 12, all.size - 12)
    }

    fun gzip(text: String): ByteArray =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.toByteArray()) } }.toByteArray()

    fun gunzip(bytes: ByteArray): String =
        GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes().toString(Charsets.UTF_8) }

    /** JSON → gzip → AES-GCM → base64. */
    fun sealJson(key: SecretKeySpec, json: String): String = seal(key, gzip(json))
    fun openJson(key: SecretKeySpec, sealed: String): String = gunzip(open(key, sealed))
}
