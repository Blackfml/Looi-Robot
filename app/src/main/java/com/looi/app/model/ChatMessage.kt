package com.looi.app.model

data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val ts: Long = 0L
)
