package com.swayway.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.swayway.domain.Secrets
import com.swayway.domain.trimToNull

@Composable
fun SettingsScreen(
    currentSecrets: Secrets,
    telegramChatId: String?,
    onTelegramChatIdChanged: (String?) -> Unit,
    onSecretsSaved: (Secrets) -> Unit,
) {
    var savedSecrets by remember(currentSecrets) {
        mutableStateOf(currentSecrets.normalized())
    }
    var googleKey by remember(currentSecrets) {
        mutableStateOf(savedSecrets.googleRoutesApiKey.orEmpty())
    }
    var telegramToken by remember(currentSecrets) {
        mutableStateOf(savedSecrets.telegramBotToken.orEmpty())
    }
    val pendingSecrets =
        Secrets(
            googleRoutesApiKey = googleKey.trimToNull(),
            telegramBotToken = telegramToken.trimToNull(),
        )
    val hasUnsavedChanges = pendingSecrets != savedSecrets

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
    ) {
        Text(
            text = "Keys",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Your Google Routes key and Telegram bot token stay on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = googleKey,
            onValueChange = { googleKey = it },
            label = { Text("Google Routes API Key") },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag("google-routes-key-field"),
            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = telegramToken,
            onValueChange = { telegramToken = it },
            label = { Text("Telegram Bot Token") },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag("telegram-bot-token-field"),
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = telegramChatId.orEmpty(),
            onValueChange = { onTelegramChatIdChanged(it.trimToNull()) },
            label = { Text("Telegram Chat ID") },
            supportingText = { Text("Send /start to your bot, then paste the private chat ID.") },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag("telegram-chat-id-field"),
            leadingIcon = { Icon(Icons.Rounded.Notifications, contentDescription = null) },
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                onSecretsSaved(pendingSecrets)
                savedSecrets = pendingSecrets
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = hasUnsavedChanges,
        ) {
            Icon(Icons.Rounded.Save, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Save Keys")
        }
    }
}

private fun Secrets.normalized(): Secrets =
    Secrets(
        googleRoutesApiKey = googleRoutesApiKey?.trimToNull(),
        telegramBotToken = telegramBotToken?.trimToNull(),
    )

@Preview(showBackground = true)
@Composable
fun SettingsPreview() {
    MaterialTheme {
        SettingsScreen(
            currentSecrets = Secrets("key", "token"),
            telegramChatId = "123456789",
            onTelegramChatIdChanged = {},
            onSecretsSaved = {},
        )
    }
}
