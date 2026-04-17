package com.hackathon.mindguard

object ChatManager {
    private const val MAX_HISTORY_ITEMS = 8
    val chatHistory = mutableListOf<Message>()

    @Synchronized
    fun addMessage(role: String, content: String) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        chatHistory.add(Message(role = role, content = trimmed))
        trimHistory()
    }

    @Synchronized
    fun getRecentHistory(): List<Message> = chatHistory.toList()

    @Synchronized
    private fun trimHistory() {
        while (chatHistory.size > MAX_HISTORY_ITEMS) {
            chatHistory.removeAt(0)
        }
    }
}
