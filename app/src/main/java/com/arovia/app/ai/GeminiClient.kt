package com.arovia.app.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.Inet6Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Minimal Gemini REST client (generateContent). No SDK needed.
 * The API key is sent in the x-goog-api-key header, never in the URL.
 */
object Gemini {
    class Part(val text: String? = null, val imageJpeg: ByteArray? = null)
    class Turn(val role: String, val parts: List<Part>) // role: "user" | "model"

    enum class ErrKind { NO_KEY, INVALID_KEY, PERMISSION, QUOTA, MODEL, BLOCKED, NETWORK, OTHER }

    sealed class Result {
        data class Ok(val text: String, val modelUsed: String) : Result()
        data class Err(val kind: ErrKind, val message: String) : Result()
    }

    private const val BASE = "https://generativelanguage.googleapis.com/v1beta"

    /** Used only if the model list can't be fetched. Free-tier friendly "flash" models first. */
    private val FALLBACK_MODELS = listOf(
        "gemini-2.5-flash", "gemini-flash-latest", "gemini-2.5-flash-lite", "gemini-flash-lite-latest",
        "gemini-2.0-flash", "gemini-2.0-flash-lite",
    )

    /**
     * One shared client. Broken IPv6 on some home Wi-Fi routers makes plain HttpURLConnection hang for a long time,
     * so IPv4 addresses are tried first and connections are kept alive and reused.
     */
    internal val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(75, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> =
                    Dns.SYSTEM.lookup(hostname).sortedBy { it is Inet6Address }
            })
            .build()
    }

    private var cachedKey: String = ""
    private var cachedModels: List<String> = emptyList()
    private var cachedAt: Long = 0L

    /** Ranks model names so stable free-tier flash models come first and exotic ones last. */
    private fun rank(name: String): Int {
        val n = name.lowercase()
        if (!n.startsWith("gemini")) return 99
        if (listOf("embedding", "image", "tts", "audio", "live", "vision", "robotics", "computer", "aqa", "imagen", "veo", "native").any { n.contains(it) }) return 90
        val preview = listOf("preview", "exp", "thinking").any { n.contains(it) }
        val flash = n.contains("flash")
        val lite = n.contains("lite")
        val pro = n.contains("pro")
        return when {
            flash && !lite && !preview -> if (n.contains("latest")) 2 else 1
            flash && lite && !preview -> 3
            flash && !preview -> 4
            flash -> 5
            pro -> 8
            else -> 6
        }
    }

    /** Asks Google which models THIS key may use for generateContent. Cached for 30 minutes. */
    private suspend fun availableModels(key: String): List<String> {
        val now = System.currentTimeMillis()
        if (key == cachedKey && cachedModels.isNotEmpty() && now - cachedAt < 30 * 60_000L) return cachedModels
        val list = withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder().url("$BASE/models?pageSize=200").header("x-goog-api-key", key).get().build()
                http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use emptyList<String>()
                    val arr = JSONObject(r.body?.string().orEmpty()).optJSONArray("models") ?: return@use emptyList<String>()
                    val out = ArrayList<String>()
                    for (i in 0 until arr.length()) {
                        val m = arr.getJSONObject(i)
                        val methods = m.optJSONArray("supportedGenerationMethods")
                        var ok = false
                        if (methods != null) for (k in 0 until methods.length()) if (methods.getString(k) == "generateContent") ok = true
                        if (ok) out += m.optString("name").removePrefix("models/")
                    }
                    out.filter { rank(it) < 90 }.sortedWith(compareBy({ rank(it) }, { it.length }))
                }
            } catch (_: Exception) { emptyList() }
        }
        if (list.isNotEmpty()) { cachedKey = key; cachedModels = list; cachedAt = now }
        return list
    }

    /** Models worth trying, best first (limited so a failing key doesn't spin for minutes). */
    private suspend fun candidatesFor(key: String, preferred: String): List<String> {
        val discovered = availableModels(key)
        val pref = preferred.trim().takeIf { it.isNotBlank() && !it.equals("auto", true) }
        val base = if (discovered.isNotEmpty()) discovered else FALLBACK_MODELS
        return (listOfNotNull(pref) + base).distinct().take(6)
    }

    suspend fun generate(
        apiKey: String,
        model: String,
        system: String?,
        turns: List<Turn>,
        json: Boolean = false,
        temperature: Double = 0.3,
    ): Result {
        if (apiKey.isBlank()) return Result.Err(ErrKind.NO_KEY, "No Gemini API key has been added yet.")
        val key = apiKey.trim()
        var last: Result.Err = Result.Err(ErrKind.OTHER, "Unknown error")
        for (m in candidatesFor(key, model)) {
            val r = call(key, m, system, turns, json, temperature)
            if (r is Result.Ok) return r
            last = r as Result.Err
            // Try the next model when this one is missing, not permitted for this key, or out of free quota.
            if (last.kind != ErrKind.MODEL && last.kind != ErrKind.QUOTA && last.kind != ErrKind.PERMISSION) return last
        }
        return last
    }

    private suspend fun call(
        key: String, model: String, system: String?, turns: List<Turn>, json: Boolean, temperature: Double,
    ): Result = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                if (!system.isNullOrBlank()) {
                    put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                }
                put("contents", JSONArray().apply {
                    for (t in turns) {
                        put(JSONObject().apply {
                            put("role", t.role)
                            put("parts", JSONArray().apply {
                                for (p in t.parts) {
                                    if (p.text != null) put(JSONObject().put("text", p.text))
                                    if (p.imageJpeg != null) {
                                        put(JSONObject().put("inline_data", JSONObject()
                                            .put("mime_type", "image/jpeg")
                                            .put("data", Base64.encodeToString(p.imageJpeg, Base64.NO_WRAP))))
                                    }
                                }
                            })
                        })
                    }
                })
                put("generationConfig", JSONObject().apply {
                    put("temperature", temperature)
                    if (json) put("responseMimeType", "application/json")
                })
            }
            val req = Request.Builder()
                .url("$BASE/models/$model:generateContent")
                .header("x-goog-api-key", key)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            http.newCall(req).execute().use { r ->
                val raw = r.body?.string().orEmpty()
                if (r.isSuccessful) parseOk(raw, model) else parseError(r.code, raw)
            }
        } catch (e: UnknownHostException) {
            Result.Err(ErrKind.NETWORK, "No internet connection.")
        } catch (e: SocketTimeoutException) {
            Result.Err(ErrKind.NETWORK, "The request timed out. Please try again.")
        } catch (e: IOException) {
            Result.Err(ErrKind.NETWORK, "Network problem: ${e.message ?: "connection failed"}")
        } catch (e: Exception) {
            Result.Err(ErrKind.OTHER, e.message ?: "Unexpected error")
        }
    }

    private fun parseOk(raw: String, model: String): Result {
        val root = JSONObject(raw)
        val cands = root.optJSONArray("candidates")
        if (cands == null || cands.length() == 0) {
            val reason = root.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            return Result.Err(ErrKind.BLOCKED, if (reason.isNotBlank()) "The request was blocked ($reason)." else "The model returned no answer.")
        }
        val parts = cands.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
        val sb = StringBuilder()
        if (parts != null) for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
        val text = sb.toString().trim()
        return if (text.isEmpty()) Result.Err(ErrKind.BLOCKED, "The model returned an empty answer.") else Result.Ok(text, model)
    }

    private fun parseError(code: Int, raw: String): Result.Err {
        val msg = runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull().orEmpty()
        val low = msg.lowercase()
        return when (code) {
            400 -> if (low.contains("api key not valid") || low.contains("api_key_invalid")) Result.Err(ErrKind.INVALID_KEY, "Google did not accept the API key. Check it in Settings.")
                   else if (low.contains("model")) Result.Err(ErrKind.MODEL, msg)
                   else Result.Err(ErrKind.OTHER, msg.ifBlank { "The request was rejected (400)." })
            401 -> Result.Err(ErrKind.INVALID_KEY, "Google did not accept the API key (401). Check it in Settings.")
            403 -> Result.Err(ErrKind.PERMISSION, "This key isn't allowed to use that model. ${msg.take(120)}".trim())
            404 -> Result.Err(ErrKind.MODEL, "Model not found.")
            429 -> Result.Err(ErrKind.QUOTA, "Free-tier limit reached. Wait a minute and try again.")
            500, 502, 503, 504 -> Result.Err(ErrKind.MODEL, "Gemini is busy right now. Please try again shortly.")
            else -> Result.Err(ErrKind.OTHER, msg.ifBlank { "Request failed ($code)." })
        }
    }

    /** Models sometimes wrap JSON in ``` fences even in JSON mode. */
    fun cleanJson(text: String): String {
        var t = text.trim()
        if (t.startsWith("```")) {
            t = t.removePrefix("```json").removePrefix("```JSON").removePrefix("```").trim()
            t = t.removeSuffix("```").trim()
        }
        val start = t.indexOfFirst { it == '{' || it == '[' }
        val end = t.indexOfLast { it == '}' || it == ']' }
        return if (start >= 0 && end > start) t.substring(start, end + 1) else t
    }

    fun friendly(e: Result.Err): String = when (e.kind) {
        ErrKind.NO_KEY -> "Add an AI key in Settings → Arovia AI (Gemini, Groq, OpenRouter…) to use this feature."
        else -> e.message
    }
}
