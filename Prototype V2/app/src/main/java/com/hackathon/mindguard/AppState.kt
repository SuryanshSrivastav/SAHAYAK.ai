package com.hackathon.mindguard

object AppState {
    @Volatile
    var stressScore: Int = 30

    @Volatile
    var stressLevel: String = "LOW"
    val stressHistory: MutableList<Int> = mutableListOf()

    @Synchronized
    fun updateFromScore(score: Int) {
        val clampedScore = score.coerceIn(0, 100)
        stressScore = clampedScore
        stressLevel = computeStressLevel(clampedScore)
    }

    @Synchronized
    fun addStressHistoryPoint(score: Int) {
        stressHistory.add(score.coerceIn(0, 100))
    }

    private fun computeStressLevel(score: Int): String {
        return if (score >= 66) {
            "HIGH"
        } else if (score >= 41) {
            "MEDIUM"
        } else {
            "LOW"
        }
    }
}
