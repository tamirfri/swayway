package com.swayway.api

import com.swayway.api.telegram.Chat
import com.swayway.api.telegram.Message
import com.swayway.api.telegram.TelegramResponse
import com.swayway.api.telegram.Update
import com.swayway.api.telegram.firstPrivateChatId
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TelegramUpdatesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun firstPrivateChatIdReturnsTheNewestPrivateChatId() {
        // Telegram returns updates oldest-first; firstPrivateChatId reverses
        // and picks the newest private-chat update. Two private chats here —
        // the newer one (update_id 2002) wins.
        val updates =
            listOf(
                Update(update_id = 2001, message = privateMessage(chatId = 111)),
                Update(update_id = 2002, message = privateMessage(chatId = 222)),
            )
        assertEquals("222", updates.firstPrivateChatId())
    }

    @Test
    fun firstPrivateChatIdSkipsNonPrivateChats() {
        // Group chats and channels are out of scope for v1; only private wins.
        val updates =
            listOf(
                Update(update_id = 1, message = messageWithChatType(chatId = 111, type = "group")),
                Update(update_id = 2, message = messageWithChatType(chatId = 222, type = "supergroup")),
                Update(update_id = 3, message = privateMessage(chatId = 333)),
                Update(update_id = 4, message = messageWithChatType(chatId = 444, type = "channel")),
            )
        assertEquals("333", updates.firstPrivateChatId())
    }

    @Test
    fun firstPrivateChatIdReturnsNullWhenNoPrivateChats() {
        val updates =
            listOf(
                Update(update_id = 1, message = messageWithChatType(chatId = 111, type = "group")),
            )
        assertNull(updates.firstPrivateChatId())
    }

    @Test
    fun firstPrivateChatIdReturnsNullWhenEmpty() {
        assertNull(emptyList<Update>().firstPrivateChatId())
    }

    @Test
    fun firstPrivateChatIdSkipsUpdatesWithoutMessages() {
        // Some Update kinds (callback queries, edited messages, channel posts)
        // arrive without a top-level `message` field. Our subset just nulls
        // them out via @Serializable defaults; firstPrivateChatId must skip.
        val updates = listOf(Update(update_id = 1, message = null))
        assertNull(updates.firstPrivateChatId())
    }

    @Test
    fun parsesRealisticGetUpdatesResponse() {
        // A representative slice of what Telegram's /getUpdates returns
        // after the user sends /start. Pinning that we tolerate the extra
        // fields Telegram adds (date, from, entities, ...) without failing.
        val payload =
            """
            {
              "ok": true,
              "result": [
                {
                  "update_id": 909123456,
                  "message": {
                    "message_id": 1,
                    "from": {"id": 99, "is_bot": false, "first_name": "Tamir"},
                    "chat": {"id": 99, "type": "private", "first_name": "Tamir"},
                    "date": 1760000000,
                    "text": "/start",
                    "entities": [{"offset": 0, "length": 6, "type": "bot_command"}]
                  }
                }
              ]
            }
            """.trimIndent()

        val response = json.decodeFromString<TelegramResponse<List<Update>>>(payload)
        assertEquals("99", response.result?.firstPrivateChatId())
    }

    private fun privateMessage(chatId: Long): Message = messageWithChatType(chatId = chatId, type = "private")

    private fun messageWithChatType(
        chatId: Long,
        type: String,
    ): Message =
        Message(
            message_id = chatId,
            text = "/start",
            chat = Chat(id = chatId, type = type),
        )
}
