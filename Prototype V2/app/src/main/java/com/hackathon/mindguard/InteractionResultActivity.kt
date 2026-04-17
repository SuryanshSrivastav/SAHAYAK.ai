package com.hackathon.mindguard

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class InteractionResultActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_interaction_result)

        val tvScore = findViewById<TextView>(R.id.tv_interaction_score)
        val tvLevel = findViewById<TextView>(R.id.tv_interaction_level)
        val tvMessage = findViewById<TextView>(R.id.tv_interaction_message)

        val score = intent.getIntExtra(EXTRA_INTERACTION_SCORE, -1)
        val level = intent.getStringExtra(EXTRA_INTERACTION_LEVEL)?.trim()?.uppercase()

        if (score >= 0) {
            tvScore.text = score.toString()
        } else {
            tvScore.text = "--"
        }

        when (level) {
            LEVEL_LOW -> {
                val color = Color.parseColor("#EF5350")
                tvLevel.text = "Game Interaction Low"
                tvLevel.setTextColor(color)
                tvScore.setTextColor(color)
                tvMessage.visibility = View.VISIBLE
                tvMessage.text = "We strongly recommend chatting with SAHAYAK Assistant"
            }

            LEVEL_MODERATE -> {
                val color = Color.parseColor("#66BB6A")
                tvLevel.text = "Game Interaction Moderate"
                tvLevel.setTextColor(color)
                tvScore.setTextColor(color)
                tvMessage.visibility = View.VISIBLE
                tvMessage.text = "We suggest chatting with SAHAYAK Assistant"
            }

            LEVEL_HIGH -> {
                val color = Color.parseColor("#4CAF50")
                tvLevel.text = "Game Interaction High"
                tvLevel.setTextColor(color)
                tvScore.setTextColor(color)
                tvMessage.visibility = View.GONE
            }

            else -> {
                tvLevel.text = "Game Interaction Result"
                tvLevel.setTextColor(Color.parseColor("#385E46"))
                tvScore.setTextColor(Color.parseColor("#385E46"))
                tvMessage.visibility = View.VISIBLE
                tvMessage.text = "No interaction result received. Open this screen from the game result flow."
            }
        }
    }

    companion object {
        const val EXTRA_INTERACTION_SCORE = "extra_interaction_score"
        const val EXTRA_INTERACTION_LEVEL = "extra_interaction_level"

        const val LEVEL_LOW = "LOW"
        const val LEVEL_MODERATE = "MODERATE"
        const val LEVEL_HIGH = "HIGH"
    }
}
