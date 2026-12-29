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
                val value = when (provider) {
                    "OPENAI" -> j.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                    "GEMINI" -> j.getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
                        .getJSONArray("parts").getJSONObject(0).getString("text")
                    else -> j.getJSONArray("content").getJSONObject(0).getString("text")
                }
                val plan = JSONObject(value.substring(value.indexOf('{'), value.lastIndexOf('}') + 1))
                val terms = MixRules.key(plan.getString("terms")).take(120).trim()
                require(terms.isNotEmpty())
                DjPlan(terms, plan.optString("intro").trim().take(160))
            }
        }
    }
}
