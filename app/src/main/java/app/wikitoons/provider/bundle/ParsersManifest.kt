package app.wikitoons.provider.bundle

import okio.ByteString.Companion.decodeBase64
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

class ParsersManifest private constructor(
    val api: Int,
    val version: Long,
    val revision: String,
    val minSdk: Int,
    val file: String,
    val size: Long,
    val sha256: String,
    val dex: List<DexFile>,
) {
    class DexFile(val name: String, val size: Long, val sha256: String)

    companion object {
        const val MAX_ENVELOPE_SIZE = 64 * 1024
        private const val MAX_FILE_SIZE = 64L * 1024 * 1024
        private val FILE_NAME = Regex("[A-Za-z0-9._-]{1,120}\\.zip")
        private val DEX_NAME = Regex("classes[0-9]{0,2}\\.dex")
        private val SHA256 = Regex("[0-9a-f]{64}")
        private val REVISION = Regex("[A-Za-z0-9._-]{1,64}")

        fun read(envelope: ByteArray, trustedKeys: Collection<PublicKey>): ParsersManifest {
            if (envelope.size > MAX_ENVELOPE_SIZE) throw ParsersManifestException("Manifest is too large")
            val payload: ByteArray
            val signature: ByteArray
            try {
                val json = JSONObject(String(envelope, Charsets.UTF_8))
                payload = json.getString("payload").decodeBase64Strict()
                signature = json.getString("signature").decodeBase64Strict()
            } catch (error: JSONException) {
                throw ParsersManifestException("Invalid manifest", error)
            }
            if (trustedKeys.none { isSignedWith(it, payload, signature) }) {
                throw ParsersManifestException("Manifest signature is not trusted")
            }
            return try {
                parse(JSONObject(String(payload, Charsets.UTF_8)))
            } catch (error: JSONException) {
                throw ParsersManifestException("Invalid signed manifest", error)
            }
        }

        fun readKeys(keys: String): List<PublicKey> {
            val factory = KeyFactory.getInstance("EC")
            return keys.split(',', ' ', '\n').filter { it.isNotBlank() }.map {
                factory.generatePublic(X509EncodedKeySpec(it.trim().decodeBase64Strict()))
            }
        }

        private fun parse(json: JSONObject): ParsersManifest {
            if (json.getInt("format") != 1) throw ParsersManifestException("Unknown manifest format")
            val dexArray = json.getJSONArray("dex")
            if (dexArray.length() !in 1..16) throw ParsersManifestException("Unexpected dex count")
            val dex = List(dexArray.length()) { index ->
                val entry = dexArray.getJSONObject(index)
                DexFile(
                    entry.getString("name").expect(DEX_NAME),
                    entry.getLong("size").expectSize(),
                    entry.getString("sha256").expect(SHA256),
                )
            }
            if (dex.distinctBy { it.name }.size != dex.size) throw ParsersManifestException("Duplicate dex entry")
            return ParsersManifest(
                api = json.getInt("api"),
                version = json.getLong("version").also {
                    if (it <= 0) throw ParsersManifestException("Invalid version")
                },
                revision = json.getString("revision").expect(REVISION),
                minSdk = json.getInt("minSdk"),
                file = json.getString("file").expect(FILE_NAME),
                size = json.getLong("size").expectSize(),
                sha256 = json.getString("sha256").expect(SHA256),
                dex = dex,
            )
        }

        private fun String.decodeBase64Strict(): ByteArray = decodeBase64()?.toByteArray()
            ?: throw ParsersManifestException("Invalid Base64")

        private fun isSignedWith(key: PublicKey, payload: ByteArray, signature: ByteArray): Boolean = try {
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(key)
                update(payload)
                verify(signature)
            }
        } catch (_: GeneralSecurityException) {
            false
        }

        private fun String.expect(pattern: Regex): String {
            if (!pattern.matches(this)) throw ParsersManifestException("Unexpected manifest value")
            return this
        }

        private fun Long.expectSize(): Long {
            if (this !in 1..MAX_FILE_SIZE) throw ParsersManifestException("Unexpected file size")
            return this
        }
    }
}

class ParsersManifestException(message: String, cause: Throwable? = null) : IOException(message, cause)
