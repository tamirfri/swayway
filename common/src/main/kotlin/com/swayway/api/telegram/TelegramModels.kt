package com.swayway.api.telegram

import kotlinx.serialization.Serializable

@Serializable
data class SendMessageRequest(
    val chat_id: String,
    val text: String,
    val disable_notification: Boolean = false,
)

@Serializable
data class TelegramResponse<T>(
    val ok: Boolean,
    val result: T? = null,
    val description: String? = null,
)

@Serializable
data class TelegramUser(
    val id: Long,
    val is_bot: Boolean,
    val first_name: String,
    val username: String? = null,
)

@Serializable
data class Message(
    val message_id: Long,
    val text: String? = null,
)
