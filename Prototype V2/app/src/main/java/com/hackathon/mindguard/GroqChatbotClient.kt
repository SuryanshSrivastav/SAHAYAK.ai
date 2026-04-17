package com.hackathon.mindguard

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class GroqChatbotClient(
    private val context: Context,
    private val apiKey: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private const val GROQ_URL = "https://api.groq.com/openai/v1/chat/completions"
    }

    fun buildSuggestionPrompt(
        stressLevel: String,
        screenTimeMins: Float,
        unlocks: Float,
        sleepHours: Float,
        calls: Float,
        lateNightUsageMins: Float
    ): String {
        return """
            You are a supportive wellbeing coach. Keep response to 2-3 short lines.
            - Include exactly 1 subtle emoji that matches the tone (e.g., 🌿, 💛, 😴, 😟). Avoid flashy emojis and keep it natural.
            User daily metrics:
            - Stress level: $stressLevel
            - Screen time: ${"%.0f".format(screenTimeMins)} mins
            - Unlocks: ${"%.0f".format(unlocks)}
            - Sleep: ${"%.1f".format(sleepHours)} hours
            - Calls (made + received): ${"%.0f".format(calls)}
            - Late-night usage: ${"%.0f".format(lateNightUsageMins)} mins
            Give practical suggestions only.
        """.trimIndent()
    }

    suspend fun fetchSuggestions(prompt: String): String = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "GROQ_API_KEY is missing" }
        check(hasInternetConnection()) { "No internet connection available on device." }

        val requestJson = JSONObject().apply {
            put("model", "llama-3.1-8b-instant")
            put("temperature", 0.4)
            put("max_tokens", 120)
            put(
                "messages",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    }
                )
            )
        }

        val requestBody = requestJson.toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url(GROQ_URL)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(requestBody)
            .build()

        repeat(2) { attempt ->
            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Groq API failed (${response.code}): $body")
                    }
                    val json = JSONObject(body)
                    return@withContext json
                        .optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: "No suggestions available right now."
                }
            } catch (e: UnknownHostException) {
                if (attempt == 0) {
                    delay(700)
                } else {
                    throw IllegalStateException(
                        "Unable to resolve Groq host. Check internet/DNS (disable broken Private DNS or VPN) and try again.",
                        e
                    )
                }
            }
        }

        return@withContext "No suggestions available right now."
    }

    private fun hasInternetConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
