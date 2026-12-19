package ru.pishi.app

import android.util.Base64
import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Device-side end-to-end helpers.
 * Private keys never leave the phone. The server stores only public keys and ciphertext.
 */
object CryptoBox {
    private val random = SecureRandom()

    data class Identity(val privateKey: ByteArray, val publicKey: ByteArray)

    fun generateIdentity(): Identity {
        val generator = X25519KeyPairGenerator()
        generator.init(X25519KeyGenerationParameters(random))
        val pair = generator.generateKeyPair()
        val priv = (pair.private as X25519PrivateKeyParameters).encoded
        val pub = (pair.public as X25519PublicKeyParameters).encoded
        return Identity(priv, pub)
    }

    fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    fun unb64(value: String): ByteArray = Base64.decode(value, Base64.NO_WRAP)

    fun sharedSecret(privateKey: ByteArray, publicKey: ByteArray): ByteArray {
        val agreement = X25519Agreement()
        agreement.init(X25519PrivateKeyParameters(privateKey, 0))
        val out = ByteArray(agreement.agreementSize)
        agreement.calculateAgreement(X25519PublicKeyParameters(publicKey, 0), out, 0)
        return out
    }

    fun hkdf(ikm: ByteArray, info: String, length: Int = 32): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(ByteArray(32), "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        mac.update(info.toByteArray(Charsets.UTF_8))
        mac.update(1)
        return mac.doFinal().copyOf(length)
    }

    fun randomKey(): ByteArray = ByteArray(32).also { random.nextBytes(it) }

    fun encrypt(key: ByteArray, plaintext: ByteArray): Pair<String, String> {
        val nonce = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        return b64(nonce) to b64(cipher.doFinal(plaintext))
    }

    fun decrypt(key: ByteArray, nonceB64: String, ciphertextB64: String): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, unb64(nonceB64)))
        return cipher.doFinal(unb64(ciphertextB64))
    }

    fun wrapKey(myPrivate: ByteArray, theirPublic: ByteArray, chatKey: ByteArray, chatId: Int): String {
        val shared = sharedSecret(myPrivate, theirPublic)
        val wrapKey = hkdf(shared, "pishi-wrap-$chatId")
        val (nonce, ciphertext) = encrypt(wrapKey, chatKey)
        return JSONObject().put("nonce", nonce).put("ciphertext", ciphertext).toString()
    }

    fun unwrapKey(myPrivate: ByteArray, theirPublic: ByteArray, wrapped: String, chatId: Int): ByteArray {
        val obj = JSONObject(wrapped)
        val shared = sharedSecret(myPrivate, theirPublic)
        val wrapKey = hkdf(shared, "pishi-wrap-$chatId")
        return decrypt(wrapKey, obj.getString("nonce"), obj.getString("ciphertext"))
    }

    fun sealEnvelope(chatKey: ByteArray, payload: JSONObject): JSONObject {
        val (nonce, ciphertext) = encrypt(chatKey, payload.toString().toByteArray(Charsets.UTF_8))
        return JSONObject()
            .put("v", 1)
            .put("alg", "AES-256-GCM")
            .put("nonce", nonce)
            .put("ciphertext", ciphertext)
    }

    fun openEnvelope(chatKey: ByteArray, envelope: JSONObject): JSONObject {
        val plain = decrypt(chatKey, envelope.getString("nonce"), envelope.getString("ciphertext"))
        return JSONObject(String(plain, Charsets.UTF_8))
    }
}
