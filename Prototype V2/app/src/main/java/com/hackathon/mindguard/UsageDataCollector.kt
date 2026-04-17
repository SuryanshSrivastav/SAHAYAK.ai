package com.hackathon.mindguard

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.CallLog
import android.provider.Telephony
import java.util.Calendar

class UsageDataCollector(private val context: Context) {

    data class DailyFeatures(
        val totalScreenTimeMins: Float,
        val numUnlocks: Float,
        val avgSessionDuration: Float,
        val lateNightUsageMins: Float,
        val socialMediaRatio: Float,
        val productivityRatio: Float,
        val entertainmentRatio: Float,
        val callsMade: Float,
        val callsReceived: Float,
        val smsSent: Float,
        val sleepDuration: Float,
        val sleepStartHour: Float,
        val sleepConsistency: Float,
        val avgTypingSpeedCpm: Float,
        val pauseRatio: Float
    ) {
        fun toFloatArray() = floatArrayOf(
            totalScreenTimeMins,
            numUnlocks,
            avgSessionDuration,
            lateNightUsageMins,
            socialMediaRatio,
            productivityRatio,
            entertainmentRatio,
            callsMade,
            callsReceived,
            smsSent,
            sleepDuration,
            sleepStartHour,
            sleepConsistency,
            avgTypingSpeedCpm,
            pauseRatio
        )
    }

    private val SOCIAL_APPS = setOf(
        "com.instagram.android",
        "com.twitter.android",
        "com.facebook.katana",
        "com.snapchat.android",
        "com.zhiliaoapp.musically",
        "com.reddit.frontpage",
        "com.whatsapp",
        "org.telegram.messenger",
        "com.facebook.orca"
    )

    private val PRODUCTIVITY_APPS = setOf(
        "com.google.android.gm",
        "com.microsoft.office.word",
        "com.microsoft.office.excel",
        "com.notion",
        "com.todoist",
        "com.google.android.calendar",
        "com.google.android.apps.docs",
        "com.slack"
    )

    fun collectTodayFeatures(): DailyFeatures {
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

        val calendar = Calendar.getInstance()
        val endTime = calendar.timeInMillis
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startTime = calendar.timeInMillis

        val events = usageStatsManager.queryEvents(startTime, endTime)
        val event = UsageEvents.Event()

        var totalScreenTime = 0L
        var numUnlocks = 0
        var sessionStart = 0L
        val sessions = mutableListOf<Long>()
        var lateNightTime = 0L
        val appUsageTime = mutableMapOf<String, Long>()
        val appStartTime = mutableMapOf<String, Long>()

        // Track gaps (no screen usage) to estimate sleep
        var lastScreenOff = 0L
        var longestGap = 0L
        var longestGapStart = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue

            when (event.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE -> {
                    numUnlocks++
                    sessionStart = event.timeStamp
                    // Track gaps between screen-off and screen-on for sleep estimation
                    if (lastScreenOff > 0) {
                        val gap = event.timeStamp - lastScreenOff
                        if (gap > longestGap) {
                            longestGap = gap
                            longestGapStart = lastScreenOff
                        }
                    }
                }

                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    lastScreenOff = event.timeStamp
                    if (sessionStart > 0) {
                        val duration = event.timeStamp - sessionStart
                        totalScreenTime += duration
                        sessions.add(duration)

                        val hour = Calendar.getInstance().apply {
                            timeInMillis = sessionStart
                        }.get(Calendar.HOUR_OF_DAY)

                        if (hour >= 23 || hour < 4) {
                            lateNightTime += duration
                        }

                        sessionStart = 0L
                    }
                }

                @Suppress("DEPRECATION")
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    appStartTime[pkg] = event.timeStamp
                }

                @Suppress("DEPRECATION")
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    val start = appStartTime[pkg] ?: continue
                    val duration = event.timeStamp - start
                    appUsageTime[pkg] = (appUsageTime[pkg] ?: 0L) + duration
                    appStartTime.remove(pkg)
                }
            }
        }

        val totalMs = appUsageTime.values.sum().toFloat()
        val socialMs = appUsageTime.filterKeys { it in SOCIAL_APPS }.values.sum().toFloat()
        val productivityMs = appUsageTime.filterKeys { it in PRODUCTIVITY_APPS }.values.sum().toFloat()

        // --- Sleep estimation from longest gap in device usage ---
        val sleepDurationHours = longestGap / 3600000f  // ms to hours
        val sleepStartHour = if (longestGapStart > 0) {
            Calendar.getInstance().apply { timeInMillis = longestGapStart }
                .get(Calendar.HOUR_OF_DAY).toFloat() +
            Calendar.getInstance().apply { timeInMillis = longestGapStart }
                .get(Calendar.MINUTE).toFloat() / 60f
        } else {
            0f  // no data available
        }
        // Consistency: compare today's sleep start to "ideal" 23:00
        // 1.0 = exactly on schedule, 0.0 = 6+ hours off
        val sleepConsistency = if (sleepStartHour > 0f) {
            val diff = kotlin.math.abs(sleepStartHour - 23f)
            (1f - (diff / 6f)).coerceIn(0f, 1f)
        } else {
            0f
        }

        // --- Typing / pause estimation from session patterns ---
        // Use session count and duration variance as proxy for typing rhythm
        val avgSessionMs = if (sessions.isNotEmpty()) sessions.average().toFloat() else 0f
        val avgTypingSpeedCpm = if (sessions.size >= 3) {
            // More short sessions → higher "typing speed" proxy
            val shortSessions = sessions.count { it < 30000 }  // < 30s
            (shortSessions.toFloat() / sessions.size * 80f).coerceIn(10f, 120f)
        } else {
            0f
        }
        // Pause ratio: fraction of time with screen OFF vs total elapsed time
        val elapsedMs = (endTime - startTime).toFloat()
        val pauseRatio = if (elapsedMs > 0f) {
            (1f - totalScreenTime / elapsedMs).coerceIn(0f, 1f)
        } else {
            0f
        }

        return DailyFeatures(
            totalScreenTimeMins = totalScreenTime / 60000f,
            numUnlocks = numUnlocks.toFloat(),
            avgSessionDuration = avgSessionMs / 60000f,
            lateNightUsageMins = lateNightTime / 60000f,
            socialMediaRatio = if (totalMs > 0) socialMs / totalMs else 0f,
            productivityRatio = if (totalMs > 0) productivityMs / totalMs else 0f,
            entertainmentRatio = if (totalMs > 0)
                (totalMs - socialMs - productivityMs) / totalMs else 0f,
            callsMade = getCallCount(CallLog.Calls.OUTGOING_TYPE),
            callsReceived = getCallCount(CallLog.Calls.INCOMING_TYPE),
            smsSent = getSmsCount(),
            sleepDuration = sleepDurationHours,
            sleepStartHour = sleepStartHour,
            sleepConsistency = sleepConsistency,
            avgTypingSpeedCpm = avgTypingSpeedCpm,
            pauseRatio = pauseRatio
        )
    }

    /**
     * Queries the device call log for today's calls of the given type.
     * Returns 0f if permission is not granted (no fake fallback).
     */
    private fun getCallCount(callType: Int): Float {
        return try {
            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val cursor: Cursor? = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.TYPE, CallLog.Calls.DATE),
                "${CallLog.Calls.DATE} >= ? AND ${CallLog.Calls.TYPE} = ?",
                arrayOf(todayStart.toString(), callType.toString()),
                null
            )

            val count = cursor?.count ?: 0
            cursor?.close()
            count.toFloat()
        } catch (_: Exception) {
            0f  // Permission denied or unavailable — return 0, not a fake number
        }
    }

    /**
     * Queries the SMS content provider for today's sent messages.
     * Returns 0f if permission is not granted.
     */
    private fun getSmsCount(): Float {
        return try {
            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val cursor: Cursor? = context.contentResolver.query(
                Telephony.Sms.Sent.CONTENT_URI,
                arrayOf(Telephony.Sms._ID),
                "${Telephony.Sms.DATE} >= ?",
                arrayOf(todayStart.toString()),
                null
            )

            val count = cursor?.count ?: 0
            cursor?.close()
            count.toFloat()
        } catch (_: Exception) {
            0f
        }
    }

    // ─────────────────────────────────────────────
    //  DEMO MODE: synthetic but realistic features
    // ─────────────────────────────────────────────

    private val random = java.util.Random()

    /** Gaussian noise centred at [mean] with standard deviation [sd], clamped to [min]..[max]. */
    private fun gauss(mean: Float, sd: Float, min: Float = 0f, max: Float = Float.MAX_VALUE): Float =
        (mean + random.nextGaussian().toFloat() * sd).coerceIn(min, max)

    /**
     *  Generates a plausible DailyFeatures vector that varies naturally on every call.
     *  Three behavioural profiles are randomly weighted so the model sees genuinely
     *  different input distributions, producing different stress classifications.
     */
    fun generateDemoFeatures(): DailyFeatures {
        // Pick a random behavioural "archetype" to shift the distribution
        val archetype = random.nextFloat()  // 0..1

        return when {
            // ── Calm / healthy day (≈33 %) ──────────────────
            archetype < 0.33f -> DailyFeatures(
                totalScreenTimeMins   = gauss(90f,  25f, 20f, 200f),
                numUnlocks            = gauss(18f,   5f, 5f,  40f),
                avgSessionDuration    = gauss(4f,    1.5f, 1f, 12f),
                lateNightUsageMins    = gauss(5f,    4f,  0f, 30f),
                socialMediaRatio      = gauss(0.10f, 0.05f, 0f, 0.4f),
                productivityRatio     = gauss(0.45f, 0.10f, 0.1f, 0.8f),
                entertainmentRatio    = gauss(0.35f, 0.10f, 0.05f, 0.7f),
                callsMade             = gauss(4f,    2f, 0f, 12f),
                callsReceived         = gauss(3f,    2f, 0f, 10f),
                smsSent               = gauss(8f,    4f, 0f, 25f),
                sleepDuration         = gauss(7.5f,  0.5f, 5f, 10f),
                sleepStartHour        = gauss(22.5f, 0.5f, 21f, 24f),
                sleepConsistency      = gauss(0.85f, 0.08f, 0.4f, 1f),
                avgTypingSpeedCpm     = gauss(52f,   8f, 20f, 90f),
                pauseRatio            = gauss(0.60f, 0.08f, 0.3f, 0.9f)
            )

            // ── Mixed / average day (≈34 %) ─────────────────
            archetype < 0.67f -> DailyFeatures(
                totalScreenTimeMins   = gauss(200f,  40f, 60f, 360f),
                numUnlocks            = gauss(38f,   8f, 15f, 70f),
                avgSessionDuration    = gauss(5.5f,  2f, 1f, 15f),
                lateNightUsageMins    = gauss(25f,  10f, 0f, 70f),
                socialMediaRatio      = gauss(0.30f, 0.08f, 0.05f, 0.6f),
                productivityRatio     = gauss(0.25f, 0.08f, 0.05f, 0.5f),
                entertainmentRatio    = gauss(0.40f, 0.10f, 0.1f, 0.7f),
                callsMade             = gauss(2f,    1.5f, 0f, 8f),
                callsReceived         = gauss(2f,    1.5f, 0f, 8f),
                smsSent               = gauss(12f,   5f, 0f, 35f),
                sleepDuration         = gauss(6f,    0.8f, 3.5f, 9f),
                sleepStartHour        = gauss(23.5f, 1f, 21f, 26f),
                sleepConsistency      = gauss(0.55f, 0.12f, 0.2f, 1f),
                avgTypingSpeedCpm     = gauss(45f,  10f, 15f, 85f),
                pauseRatio            = gauss(0.45f, 0.10f, 0.15f, 0.85f)
            )

            // ── Stressed / unhealthy day (≈33 %) ────────────
            else -> DailyFeatures(
                totalScreenTimeMins   = gauss(330f,  50f, 150f, 500f),
                numUnlocks            = gauss(62f,  12f, 30f, 110f),
                avgSessionDuration    = gauss(3f,    1.2f, 0.5f, 8f),
                lateNightUsageMins    = gauss(55f,  15f, 10f, 120f),
                socialMediaRatio      = gauss(0.50f, 0.10f, 0.15f, 0.8f),
                productivityRatio     = gauss(0.10f, 0.06f, 0f, 0.35f),
                entertainmentRatio    = gauss(0.35f, 0.10f, 0.05f, 0.6f),
                callsMade             = gauss(1f,    1f, 0f, 5f),
                callsReceived         = gauss(1f,    1f, 0f, 5f),
                smsSent               = gauss(5f,    3f, 0f, 15f),
                sleepDuration         = gauss(4.5f,  1f, 2f, 7f),
                sleepStartHour        = gauss(1.5f,  1f, 0f, 4f),
                sleepConsistency      = gauss(0.30f, 0.10f, 0.05f, 0.7f),
                avgTypingSpeedCpm     = gauss(68f,  12f, 30f, 110f),
                pauseRatio            = gauss(0.25f, 0.08f, 0.05f, 0.6f)
            )
        }
    }
}
