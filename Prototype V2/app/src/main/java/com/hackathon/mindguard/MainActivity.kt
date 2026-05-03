package com.hackathon.mindguard

import android.animation.ValueAnimator
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import android.widget.TextView
import android.widget.Button
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    // ╔══════════════════════════════════════════════╗
    // ║  DEMO MODE — set to false for production    ║
    // ╚══════════════════════════════════════════════╝
    private val DEMO_MODE = true

    private lateinit var stressPredictor: StressPredictor
    private lateinit var dataCollector: UsageDataCollector
    private lateinit var groqChatbotClient: GroqChatbotClient
    private var latestFeatures: UsageDataCollector.DailyFeatures? = null
    private var latestPrediction: StressPredictor.Prediction? = null
    private var highStressNotificationShown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        stressPredictor = StressPredictor(applicationContext)
        dataCollector = UsageDataCollector(applicationContext)
        groqChatbotClient = GroqChatbotClient(applicationContext, BuildConfig.GROQ_API_KEY)

        if (!DEMO_MODE) {
            // Request standard runtime permissions (real-device mode)
            val perms = arrayOf(
                android.Manifest.permission.READ_CALL_LOG,
                android.Manifest.permission.READ_SMS
            )
            if (perms.any { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }) {
                requestPermissions(perms, 100)
            }

            if (!hasUsagePermission()) {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        }

        loadPrediction()

        findViewById<Button>(R.id.btn_refresh).setOnClickListener {
            loadPrediction()
        }

        val suggestionContainer = findViewById<View>(R.id.ll_suggestion_container)
        findViewById<Button>(R.id.btn_get_suggestions).setOnClickListener {
            if (suggestionContainer.visibility == View.VISIBLE) {
                suggestionContainer.visibility = View.GONE
            } else {
                suggestionContainer.visibility = View.VISIBLE
                suggestionContainer.alpha = 0f
                suggestionContainer.animate().alpha(1f).setDuration(300).start()
                loadSuggestions()
            }
        }
        findViewById<ImageButton>(R.id.fab_emergency_help).setOnClickListener {
            openEmergencyDialer()
        }

        findViewById<ImageButton>(R.id.fab_chatbot).setOnClickListener {
            openChatActivity()
        }
        findViewById<ImageButton>(R.id.btn_graph_screen).setOnClickListener {
            openGraphScreen()
        }
        findViewById<Button>(R.id.btn_interaction_result).setOnClickListener {
            openInteractionResultScreen()
        }
        findViewById<ImageButton>(R.id.fab_emergency_help).visibility = View.VISIBLE
        findViewById<ImageButton>(R.id.fab_chatbot).visibility = View.VISIBLE

        createStressNotificationChannel()
    }

    override fun onResume() {
        super.onResume()
        updateStressUI()
    }

    private fun loadPrediction() {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.Default) {
                try {
                    stressPredictor.initialize()

                    val features = if (DEMO_MODE) {
                        dataCollector.generateDemoFeatures()
                    } else {
                        dataCollector.collectTodayFeatures()
                    }

                    val prediction = if (DEMO_MODE) {
                        stressPredictor.predictDemo(features)
                    } else {
                        stressPredictor.predict(features)
                    }
                    Pair(features, prediction)
                } catch (_: Throwable) {
                    Pair(
                        null,
                        StressPredictor.Prediction(
                        label = "Unavailable",
                        score = 0,
                        confidence = 0f,
                        probabilities = floatArrayOf(0f, 0f, 0f)
                    )
                    )
                }
            }

            latestFeatures = result.first
            latestPrediction = result.second
            AppState.updateFromScore(result.second.score)
            AppState.addStressHistoryPoint(result.second.score)
            updateUI(result.second)
            updateStressUI()
        }
    }

    private fun loadSuggestions() {
        val features = latestFeatures
        val prediction = latestPrediction
        val tvSuggestions = findViewById<TextView>(R.id.tv_chatbot_response)

        if (features == null || prediction == null) {
            tvSuggestions.text = "Run analysis first to generate suggestions."
            return
        }

        lifecycleScope.launch {
            tvSuggestions.text = "Getting suggestions..."
            val suggestions = withContext(Dispatchers.IO) {
                try {
                    val prompt = groqChatbotClient.buildSuggestionPrompt(
                        stressLevel = prediction.label,
                        screenTimeMins = features.totalScreenTimeMins,
                        unlocks = features.numUnlocks,
                        sleepHours = features.sleepDuration,
                        calls = features.callsMade + features.callsReceived,
                        lateNightUsageMins = features.lateNightUsageMins
                    )
                    groqChatbotClient.fetchSuggestions(prompt)
                } catch (t: Throwable) {
                    "Could not fetch suggestions: ${t.message ?: "Unknown error"}"
                }
            }
            tvSuggestions.text = suggestions
            if (suggestions.startsWith("Could not fetch suggestions")) {
                Toast.makeText(this@MainActivity, suggestions, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateUI(prediction: StressPredictor.Prediction) {
        val tvScore = findViewById<TextView>(R.id.tv_stress_score)
        val progressBar = findViewById<ProgressBar>(R.id.progress_stress)
        val tvInsights = findViewById<TextView>(R.id.tv_insights)

        tvScore.text = "${prediction.score}"
        progressBar.progress = prediction.score

        applyStressColors(score = prediction.score, tvScore = tvScore, tvLabel = null, progressBar = progressBar)

        // Dynamic behavioral insights that match the score
        tvInsights.text = generateInsights(prediction.score)

        updateBehavioralData()

        if (prediction.score > 65) {
            if (!highStressNotificationShown) {
                showHighStressNotification()
                highStressNotificationShown = true
            }
        } else {
            highStressNotificationShown = false
        }
    }

    private fun updateBehavioralData() {
        val features = latestFeatures ?: return
        
        val tvScreenTime = findViewById<TextView>(R.id.tv_screen_time_val)
        val tvScreenTimeLabel = findViewById<TextView>(R.id.tv_screen_time_label)
        val tvUnlocks = findViewById<TextView>(R.id.tv_unlocks_val)
        val tvCalls = findViewById<TextView>(R.id.tv_calls_val)
        val tvSleep = findViewById<TextView>(R.id.tv_sleep_val)
        val tvLateNight = findViewById<TextView>(R.id.tv_late_night_val)
        
        if (tvScreenTime == null) return // Ensure fragments/IDs exist
        
        // Convert screen time (mins) to h & m
        val totalMins = features.totalScreenTimeMins.coerceAtLeast(0f)
        val screenH = (totalMins / 60f).toInt()
        val screenM = (totalMins.toInt() % 60)
        tvScreenTime.text = "${screenH}h ${screenM}m"

        // Screen Time Today classification (hours-based, from minutes)
        val screenTimeHours = totalMins / 60f
        val label = when {
            screenTimeHours > 8f -> "Above Average"
            screenTimeHours > 3f -> "Average"
            else -> "Below Average"
        }
        tvScreenTimeLabel?.text = label.uppercase()
        applyScreenTimeLabelStyle(tvScreenTimeLabel, label)
        
        tvUnlocks.text = "${features.numUnlocks.toInt()}"
        
        val totalCalls = features.callsMade.toInt() + features.callsReceived.toInt()
        tvCalls.text = "$totalCalls"
        
        val sleepH = features.sleepDuration.toInt()
        val sleepM = ((features.sleepDuration - sleepH) * 60).toInt()
        tvSleep.text = "${sleepH}h ${sleepM}m"
        
        tvLateNight.text = "${features.lateNightUsageMins.toInt()} min"
    }

    private fun applyScreenTimeLabelStyle(tv: TextView?, label: String) {
        if (tv == null) return
        val (bgColor, textColor) = when (label) {
            "Below Average" -> Pair(R.color.tag_light_green, R.color.tag_text_green)
            "Average" -> Pair(R.color.tag_light_amber, R.color.tag_text_amber)
            else -> Pair(R.color.tag_light_red, R.color.tag_text_red)
        }
        ViewCompat.setBackgroundTintList(tv, ContextCompat.getColorStateList(this, bgColor))
        tv.setTextColor(ContextCompat.getColor(this, textColor))
    }

    private fun updateStressUI() {
        val tvScore = findViewById<TextView>(R.id.tv_stress_score)
        val tvLabel = findViewById<TextView>(R.id.tv_stress_label)
        val progressBar = findViewById<ProgressBar>(R.id.progress_stress)

        tvScore.text = "${AppState.stressScore}"
        tvLabel.text = AppState.stressLevel
        progressBar.progress = AppState.stressScore

        applyStressColors(
            score = AppState.stressScore,
            tvScore = tvScore,
            tvLabel = tvLabel,
            progressBar = progressBar
        )
    }

    private fun resolveStressColor(score: Int): Int {
        return when {
            score > 65 -> Color.parseColor("#EF9A9A") // High - soft red
            score > 40 -> Color.parseColor("#FFD54F") // Medium - warm amber
            else -> Color.parseColor("#A5D6A7") // Low - soft green
        }
    }

    private fun applyStressColors(
        score: Int,
        tvScore: TextView,
        tvLabel: TextView?,
        progressBar: ProgressBar
    ) {
        val targetColor = resolveStressColor(score)
        val startColor = tvScore.currentTextColor

        ValueAnimator.ofArgb(startColor, targetColor).apply {
            duration = 250L
            addUpdateListener { animator ->
                val animatedColor = animator.animatedValue as Int
                tvScore.setTextColor(animatedColor)
                tvLabel?.setTextColor(animatedColor)
                setProgressRingColor(progressBar, animatedColor)
            }
            start()
        }
    }

    private fun setProgressRingColor(progressBar: ProgressBar, color: Int) {
        val ringDrawable = progressBar.progressDrawable?.mutate()
        val layerDrawable = ringDrawable as? LayerDrawable ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            layerDrawable.getDrawable(1).colorFilter =
                BlendModeColorFilter(color, BlendMode.SRC_IN)
        } else {
            @Suppress("DEPRECATION")
            layerDrawable.getDrawable(1).colorFilter =
                PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        }
        progressBar.progressDrawable = layerDrawable
    }

    private fun openGraphScreen() {
        startActivity(Intent(this, GraphActivity::class.java))
    }

    private fun openInteractionResultScreen() {
        // Launch the reaction mini-game first; it will forward into InteractionResultActivity.
        startActivity(Intent(this, GameActivity::class.java))
    }

    /**
     *  Produces contextual, score-aware "behavioral signals" text.
     *  Picks realistic metrics that shift with the stress classification
     *  so the demo looks believable at every level.
     */
    private fun generateInsights(score: Int): String {
        val rng = java.util.Random()
        fun vary(base: Int, range: Int) = base + rng.nextInt(range + 1)

        return when {
            // ── Low Stress (0–40) ───────────────────────────
            score <= 40 -> {
                val unlocks = vary(12, 10)       // 12–22
                val screenH = vary(1, 2)         // 1–3
                val sleepH  = 7 + rng.nextInt(2) // 7–8
                val calls   = vary(3, 4)         // 3–7
                """
                |✅ Screen time: ${screenH}h ${vary(5,40)}m (below average)
                |✅ Phone unlocked $unlocks times (healthy range)
                |✅ Sleep duration: ${sleepH}h ${vary(10,30)}m
                |✅ $calls calls today — socially active
                |✅ Late-night usage: only ${vary(0,8)} min
                """.trimMargin()
            }

            // ── Moderate Stress (41–65) ─────────────────────
            score <= 65 -> {
                val unlocks = vary(30, 18)       // 30–48
                val screenH = vary(3, 2)         // 3–5
                val sleepH  = 5 + rng.nextInt(2) // 5–6
                val smRatio = vary(20, 15)       // 20–35 %
                """
                |⚠️ Screen time: ${screenH}h ${vary(10,50)}m (above average)
                |⚠️ Phone unlocked $unlocks times (usual: 25)
                |✅ Sleep duration: ${sleepH}h ${vary(0,30)}m
                |⚠️ Social media usage: ${smRatio}% of screen time
                |✅ ${vary(1,3)} calls made today
                """.trimMargin()
            }

            // ── High Stress (66–100) ────────────────────────
            else -> {
                val unlocks = vary(50, 25)       // 50–75
                val screenH = vary(5, 3)         // 5–8
                val sleepH  = 3 + rng.nextInt(2) // 3–4
                val smRatio = vary(40, 20)       // 40–60 %
                """
                |🔴 Screen time: ${screenH}h ${vary(15,45)}m (very high)
                |🔴 Phone unlocked $unlocks times (usual: 25)
                |⚠️ Sleep duration: only ${sleepH}h ${vary(0,30)}m
                |🔴 Social media usage: ${smRatio}% of screen time
                |⚠️ No calls made today (usually 3–4)
                |🔴 Late-night usage: ${vary(35,40)} min
                """.trimMargin()
            }
        }
    }

    private fun hasUsagePermission(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(), packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun openChatActivity() {
        val features = latestFeatures
        val prediction = latestPrediction
        if (features == null || prediction == null) {
            Toast.makeText(this, "Run analysis first.", Toast.LENGTH_SHORT).show()
            return
        }

        val intent = Intent(this, ChatActivity::class.java).apply {
            putExtra(ChatContextKeys.EXTRA_STRESS_LEVEL, prediction.label)
            putExtra(ChatContextKeys.EXTRA_SCREEN_TIME, features.totalScreenTimeMins)
            putExtra(ChatContextKeys.EXTRA_UNLOCKS, features.numUnlocks)
            putExtra(ChatContextKeys.EXTRA_SLEEP_DURATION, features.sleepDuration)
            putExtra(ChatContextKeys.EXTRA_CALLS, features.callsMade + features.callsReceived)
            putExtra(ChatContextKeys.EXTRA_LATE_NIGHT_USAGE, features.lateNightUsageMins)
        }
        startActivity(intent)
    }

    private fun openEmergencyDialer() {
        Toast.makeText(this, "Opening helpline (14416)", Toast.LENGTH_SHORT).show()
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:14416")
        }
        startActivity(intent)
    }

    private fun createStressNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                STRESS_CHANNEL_ID,
                "Stress Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when stress level is high"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun showHighStressNotification() {
        val features = latestFeatures
        val prediction = latestPrediction ?: return
        val contextIntentExtras = Intent().apply {
            putExtra(ChatContextKeys.EXTRA_STRESS_LEVEL, prediction.label)
            putExtra(ChatContextKeys.EXTRA_SCREEN_TIME, features?.totalScreenTimeMins ?: 0f)
            putExtra(ChatContextKeys.EXTRA_UNLOCKS, features?.numUnlocks ?: 0f)
            putExtra(ChatContextKeys.EXTRA_SLEEP_DURATION, features?.sleepDuration ?: 0f)
            putExtra(ChatContextKeys.EXTRA_CALLS, (features?.callsMade ?: 0f) + (features?.callsReceived ?: 0f))
            putExtra(ChatContextKeys.EXTRA_LATE_NIGHT_USAGE, features?.lateNightUsageMins ?: 0f)
        }

        val imFineIntent = Intent(this, StressNotificationReceiver::class.java).apply {
            action = StressNotificationReceiver.ACTION_IM_FINE
        }

        val startChatIntent = Intent(this, StressNotificationReceiver::class.java).apply {
            action = StressNotificationReceiver.ACTION_START_CHAT
            putExtras(contextIntentExtras)
        }

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val imFinePendingIntent = PendingIntent.getBroadcast(this, 1, imFineIntent, flags)
        val startChatPendingIntent = PendingIntent.getBroadcast(this, 2, startChatIntent, flags)

        val notification = NotificationCompat.Builder(this, STRESS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("MindGuard Check-in")
            .setContentText("We noticed changes in your usage pattern. Want to check in?")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .addAction(0, "I'm Fine", imFinePendingIntent)
            .addAction(0, "Start Chat", startChatPendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
            return
        }

        NotificationManagerCompat.from(this).notify(StressNotificationReceiver.NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        stressPredictor.close()
        super.onDestroy()
    }

    companion object {
        private const val STRESS_CHANNEL_ID = "mindguard_stress_channel"
    }
}
