package eu.gaelicgames.referee.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class TestWebAuthnAuthenticator(
    val credentialId: ByteArray = randomBytes(32),
    private val keyPair: KeyPair = generateEcKeyPair()
) {
    var signCount: Int = 0

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val b64 = Base64.getUrlEncoder().withoutPadding()
        private val random = SecureRandom()

        fun randomBytes(length: Int): ByteArray {
            val bytes = ByteArray(length)
            random.nextBytes(bytes)
            return bytes
        }

        fun generateEcKeyPair(): KeyPair {
            val kpg = KeyPairGenerator.getInstance("EC")
            kpg.initialize(ECGenParameterSpec("secp256r1"))
            return kpg.generateKeyPair()
        }

        private fun toUnsigned32Bytes(value: BigInteger): ByteArray {
            val raw = value.toByteArray()
            return when {
                raw.size == 32 -> raw
                raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
                else -> ByteArray(32 - raw.size) + raw
            }
        }

        private fun sha256(bytes: ByteArray): ByteArray {
            return MessageDigest.getInstance("SHA-256").digest(bytes)
        }

        fun extractChallengeFromOptionsJson(optionsJson: String): String {
            val tree = json.parseToJsonElement(optionsJson).jsonObject
            val pk = tree["publicKey"]?.jsonObject ?: tree
            return pk["challenge"]!!.jsonPrimitive.content
        }

        private fun writeCborHeader(out: ByteArrayOutputStream, majorType: Int, length: Int) {
            val prefix = majorType shl 5
            when {
                length < 24 -> out.write(prefix or length)
                length < 256 -> {
                    out.write(prefix or 24)
                    out.write(length)
                }
                length < 65536 -> {
                    out.write(prefix or 25)
                    out.write((length ushr 8) and 0xFF)
                    out.write(length and 0xFF)
                }
                else -> error("CBOR length too large: $length")
            }
        }

        private fun writeCborInt(out: ByteArrayOutputStream, value: Int) {
            if (value >= 0) {
                writeCborHeader(out, 0, value)
            } else {
                writeCborHeader(out, 1, -1 - value)
            }
        }

        private fun writeCborBytes(out: ByteArrayOutputStream, bytes: ByteArray) {
            writeCborHeader(out, 2, bytes.size)
            out.write(bytes)
        }

        private fun writeCborText(out: ByteArrayOutputStream, text: String) {
            val utf8 = text.toByteArray(Charsets.UTF_8)
            writeCborHeader(out, 3, utf8.size)
            out.write(utf8)
        }
    }

    private fun cosePublicKeyBytes(): ByteArray {
        val pub = keyPair.public as ECPublicKey
        val x = toUnsigned32Bytes(pub.w.affineX)
        val y = toUnsigned32Bytes(pub.w.affineY)
        return ByteArrayOutputStream().apply {
            writeCborHeader(this, 5, 5) // map of 5 entries
            writeCborInt(this, 1); writeCborInt(this, 2)   // kty: EC2
            writeCborInt(this, 3); writeCborInt(this, -7)  // alg: ES256
            writeCborInt(this, -1); writeCborInt(this, 1)  // crv: P-256
            writeCborInt(this, -2); writeCborBytes(this, x)
            writeCborInt(this, -3); writeCborBytes(this, y)
        }.toByteArray()
    }

    private fun buildFlags(
        userPresent: Boolean,
        userVerified: Boolean,
        backupEligible: Boolean,
        backupState: Boolean,
        attestedCredentialData: Boolean
    ): Byte {
        var flags = 0
        if (userPresent) flags = flags or 0x01
        if (userVerified) flags = flags or 0x04
        if (backupEligible) flags = flags or 0x08
        if (backupState) flags = flags or 0x10
        if (attestedCredentialData) flags = flags or 0x40
        return flags.toByte()
    }

    fun createRegistrationJson(
        challenge: String,
        origin: String,
        rpId: String = "localhost",
        backupEligible: Boolean = false,
        backupState: Boolean = false,
        initialSignCount: Int = 0,
        transports: List<String> = listOf("internal")
    ): String {
        signCount = initialSignCount
        val clientDataObj = buildJsonObject {
            put("type", "webauthn.create")
            put("challenge", challenge)
            put("origin", origin)
            put("crossOrigin", false)
        }
        val clientDataBytes = clientDataObj.toString().toByteArray(Charsets.UTF_8)

        val rpIdHash = sha256(rpId.toByteArray(Charsets.UTF_8))
        val flags = buildFlags(
            userPresent = true,
            userVerified = true,
            backupEligible = backupEligible,
            backupState = backupState,
            attestedCredentialData = true
        )
        val coseKey = cosePublicKeyBytes()
        val authDataSize = 32 + 1 + 4 + 16 + 2 + credentialId.size + coseKey.size
        val authData = ByteBuffer.allocate(authDataSize).order(ByteOrder.BIG_ENDIAN).apply {
            put(rpIdHash)
            put(flags)
            putInt(initialSignCount)
            put(ByteArray(16)) // zero AAGUID
            putShort(credentialId.size.toShort())
            put(credentialId)
            put(coseKey)
        }.array()

        val attestationBytes = ByteArrayOutputStream().apply {
            writeCborHeader(this, 5, 3) // map of 3 entries
            writeCborText(this, "fmt"); writeCborText(this, "none")
            writeCborText(this, "attStmt"); writeCborHeader(this, 5, 0)
            writeCborText(this, "authData"); writeCborBytes(this, authData)
        }.toByteArray()

        val credIdB64 = b64.encodeToString(credentialId)
        val payload = buildJsonObject {
            put("id", credIdB64)
            put("rawId", credIdB64)
            put("type", "public-key")
            put(
                "response",
                buildJsonObject {
                    put("clientDataJSON", b64.encodeToString(clientDataBytes))
                    put("attestationObject", b64.encodeToString(attestationBytes))
                    put("transports", JsonArray(transports.map { JsonPrimitive(it) }))
                }
            )
            put("clientExtensionResults", JsonObject(emptyMap()))
        }
        return payload.toString()
    }

    fun createAssertionJson(
        challenge: String,
        origin: String,
        userHandleBase64Url: String,
        rpId: String = "localhost",
        nextSignCount: Int = signCount,
        backupEligible: Boolean = false,
        backupState: Boolean = false,
        tamperSignature: Boolean = false
    ): String {
        signCount = nextSignCount
        val clientDataObj = buildJsonObject {
            put("type", "webauthn.get")
            put("challenge", challenge)
            put("origin", origin)
            put("crossOrigin", false)
        }
        val clientDataBytes = clientDataObj.toString().toByteArray(Charsets.UTF_8)
        val clientDataHash = sha256(clientDataBytes)

        val rpIdHash = sha256(rpId.toByteArray(Charsets.UTF_8))
        val flags = buildFlags(
            userPresent = true,
            userVerified = true,
            backupEligible = backupEligible,
            backupState = backupState,
            attestedCredentialData = false
        )
        val authData = ByteBuffer.allocate(32 + 1 + 4).order(ByteOrder.BIG_ENDIAN).apply {
            put(rpIdHash)
            put(flags)
            putInt(nextSignCount)
        }.array()

        val signedBytes = authData + clientDataHash
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(keyPair.private)
        signer.update(signedBytes)
        val signature = signer.sign()
        if (tamperSignature) {
            signature[signature.size - 1] = (signature[signature.size - 1].toInt() xor 0xFF).toByte()
        }

        val credIdB64 = b64.encodeToString(credentialId)
        val payload = buildJsonObject {
            put("id", credIdB64)
            put("rawId", credIdB64)
            put("type", "public-key")
            put(
                "response",
                buildJsonObject {
                    put("clientDataJSON", b64.encodeToString(clientDataBytes))
                    put("authenticatorData", b64.encodeToString(authData))
                    put("signature", b64.encodeToString(signature))
                    put("userHandle", userHandleBase64Url)
                }
            )
            put("clientExtensionResults", JsonObject(emptyMap()))
        }
        return payload.toString()
    }
}
