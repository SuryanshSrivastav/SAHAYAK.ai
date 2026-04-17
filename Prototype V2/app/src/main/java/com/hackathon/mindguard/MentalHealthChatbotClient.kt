package com.hackathon.mindguard

import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class MentalHealthChatbotClient(
    private val apiKey: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val endpoint = "https://api.groq.com/openai/v1/chat/completions"
    private val systemPrompt = """
        You are a mental wellness assistant for users in India.

        Rules:
        - Do NOT greet
        - Do NOT mention stress level directly
        - Acknowledge feelings
        - Give short actionable suggestions
        - Ask at most one follow-up question
        - Be supportive and natural
        - Use subtle emoji when appropriate
        - NEVER suggest US or international helplines
        - ONLY suggest Indian emergency or mental health helplines
        - If crisis resources are needed, provide at most 1-2 options
        - Prefer these India resources when relevant:
          - AASRA: +91-9820466726
          - Kiran Mental Health Helpline: 1800-599-0019
          - Emergency: 112
    """.trimIndent()

    data class LiveContext(
        val stressLevel: String,
        val screenTime: Float,
        val unlocks: Float,
        val sleepDuration: Float,
        val callsCount: Float,
        val lateNightUsage: Float
    )

    private fun buildBaseContextBlock(
        context: LiveContext
    ): String {
        return """
            - Stress level: ${context.stressLevel}
            - Screen time: ${"%.0f".format(context.screenTime)} mins
            - Phone unlocks: ${"%.0f".format(context.unlocks)}
            - Sleep duration: ${"%.1f".format(context.sleepDuration)} hours
            - Calls today: ${"%.0f".format(context.callsCount)}
            - Late-night usage: ${"%.0f".format(context.lateNightUsage)} mins
        """.trimIndent()
    }

    private fun isDistressLanguage(message: String): Boolean {
        val normalized = message.lowercase()
        val distressSignals = listOf("tired", "stressed", "overwhelmed", "anxious", "can't handle")
        val negationRegex = Regex("""\b(?:not|no|don't|dont)\b""")

        distressSignals.forEach { keyword ->
            var searchStart = 0
            while (true) {
                val keywordIndex = normalized.indexOf(keyword, startIndex = searchStart)
                if (keywordIndex < 0) break

                val windowStart = (keywordIndex - 10).coerceAtLeast(0)
                val prefixWindow = normalized.substring(windowStart, keywordIndex)
                val isNegated = negationRegex.containsMatchIn(prefixWindow)

                if (!isNegated) {
                    return true
                }
                searchStart = keywordIndex + keyword.length
            }
        }
        return false
    }

    fun buildInitialObservationPrompt(context: LiveContext): String {
        return """
            You are a mental wellness assistant.

            Internal context (DO NOT mention directly):
            ${buildBaseContextBlock(context)}

            Conversation rules:
            - Do NOT mention stress level explicitly
            - Start with an observation turned into a question
            - Ask 1 follow-up question at a time
            - Keep tone natural and conversational
            - Keep responses short (1-2 lines)
            - Do not greet
            - Avoid robotic phrasing
            - Include exactly 1 subtle emoji that matches the tone (e.g., 🌿, 💛, 😴, 😟). Avoid flashy emojis.
        """.trimIndent()
    }

    fun buildChatPrompt(
        context: LiveContext,
        userMessage: String
    ): String {
        val shouldSuggestHumanSupport =
            context.stressLevel.equals("High Stress", ignoreCase = true) && isDistressLanguage(userMessage)

        val highDistressInstruction = if (shouldSuggestHumanSupport) {
            """
            High distress handling:
            - Gently suggest human support once in this response:
              "It might help to talk to someone you trust, like a family member or close friend."
            - If emergency support is needed, offer only India-based options (max 1-2):
              - Emergency 112
              - Kiran 1800-599-0019 OR AASRA +91-9820466726
            - Keep tone supportive, not alarming
            """.trimIndent()
        } else {
            ""
        }

        return """
            You are a mental wellness assistant.

            Internal context (DO NOT mention directly):
            ${buildBaseContextBlock(context)}

            User message:
            $userMessage

            Conversation rules:
            - Do NOT mention stress level explicitly
            - Do NOT say "based on your data"
            - Start with a natural observation as a question when appropriate
            - Ask only one follow-up question at a time
            - Keep response short (1-2 lines)
            - Keep it conversational and human-like
            - Avoid repeating the same question style back-to-back
            - Focus only on sleep, habits, energy, and emotional state
            - Do not give medical advice
            - Include exactly 1 subtle emoji that matches the tone (e.g., 🌿, 💛, 😴, 😟). Avoid flashy emojis.
            $highDistressInstruction
        """.trimIndent()
    }

    fun buildConversationMessages(
        context: LiveContext,
        history: List<Message>,
        userMessage: String
    ): JSONArray {
        val shouldSuggestHumanSupport =
            context.stressLevel.equals("High Stress", ignoreCase = true) && isDistressLanguage(userMessage)
        val dynamicGuidance = buildString {
            appendLine("Internal context (DO NOT mention directly):")
            appendLine(buildBaseContextBlock(context))
            appendLine()
            appendLine("Current response guidance:")
            appendLine("- Keep response short (1-2 lines)")
            appendLine("- Focus on sleep, habits, energy, and emotional state")
            appendLine("- Do not give medical advice")
            appendLine("- Use only India-based emergency resources when needed")
            appendLine("- Never provide US or international helplines")
            if (shouldSuggestHumanSupport) {
                appendLine("- Distress appears high, gently suggest talking to a trusted person once")
                appendLine("- If sharing helplines, include at most 1-2 options from: 112, Kiran 1800-599-0019, AASRA +91-9820466726")
            }
        }.trim()

        return JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                }
            )
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", dynamicGuidance)
                }
            )
            history.forEach { message ->
                put(
                    JSONObject().apply {
                        put("role", message.role)
                        put("content", message.content)
                    }
                )
            }
            put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", userMessage)
                }
            )
        }
    }

    fun sendMessageAsync(
        prompt: String,
        onSuccess: (String) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val messages = JSONArray().put(
            JSONObject().apply {
                put("role", "user")
                put("content", prompt)
            }
        )
        sendMessageAsync(messages, onSuccess, onError)
    }

    fun sendMessageAsync(
        messages: JSONArray,
        onSuccess: (String) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        if (apiKey.isBlank()) {
            onError(IllegalStateException("GROQ_API_KEY is missing."))
            return
        }

        val body = JSONObject().apply {
            put("model", "llama-3.1-8b-instant")
            put("temperature", 0.4)
            put("max_tokens", 150)
            put("messages", messages)
        }

        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                onError(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val responseText = it.body?.string().orEmpty()
                    if (!it.isSuccessful) {
                        onError(IllegalStateException("Chat API failed (${it.code}): $responseText"))
                        return
                    }
                    try {
                        val json = JSONObject(responseText)
                        val result = json.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content")
                            ?.trim()
                            ?.takeIf { content -> content.isNotBlank() }
                            ?: "I could not generate suggestions right now."
                        onSuccess(result)
                    } catch (t: Throwable) {
                        onError(t)
                    }
                }
            }
        })
    }
}
