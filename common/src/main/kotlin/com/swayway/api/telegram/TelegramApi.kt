package com.swayway.api.telegram

import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Url

interface TelegramApi {
    @POST
    suspend fun getMe(
        @Url url: String,
    ): TelegramResponse<TelegramUser>

    /**
     * Retrieves the bot's recent updates (incoming messages, etc.).
     * Used during setup to discover the user's private chat ID after
     * they send `/start` to the bot. Free, no rate limit cost.
     */
    @POST
    suspend fun getUpdates(
        @Url url: String,
    ): TelegramResponse<List<Update>>

    @POST
    suspend fun sendMessage(
        @Url url: String,
        @Body request: SendMessageRequest,
    ): TelegramResponse<Message>

    @POST
    suspend fun pinChatMessage(
        @Url url: String,
        @Query("chat_id") chatId: String,
        @Query("message_id") messageId: Long,
        @Query("disable_notification") disableNotification: Boolean = false,
    ): TelegramResponse<Boolean>

    /**
     * Unpin a specific message. Used to roll the pin forward each time a new
     * loud log message lands — the chat's pinned message always reflects the
     * latest threshold-crossing event without manual cleanup.
     */
    @POST
    suspend fun unpinChatMessage(
        @Url url: String,
        @Query("chat_id") chatId: String,
        @Query("message_id") messageId: Long,
    ): TelegramResponse<Boolean>
}

fun telegramMethodUrl(
    token: String,
    method: String,
): String {
    require(token.isNotBlank()) { "Telegram bot token must not be blank" }
    require(method.matches(Regex("[A-Za-z0-9_]+"))) { "Telegram method name is invalid" }
    return "https://api.telegram.org/bot${token.trim()}/$method"
}

// Telegram bot deep links open a conversation by username:
// https://core.telegram.org/bots/features#deep-linking
fun telegramBotChatUrl(username: String): String {
    val normalized = username.trim().removePrefix("@")
    require(normalized.matches(Regex("[A-Za-z0-9_]+"))) { "Telegram bot username is invalid" }
    return "https://t.me/$normalized"
}
