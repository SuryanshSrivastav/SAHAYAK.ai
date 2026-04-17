package com.hackathon.mindguard

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class StressNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_IM_FINE -> dismissNotification(context)
            ACTION_START_CHAT -> {
                dismissNotification(context)
                val chatIntent = Intent(context, ChatActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    intent.extras?.let { putExtras(it) }
                }
                context.startActivity(chatIntent)
            }
        }
    }

    private fun dismissNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID)
    }

    companion object {
        const val ACTION_IM_FINE = "com.hackathon.mindguard.ACTION_IM_FINE"
        const val ACTION_START_CHAT = "com.hackathon.mindguard.ACTION_START_CHAT"
        const val NOTIFICATION_ID = 1201
    }
}
