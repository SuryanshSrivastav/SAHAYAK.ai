package com.hackathon.mindguard

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChatActivity : AppCompatActivity() {

    private lateinit var messagesContainer: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var inputBox: EditText
    private lateinit var sendButton: ImageButton
    private lateinit var chatbotClient: MentalHealthChatbotClient
    private lateinit var criticalSupportCard: TextView
    private lateinit var dataCollector: UsageDataCollector
    private lateinit var stressPredictor: StressPredictor
    private lateinit var typingIndicatorContainer: LinearLayout
    private lateinit var typingIndicatorText: TextView

    private val typingFrames = listOf(
        "Assistant is typing.",
        "Assistant is typing..",
        "Assistant is typing..."
    )
    private var typingFrameIndex = 0
    private val typingRunnable = object : Runnable {
        override fun run() {
            if (!::typingIndicatorText.isInitialized) return
            typingIndicatorText.text = typingFrames[typingFrameIndex % typingFrames.size]
            typingFrameIndex = (typingFrameIndex + 1) % typingFrames.size
            typingIndicatorText.postDelayed(this, 350L)
        }
    }

    private var screenTime: Float = 0f
    private var unlocks: Float = 0f
    private var sleepDuration: Float = 0f
    private var callsCount: Float = 0f
    private var lateNightUsage: Float = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        messagesContainer = findViewById(R.id.ll_chat_messages)
        scrollView = findViewById(R.id.sv_chat_messages)
        inputBox = findViewById(R.id.et_chat_input)
        sendButton = findViewById(R.id.btn_chat_send)
        criticalSupportCard = findViewById(R.id.tv_critical_support)
        typingIndicatorContainer = findViewById(R.id.ll_typing_indicator)
        typingIndicatorText = findViewById(R.id.tv_typing_indicator)

        chatbotClient = MentalHealthChatbotClient(BuildConfig.GROQ_API_KEY)
        dataCollector = UsageDataCollector(applicationContext)
        stressPredictor = StressPredictor(applicationContext)
        loadContextFromIntent()
        loadPersistedChat()
        if (ChatManager.getRecentHistory().isEmpty()) {
            requestInitialAssistantMessage()
        }

        sendButton.setOnClickListener {
            val userMessage = inputBox.text.toString().trim()
            if (userMessage.isEmpty()) return@setOnClickListener
            addMessage("You", userMessage, true)
            ChatManager.addMessage(role = "user", content = userMessage)
            inputBox.text.clear()
            sendUserMessage(userMessage)
        }
    }

    private fun loadPersistedChat() {
        ChatManager.getRecentHistory().forEach { message ->
            when (message.role) {
                "user" -> addMessage("You", message.content, true)
                "assistant" -> addMessage("Assistant", message.content, false)
            }
        }
    }

    private fun loadContextFromIntent() {
        screenTime = intent.getFloatExtra(ChatContextKeys.EXTRA_SCREEN_TIME, 0f)
        unlocks = intent.getFloatExtra(ChatContextKeys.EXTRA_UNLOCKS, 0f)
        sleepDuration = intent.getFloatExtra(ChatContextKeys.EXTRA_SLEEP_DURATION, 0f)
        callsCount = intent.getFloatExtra(ChatContextKeys.EXTRA_CALLS, 0f)
        lateNightUsage = intent.getFloatExtra(ChatContextKeys.EXTRA_LATE_NIGHT_USAGE, 0f)
    }

    private fun sendUserMessage(userMessage: String) {
        sendButton.isEnabled = false
        showTypingIndicator(true)

        refreshLiveContext(
            onReady = { context ->
                val messages = chatbotClient.buildConversationMessages(
                    context = context,
                    history = ChatManager.getRecentHistory().dropLast(1),
                    userMessage = userMessage
                )
                chatbotClient.sendMessageAsync(
                    messages = messages,
                    onSuccess = { response ->
                        lifecycleScope.launch(Dispatchers.Main) {
                            showTypingIndicator(false)
                            delay(pickHumanDelayMs())
                            addMessage("Assistant", response, false)
                            ChatManager.addMessage(role = "assistant", content = response)
                            sendButton.isEnabled = true
                        }
                    },
                    onError = { error ->
                        runOnUiThread {
                            showTypingIndicator(false)
                            addMessage("Assistant", "Could not get response: ${error.message ?: "Unknown error"}", false)
                            sendButton.isEnabled = true
                        }
                    }
                )
            },
            onError = { error ->
                runOnUiThread {
                    showTypingIndicator(false)
                    addMessage("Assistant", "Could not refresh context: ${error.message ?: "Unknown error"}", false)
                    sendButton.isEnabled = true
                }
            }
        )
    }

    private fun addMessage(sender: String, message: String, isUser: Boolean) {
        val row = layoutInflater.inflate(R.layout.view_chat_message, messagesContainer, false) as LinearLayout
        val bubble = row.findViewById<TextView>(R.id.tv_message_bubble)
        val avatar = row.findViewById<ImageView>(R.id.iv_assistant_avatar)

        row.gravity = if (isUser) Gravity.END else Gravity.START
        avatar.visibility = if (isUser) View.GONE else View.VISIBLE

        val displayText = if (!isUser) addWarmEmojiIfAppropriate(message) else message
        bubble.text = displayText
        bubble.setLineSpacing(0f, 1.15f)
        bubble.setTextColor(
            ContextCompat.getColor(
                this,
                if (isUser) R.color.chat_user_text else R.color.chat_bot_text
            )
        )
        bubble.setBackgroundResource(if (isUser) R.drawable.bg_chat_user else R.drawable.bg_chat_bot)
        bubble.maxWidth = (resources.displayMetrics.widthPixels * 0.78f).toInt()

        row.alpha = 0f
        row.translationY = dpToPx(6f)
        messagesContainer.addView(row)
        row.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(160L)
            .start()

        scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun showTypingIndicator(show: Boolean) {
        if (show) {
            typingIndicatorContainer.visibility = View.VISIBLE
            typingFrameIndex = 0
            typingIndicatorText.removeCallbacks(typingRunnable)
            typingIndicatorText.post(typingRunnable)
            scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
        } else {
            typingIndicatorText.removeCallbacks(typingRunnable)
            typingIndicatorContainer.visibility = View.GONE
        }
    }

    private fun requestInitialAssistantMessage() {
        sendButton.isEnabled = false
        showTypingIndicator(true)

        refreshLiveContext(
            onReady = { context ->
                val prompt = chatbotClient.buildInitialObservationPrompt(context)
                chatbotClient.sendMessageAsync(
                    prompt = prompt,
                    onSuccess = { response ->
                        lifecycleScope.launch(Dispatchers.Main) {
                            showTypingIndicator(false)
                            delay(pickHumanDelayMs())
                            addMessage("Assistant", response, false)
                            ChatManager.addMessage(role = "assistant", content = response)
                            sendButton.isEnabled = true
                        }
                    },
                    onError = { error ->
                        runOnUiThread {
                            showTypingIndicator(false)
                            addMessage("Assistant", "Could not get response: ${error.message ?: "Unknown error"}", false)
                            sendButton.isEnabled = true
                        }
                    }
                )
            },
            onError = { error ->
                runOnUiThread {
                    showTypingIndicator(false)
                    addMessage("Assistant", "Could not refresh context: ${error.message ?: "Unknown error"}", false)
                    sendButton.isEnabled = true
                }
            }
        )
    }

    // Refresh context before each assistant response so prompts always use latest data.
    private fun refreshLiveContext(
        onReady: (MentalHealthChatbotClient.LiveContext) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        lifecycleScope.launch(Dispatchers.Default) {
            try {
                val features = dataCollector.collectTodayFeatures()
                stressPredictor.initialize()
                val prediction = stressPredictor.predict(features)

                val latestStressLevel = prediction.label
                screenTime = features.totalScreenTimeMins
                unlocks = features.numUnlocks
                sleepDuration = features.sleepDuration
                callsCount = features.callsMade + features.callsReceived
                lateNightUsage = features.lateNightUsageMins

                val context = MentalHealthChatbotClient.LiveContext(
                    stressLevel = latestStressLevel,
                    screenTime = screenTime,
                    unlocks = unlocks,
                    sleepDuration = sleepDuration,
                    callsCount = callsCount,
                    lateNightUsage = lateNightUsage
                )

                withContext(Dispatchers.Main) {
                    updateCriticalSupportCard(latestStressLevel)
                }
                onReady(context)
            } catch (t: Throwable) {
                onError(t)
            }
        }
    }

    private fun updateCriticalSupportCard(latestStressLevel: String) {
        criticalSupportCard.visibility = if (latestStressLevel.equals("High Stress", ignoreCase = true)) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    override fun onDestroy() {
        stressPredictor.close()
        super.onDestroy()
    }

    private fun pickHumanDelayMs(): Long {
        // Subtle realism: keep responses feeling human without slowing UX too much.
        return (300L..800L).random()
    }

    private fun addWarmEmojiIfAppropriate(text: String): String {
        val trimmed = text.trimStart()
        if (trimmed.isEmpty()) return text
        val lower = trimmed.lowercase()
        if (lower.startsWith("could not ") || lower.startsWith("error")) return text

        val emoji = when {
            stressPredictorIsHighStress() -> "🫶"
            lateNightUsage >= 60f -> "🌙"
            screenTime >= 240f -> "🌿"
            else -> "💛"
        }

        // Avoid stacking emojis if the model already uses one up front.
        val alreadyHasLeadingEmoji = listOf("🫶", "🌙", "🌿", "💛", "🙂", "🙏").any { trimmed.startsWith(it) }
        return if (alreadyHasLeadingEmoji) text else "$emoji $text"
    }

    private fun stressPredictorIsHighStress(): Boolean {
        // Uses the latest UI-level stress label we already compute in refreshLiveContext.
        return criticalSupportCard.visibility == View.VISIBLE
    }

    private fun dpToPx(dp: Float): Float {
        return dp * resources.displayMetrics.density
    }

}
