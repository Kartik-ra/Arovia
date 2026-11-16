package com.arovia.app.ai

import android.util.Base64
import com.arovia.app.data.UserPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** AI back-ends the user can plug their own key into. All except Gemini speak the OpenAI "chat/completions" dialect. */
enum class Provider(
    val id: String, val label: String, val baseUrl: String, val keyUrl: String, val note: String,
    val fallbackModels: List<String>, val visionHints: List<String>,
) {
    GEMINI("gemini", "Google Gemini", "", "aistudio.google.com/apikey", "Free tier has limits and may be unavailable in some regions/accounts.", emptyList(), emptyList()),
    GROQ(
        "groq", "Groq", "https://api.groq.com/openai/v1", "console.groq.com/keys", "Free tier, no card. Very fast. Can read photos with its vision models.",
        listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "openai/gpt-oss-20b"), listOf("scout", "maverick", "vision"),
    ),
    OPENROUTER(
        "openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openrouter.ai/keys", "Many models ending in \":free\". Arovia picks a free one automatically.",
        listOf("meta-llama/llama-3.3-70b-instruct:free", "google/gemma-3-27b-it:free", "mistralai/mistral-small-3.2-24b-instruct:free"), listOf("gemma-4", "gemma-3", "vl", "pixtral", "mistral-small-3", "vision", "gemini"),
    ),
    MISTRAL(
        "mistral", "Mistral", "https://api.mistral.ai/v1", "console.mistral.ai/api-keys", "Free \"Experiment\" plan. Pixtral/Mistral Small can read photos.",
        listOf("mistral-small-latest", "open-mistral-nemo"), listOf("pixtral", "mistral-small", "mistral-medium", "mistral-large"),
    ),
    CEREBRAS(
        "cerebras", "Cerebras", "https://api.cerebras.ai/v1", "cloud.cerebras.ai", "Free tier, text only (no photo reading).",
        listOf("llama-3.3-70b", "llama3.1-8b", "gpt-oss-120b"), emptyList(),
    ),
    CUSTOM("custom", "Other (OpenAI-compatible)", "", "your provider's dashboard", "Any service with an OpenAI-style endpoint: enter its base URL and model.", emptyList(), listOf("vision", "vl", "4o", "gemini", "gemma-3")),
    ;

    companion object {
        fun byId(id: String): Provider = values().firstOrNull { it.id == id } ?: GEMINI
    }
}

/** Single entry point the app uses; picks the provider chosen in Settings. */
object Llm {
    suspend fun generate(
        p: UserPrefs, system: String?, turns: List<Gemini.Turn>, json: Boolean = false, temperature: Double = 0.3,
    ): Gemini.Result {
        val provider = Provider.byId(p.aiProvider)
        val key = p.keyFor(provider.id)
        if (key.isBlank()) return Gemini.Result.Err(Gemini.ErrKind.NO_KEY, "No API key has been added yet.")
        return when (provider) {
            Provider.GEMINI -> Gemini.generate(key, p.geminiModel, system, turns, json, temperature)
            Provider.CUSTOM -> {
                val url = p.customBaseUrl.trim().trimEnd('/')
                if (!url.startsWith("http")) Gemini.Result.Err(Gemini.ErrKind.OTHER, "Enter the provider's base URL (for example https://api.example.com/v1) in Settings.")
                else OpenAiCompat.generate(provider, url, key, p.customModel.ifBlank { p.geminiModel }, system, turns, json, temperature)
            }
            else -> OpenAiCompat.generate(provider, provider.baseUrl, key, p.geminiModel, system, turns, json, temperature)
        }
    }
}

object OpenAiCompat {
    private val cache = HashMap<String, Pair<Long, List<String>>>()

    private suspend fun discover(base: String, key: String): List<String> = withContext(Dispatchers.IO) {
        val ck = base + key.takeLast(6)
        cache[ck]?.let { if (System.currentTimeMillis() - it.first < 30 * 60_000L) return@withContext it.second }
        try {
            val req = Request.Builder().url("$base/models").header("Authorization", "Bearer $key").build()
            Gemini.http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext emptyList<String>()
                val arr = JSONObject(r.body?.string().orEmpty()).optJSONArray("data") ?: return@withContext emptyList<String>()
                val ids = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("id")?.takeIf { s -> s.isNotBlank() } }
                cache[ck] = System.currentTimeMillis() to ids
                ids
            }
        } catch (_: Exception) { emptyList() }
    }

    private fun isChatModel(id: String): Boolean {
        val l = id.lowercase()
        return listOf("embed", "whisper", "tts", "guard", "moderation", "image", "rerank", "ocr", "transcribe", "orpheus", "playai").none { l.contains(it) }
    }

    private fun textRank(id: String): Int {
        val l = id.lowercase()
        return when {
            l.contains("llama-3.3-70b") -> 0
            l.contains("gpt-oss-120b") -> 1
            l.contains("gpt-oss-20b") -> 2
            l.contains("mistral-small") -> 3
            l.contains("gemma-4") -> 3
            l.contains("gemma-3") -> 4
            l.contains("llama-3.1-8b") || l.contains("llama3.1-8b") -> 5
            l.contains("llama") -> 6
            else -> 9
        }
    }

    private suspend fun candidates(provider: Provider, base: String, key: String, preferred: String, needsVision: Boolean): List<String> {
        val pref = preferred.trim().takeIf { it.isNotBlank() && !it.equals("auto", true) }
        if (pref != null) return listOf(pref)
        var found = discover(base, key).filter { isChatModel(it) }
        if (provider == Provider.OPENROUTER) found = found.filter { it.endsWith(":free") }
        val pool = if (found.isNotEmpty()) found else provider.fallbackModels
        val list = if (needsVision) pool.filter { id -> provider.visionHints.any { id.lowercase().contains(it) } } else pool.sortedBy { textRank(it) }
        return list.take(5)
    }

    suspend fun generate(
        provider: Provider, base: String, key: String, model: String, system: String?, turns: List<Gemini.Turn>,
        json: Boolean, temperature: Double,
    ): Gemini.Result {
        val needsVision = turns.any { t -> t.parts.any { it.imageJpeg != null } }
        val cands = candidates(provider, base, key, model, needsVision)
        if (cands.isEmpty()) return Gemini.Result.Err(
            Gemini.ErrKind.MODEL,
            if (needsVision) "${provider.label} has no photo-reading model available for this key. Scanning will use on-device text recognition, or switch to Gemini, Groq or OpenRouter in Settings."
            else "No usable model found for ${provider.label}. Pick one in Settings.",
        )
        var last: Gemini.Result.Err = Gemini.Result.Err(Gemini.ErrKind.OTHER, "Unknown error")
        for (m in cands) {
            val sys = if (json) (system.orEmpty() + "\n\nRespond with ONLY valid JSON. No markdown fences, no commentary.").trim() else system
            val r = call(provider, base, key, m, sys, turns, json, temperature)
            if (r is Gemini.Result.Ok) return r
            last = r as Gemini.Result.Err
            if (last.kind != Gemini.ErrKind.MODEL && last.kind != Gemini.ErrKind.QUOTA && last.kind != Gemini.ErrKind.PERMISSION) return last
        }
        return last
    }

    private suspend fun call(
        provider: Provider, base: String, key: String, model: String, system: String?, turns: List<Gemini.Turn>,
        json: Boolean, temperature: Double,
    ): Gemini.Result = withContext(Dispatchers.IO) {
        try {
            val msgs = JSONArray()
            if (!system.isNullOrBlank()) msgs.put(JSONObject().put("role", "system").put("content", system))
            for (t in turns) {
                val role = if (t.role == "model") "assistant" else "user"
                val hasImg = t.parts.any { it.imageJpeg != null }
                if (!hasImg) {
                    msgs.put(JSONObject().put("role", role).put("content", t.parts.joinToString("\n") { it.text.orEmpty() }))
                } else {
                    val content = JSONArray()
                    for (part in t.parts) {
                        part.text?.let { content.put(JSONObject().put("type", "text").put("text", it)) }
                        part.imageJpeg?.let {
                            content.put(JSONObject().put("type", "image_url").put("image_url",
                                JSONObject().put("url", "data:image/jpeg;base64," + Base64.encodeToString(it, Base64.NO_WRAP))))
                        }
                    }
                    msgs.put(JSONObject().put("role", role).put("content", content))
                }
            }
            val body = JSONObject().put("model", model).put("messages", msgs).put("temperature", temperature)
            // JSON mode is requested in the prompt itself (works on every provider); only the stricter flag is skipped.
            val req = Request.Builder().url("$base/chat/completions")
                .header("Authorization", "Bearer $key")
                .post(body.toString().toRequestBody("application/json".toMediaType())).build()
            Gemini.http.newCall(req).execute().use { r ->
                val raw = r.body?.string().orEmpty()
                if (r.isSuccessful) parseOk(raw, model, provider) else parseError(r.code, raw, provider)
            }
        } catch (e: UnknownHostException) {
            Gemini.Result.Err(Gemini.ErrKind.NETWORK, "No internet connection.")
        } catch (e: SocketTimeoutException) {
            Gemini.Result.Err(Gemini.ErrKind.NETWORK, "The request timed out. Please try again.")
        } catch (e: IOException) {
            Gemini.Result.Err(Gemini.ErrKind.NETWORK, "Network problem: ${e.message ?: "connection failed"}")
        } catch (e: Exception) {
            Gemini.Result.Err(Gemini.ErrKind.OTHER, e.message ?: "Unexpected error")
        }
    }

    private fun parseOk(raw: String, model: String, provider: Provider): Gemini.Result {
        val text = runCatching {
            val c = JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").opt("content")
            if (c is JSONArray) (0 until c.length()).joinToString("") { c.getJSONObject(it).optString("text") } else c?.toString().orEmpty()
        }.getOrDefault("").trim()
        return if (text.isEmpty() || text == "null") Gemini.Result.Err(Gemini.ErrKind.MODEL, "${provider.label} returned an empty answer.")
        else Gemini.Result.Ok(text, model)
    }

    private fun parseError(code: Int, raw: String, provider: Provider): Gemini.Result.Err {
        val msg = runCatching {
            val e = JSONObject(raw).opt("error")
            if (e is JSONObject) e.optString("message") else JSONObject(raw).optString("message")
        }.getOrNull().orEmpty()
        val n = provider.label
        return when (code) {
            401 -> Gemini.Result.Err(Gemini.ErrKind.INVALID_KEY, "$n did not accept the API key (401). Check it in Settings.")
            403 -> Gemini.Result.Err(Gemini.ErrKind.PERMISSION, "This key isn't allowed to use that model. ${msg.take(120)}".trim())
            402 -> Gemini.Result.Err(Gemini.ErrKind.QUOTA, "$n says this needs credit (402). Choose a free model or another provider.")
            404, 400 -> Gemini.Result.Err(Gemini.ErrKind.MODEL, msg.ifBlank { "Model not available." })
            429 -> Gemini.Result.Err(Gemini.ErrKind.QUOTA, "$n free-tier limit reached. Wait a minute and try again.")
            500, 502, 503, 504 -> Gemini.Result.Err(Gemini.ErrKind.MODEL, "$n is busy right now. Please try again shortly.")
            else -> Gemini.Result.Err(Gemini.ErrKind.OTHER, msg.ifBlank { "Request failed ($code)." })
        }
    }
}
