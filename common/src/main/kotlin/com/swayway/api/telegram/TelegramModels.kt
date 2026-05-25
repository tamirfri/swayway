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
    val chat: Chat? = null,
)

/**
 * Subset of Telegram's Chat object — we only need the id and type to
 * filter for private chats during chat-ID discovery. `type` is one of
 * "private", "group", "supergroup", "channel".
 */
@Serializable
data class Chat(
    val id: Long,
    val type: String,
)

@Serializable
data class Update(
    val update_id: Long,
    val message: Message? = null,
)

/**
 * Pure: pick the most likely private chat ID from a getUpdates response.
 * Strategy: scan updates newest-first (Telegram returns oldest-first, so
 * reverse), take the first message whose chat is "private". Returns null
 * if there are no private-chat updates — the user hasn't sent /start
 * yet, or the bot's update queue was already consumed by another poll.
 */
fun List<Update>.firstPrivateChatId(): String? =
    asReversed()
        .asSequence()
        .mapNotNull { it.message?.chat }
        .firstOrNull { it.type == "private" }
        ?.id
        ?.toString()
