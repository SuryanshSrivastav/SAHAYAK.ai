package com.hackathon.mindguard

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChatActivity : AppCompatActivity() {

    private lateinit var messagesContainer: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var inputBox: EditText
    private lateinit var sendButton: Button
    private lateinit var chatbotClient: MentalHealthChatbotClient
    private lateinit var criticalSupportCard: TextView
    private lateinit var dataCollector: UsageDataCollector
    private lateinit var stressPredictor: StressPredictor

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
        addMessage("Assistant", "Thinking...", false)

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
                        runOnUiThread {
                            removeLastMessageIfThinking()
                            addMessage("Assistant", response, false)
                            ChatManager.addMessage(role = "assistant", content = response)
                            sendButton.isEnabled = true
                        }
                    },
                    onError = { error ->
                        runOnUiThread {
                            removeLastMessageIfThinking()
                            addMessage("Assistant", "Could not get response: ${error.message ?: "Unknown error"}", false)
                            sendButton.isEnabled = true
                        }
                    }
                )
            },
            onError = { error ->
                runOnUiThread {
                    removeLastMessageIfThinking()
                    addMessage("Assistant", "Could not refresh context: ${error.message ?: "Unknown error"}", false)
                    sendButton.isEnabled = true
                }
            }
        )
    }

    private fun addMessage(sender: String, message: String, isUser: Boolean) {
        val textView = TextView(this).apply {
            text = message
            textSize = 15f
            setTextColor(if (isUser) 0xFFFFFFFF.toInt() else 0xFF2C3E50.toInt())
            setBackgroundResource(if (isUser) R.drawable.bg_chat_user else R.drawable.bg_chat_bot)
            setPadding(40, 24, 40, 24)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 16
                gravity = if (isUser) Gravity.END else Gravity.START
            }
            layoutParams = lp
        }
        messagesContainer.addView(textView)
        scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun removeLastMessageIfThinking() {
        val lastChild = messagesContainer.getChildAt(messagesContainer.childCount - 1) as? TextView
        if (lastChild?.text?.toString()?.startsWith("Assistant: Thinking...") == true) {
            messagesContainer.removeView(lastChild)
        }
    }

    private fun requestInitialAssistantMessage() {
        sendButton.isEnabled = false
        addMessage("Assistant", "Thinking...", false)

        refreshLiveContext(
            onReady = { context ->
                val prompt = chatbotClient.buildInitialObservationPrompt(context)
                chatbotClient.sendMessageAsync(
                    prompt = prompt,
                    onSuccess = { response ->
                        runOnUiThread {
                            removeLastMessageIfThinking()
                            addMessage("Assistant", response, false)
                            ChatManager.addMessage(role = "assistant", content = response)
                            sendButton.isEnabled = true
                        }
                    },
                    onError = { error ->
                        runOnUiThread {
                            removeLastMessageIfThinking()
                            addMessage("Assistant", "Could not get response: ${error.message ?: "Unknown error"}", false)
                            sendButton.isEnabled = true
                        }
                    }
                )
            },
            onError = { error ->
                runOnUiThread {
                    removeLastMessageIfThinking()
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

}
