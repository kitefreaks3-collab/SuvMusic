package com.suvojeet.suvmusic.studio

import com.suvojeet.suvmusic.data.SessionManager
import kotlinx.coroutines.flow.first
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Optional, explicit request. No audio, history, track list or room info is sent. */
internal data class DjPlan(val terms: String, val intro: String) {
    companion object {
        private val http by lazy {
            OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                .callTimeout(25, TimeUnit.SECONDS).build()
        }
        private const val INSTRUCTION = "Turn the listening request into JSON only. " +
            "Fields: terms (2-6 plain music search keywords, including requested language, mood and artists), " +
            "intro (one short friendly original spoken DJ introduction, same language as request). " +
            "Do not provide lyrics, links, commands or Markdown. Request: "

        // Called on Dispatchers.IO by StudioMix.
        suspend fun generate(prompt: String, prefs: SessionManager): DjPlan {
            require(prompt.isNotBlank())
            val text = INSTRUCTION + prompt.take(240)
            val provider = prefs.selectedAiProviderFlow.first()
            val req = Request.Builder()
            val json = JSONObject()
            val user = JSONObject().put("role", "user").put("content", text)
            when (provider) {
                "OPENAI" -> {
                    val key = prefs.openaiApiKeyFlow.first().trim()
                    require(key.isNotBlank())
                    req.url("https://api.openai.com/v1/chat/completions").header("Authorization", "Bearer $key")
                    json.put("model", prefs.openaiModelFlow.first()).put("messages", JSONArray().put(user))
                        .put("response_format", JSONObject().put("type", "json_object"))
                }
                "GEMINI" -> {
                    val key = prefs.geminiApiKeyFlow.first().trim()
                    val model = prefs.geminiModelFlow.first()
                    require(key.isNotBlank() && model.matches(Regex("[A-Za-z0-9._-]+")))
                    req.url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                        .header("x-goog-api-key", key)
                    val parts = JSONArray().put(JSONObject().put("text", text))
                    json.put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                        .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
                }
                "ANTHROPIC" -> {
                    val key = prefs.anthropicApiKeyFlow.first().trim()
                    require(key.isNotBlank())
                    req.url("https://api.anthropic.com/v1/messages").header("x-api-key", key)
                        .header("anthropic-version", "2023-06-01")
                    json.put("model", prefs.anthropicModelFlow.first()).put("max_tokens", 240)
                        .put("messages", JSONArray().put(user))
                }
                else -> error("Choose a direct provider in AI settings.")
            }
            val post = req.post(json.toString().toRequestBody("application/json".toMediaType())).build()
            return http.newCall(post).execute().use {
                check(it.isSuccessful)
                val j = JSONObject(it.peekBody(64 * 1024L).string())
                decode(provider, j)
            }
        }

        // Read only public text blocks. Providers may split JSON across parts.
        internal fun decode(provider: String, response: JSONObject): DjPlan {
            fun blocks(parts: JSONArray, gemini: Boolean) = buildString {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    if (gemini && part.optBoolean("thought", false)) continue
                    if (!gemini && part.optString("type") != "text") continue
                    if (part.opt("text") is String) append(part.getString("text"))
                }
            }
            val value = when (provider) {
                "OPENAI" -> response.getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content")
                "GEMINI" -> blocks(response.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts"), true)
                "ANTHROPIC" -> blocks(response.getJSONArray("content"), false)
                else -> error("Unsupported AI provider")
            }
            val start = value.indexOf('{')
            val end = value.lastIndexOf('}')
            require(start >= 0 && end > start)
            val plan = JSONObject(value.substring(start, end + 1))
            val terms = MixRules.key(plan.opt("terms") as? String ?: "").take(120).trim()
            require(terms.isNotEmpty())
            val intro = (plan.opt("intro") as? String).orEmpty().trim().take(160)
            return DjPlan(terms, intro)
        }
    }
}
