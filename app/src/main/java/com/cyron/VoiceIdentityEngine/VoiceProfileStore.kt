package com.cyron.VoiceIdentityEngine

import android.util.Base64
import com.cyron.SecurityEngine.KeystoreVault
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class VoiceProfile(
    val embeddings: List<FloatArray>,
    val dimension: Int,
    val threshold: Float,
    val createdAt: Long,
    val sampleCount: Int,
)

/**
 * Encrypted, on-device store for the owner's voice fingerprint.
 *
 * Embeddings are serialised to bytes, then AES-GCM encrypted with a key held in
 * the Android Keystore (see [KeystoreVault]). Pulling the file out of the app
 * sandbox yields nothing usable.
 */
class VoiceProfileStore(private val vault: KeystoreVault) {

    fun hasProfile(): Boolean = vault.contains(KEY)

    fun save(embeddings: List<FloatArray>, dimension: Int, threshold: Float): VoiceProfile? {
        if (embeddings.isEmpty()) return null
        val profile = VoiceProfile(
            embeddings = embeddings,
            dimension = dimension,
            threshold = threshold,
            createdAt = System.currentTimeMillis(),
            sampleCount = embeddings.size,
        )
        val payload = JSONObject().apply {
            put("version", 1)
            put("dimension", dimension)
            put("threshold", threshold)
            put("createdAt", profile.createdAt)
            put("sampleCount", profile.sampleCount)
            put("embeddings", JSONArray().apply {
                embeddings.forEach { embedding -> put(encode(embedding)) }
            })
        }
        vault.putString(KEY, payload.toString())
        return profile
    }

    fun load(): VoiceProfile? {
        val raw = vault.getString(KEY) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val array = json.getJSONArray("embeddings")
            val embeddings = buildList {
                for (index in 0 until array.length()) {
                    add(decode(array.getString(index)))
                }
            }.filter { it.isNotEmpty() }
            if (embeddings.isEmpty()) return@runCatching null
            VoiceProfile(
                embeddings = embeddings,
                dimension = json.optInt("dimension", embeddings.first().size),
                threshold = json.optDouble("threshold", 0.62).toFloat(),
                createdAt = json.optLong("createdAt", 0L),
                sampleCount = json.optInt("sampleCount", embeddings.size),
            )
        }.getOrNull()
    }

    fun clear() {
        vault.remove(KEY)
    }

    private fun encode(embedding: FloatArray): String {
        val buffer = ByteBuffer.allocate(embedding.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        embedding.forEach { value -> buffer.putFloat(value) }
        return Base64.encodeToString(buffer.array(), Base64.NO_WRAP)
    }

    private fun decode(encoded: String): FloatArray {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val values = FloatArray(bytes.size / 4)
        for (index in values.indices) values[index] = buffer.float
        return values
    }

    private companion object {
        const val KEY = "cyron_voice_profile_v1"
    }
}
