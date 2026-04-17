package com.hackathon.mindguard

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.roundToInt
import kotlin.random.Random

class GameActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var countdownTimer: CountDownTimer? = null

    private lateinit var tvTimer: TextView
    private lateinit var cells: List<View>

    private var gameRunning = false
    private var gameEndAtMs = 0L

    private var activeIndex = -1
    private var tappedThisRound = false
    private var highlightStartMs = 0L

    private var correctTaps = 0
    private var missedTaps = 0
    private val reactionTimesMs = mutableListOf<Long>()

    private val tickRunnable = Runnable { tick() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)

        tvTimer = findViewById(R.id.tv_game_timer)
        cells = listOf(
            findViewById(R.id.cell_0),
            findViewById(R.id.cell_1),
            findViewById(R.id.cell_2),
            findViewById(R.id.cell_3),
            findViewById(R.id.cell_4),
            findViewById(R.id.cell_5),
            findViewById(R.id.cell_6),
            findViewById(R.id.cell_7),
            findViewById(R.id.cell_8),
        )

        cells.forEachIndexed { index, view ->
            view.setOnClickListener { onCellTapped(index) }
            view.isClickable = true
            view.isFocusable = true
        }

        startGame()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopSchedulers()
    }

    private fun startGame() {
        correctTaps = 0
        missedTaps = 0
        reactionTimesMs.clear()
        activeIndex = -1
        tappedThisRound = false

        val totalDurationMs = Random.nextLong(10_000L, 12_001L) // 10–12s
        val now = SystemClock.elapsedRealtime()
        gameEndAtMs = now + totalDurationMs
        gameRunning = true

        clearAllCells()
        startCountdown(totalDurationMs)
        tick()
    }

    private fun startCountdown(totalDurationMs: Long) {
        countdownTimer?.cancel()
        countdownTimer = object : CountDownTimer(totalDurationMs, 250L) {
            override fun onTick(millisUntilFinished: Long) {
                val secondsLeft = ((millisUntilFinished + 999) / 1000).toInt().coerceAtLeast(0)
                tvTimer.text = "Time: ${secondsLeft}s"
            }

            override fun onFinish() {
                tvTimer.text = "Time: 0s"
            }
        }.start()
    }

    private fun stopSchedulers() {
        handler.removeCallbacks(tickRunnable)
        countdownTimer?.cancel()
        countdownTimer = null
    }

    private fun tick() {
        if (!gameRunning) return

        val now = SystemClock.elapsedRealtime()
        if (now >= gameEndAtMs) {
            endGame()
            return
        }

        // If previous green box wasn't tapped before the next tick, it's a miss.
        if (activeIndex != -1 && !tappedThisRound) {
            missedTaps += 1
        }

        val prevIndex = activeIndex
        setActiveIndex(-1)

        activeIndex = pickNextIndex(exclude = prevIndex)
        tappedThisRound = false
        highlightStartMs = SystemClock.elapsedRealtime()

        setActiveIndex(activeIndex)

        val nextIntervalMs = Random.nextLong(800L, 1_201L)
        handler.removeCallbacks(tickRunnable)
        handler.postDelayed(tickRunnable, nextIntervalMs)
    }

    private fun pickNextIndex(exclude: Int): Int {
        if (cells.size <= 1) return 0
        var next = Random.nextInt(cells.size)
        if (next == exclude) {
            next = (next + 1 + Random.nextInt(cells.size - 1)) % cells.size
        }
        return next
    }

    private fun onCellTapped(index: Int) {
        if (!gameRunning) return

        if (index == activeIndex && !tappedThisRound) {
            tappedThisRound = true
            correctTaps += 1
            val rt = (SystemClock.elapsedRealtime() - highlightStartMs).coerceAtLeast(0L)
            reactionTimesMs.add(rt)

            flashHit(index)
            activeIndex = -1
        }
    }

    private fun flashHit(index: Int) {
        val hitColor = Color.parseColor("#4CAF50")
        val neutralColor = getColor(R.color.bg_grid_card)
        animateCellToColor(index, hitColor, 90L)
        handler.postDelayed({ animateCellToColor(index, neutralColor, 140L) }, 110L)
    }

    private fun setActiveIndex(index: Int) {
        val neutralColor = getColor(R.color.bg_grid_card)
        val activeColor = getColor(R.color.interaction_green)

        // Reset all cells except the one being activated (keeps transitions clean).
        cells.forEachIndexed { i, _ ->
            if (i != index) animateCellToColor(i, neutralColor, 140L)
        }
        if (index >= 0) {
            animateCellToColor(index, activeColor, 140L)
        }
    }

    private fun clearAllCells() {
        val neutralColor = getColor(R.color.bg_grid_card)
        cells.indices.forEach { i -> setCellColorImmediate(i, neutralColor) }
    }

    private fun setCellColorImmediate(index: Int, color: Int) {
        val drawable = (cells[index].background?.mutate() as? GradientDrawable) ?: return
        drawable.setColor(color)
    }

    private fun animateCellToColor(index: Int, toColor: Int, durationMs: Long) {
        val drawable = (cells[index].background?.mutate() as? GradientDrawable) ?: return
        val fromColor = drawable.color?.defaultColor ?: getColor(R.color.bg_grid_card)
        if (fromColor == toColor) return

        ValueAnimator.ofArgb(fromColor, toColor).apply {
            duration = durationMs
            addUpdateListener { animator ->
                drawable.setColor(animator.animatedValue as Int)
            }
            start()
        }
    }

    private fun endGame() {
        if (!gameRunning) return
        gameRunning = false

        stopSchedulers()

        // Count the last active cell as missed if it was never tapped.
        if (activeIndex != -1 && !tappedThisRound) {
            missedTaps += 1
        }

        clearAllCells()

        val score = computeFinalScore()
        val levelForResult = when {
            score >= 70 -> InteractionResultActivity.LEVEL_HIGH
            score >= 40 -> InteractionResultActivity.LEVEL_MODERATE
            else -> InteractionResultActivity.LEVEL_LOW
        }

        val legacyLevel = when (levelForResult) {
            InteractionResultActivity.LEVEL_MODERATE -> "MEDIUM"
            else -> levelForResult
        }

        val intent = Intent(this, InteractionResultActivity::class.java).apply {
            // Existing result activity contract
            putExtra(InteractionResultActivity.EXTRA_INTERACTION_SCORE, score)
            putExtra(InteractionResultActivity.EXTRA_INTERACTION_LEVEL, levelForResult)

            // Also provide the keys requested in the prompt (harmless extras)
            putExtra("score", score)
            putExtra("level", legacyLevel)
        }
        startActivity(intent)
        finish()
    }

    private fun computeFinalScore(): Int {
        val total = correctTaps + missedTaps
        val accuracy = if (total <= 0) 0.0 else correctTaps.toDouble() / total.toDouble()

        val avgRt = if (reactionTimesMs.isEmpty()) null else reactionTimesMs.average()
        val speedFactor = if (avgRt == null) {
            0.0
        } else {
            // 200ms feels great; 900ms feels slow. Map into [0..1].
            ((900.0 - avgRt) / 700.0).coerceIn(0.0, 1.0)
        }

        val score = (accuracy * 70.0 + speedFactor * 30.0).roundToInt()
        return score.coerceIn(0, 100)
    }
}

