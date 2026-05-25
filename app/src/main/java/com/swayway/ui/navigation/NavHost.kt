package com.swayway.ui.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.swayway.ui.screens.ConfigScreen
import com.swayway.ui.screens.DashboardScreen
import com.swayway.ui.screens.HistoryScreen
import com.swayway.ui.screens.SettingsScreen
import com.swayway.ui.viewmodel.AppViewModel

@Composable
fun SwayWayNavHost(
    viewModel: AppViewModel,
    backStack: NavBackStack<NavKey>,
) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val secrets by viewModel.secrets.collectAsStateWithLifecycle()
    val pendingLocation by viewModel.pendingLocation.collectAsStateWithLifecycle()
    val pasteStatus by viewModel.pasteStatus.collectAsStateWithLifecycle()
    val testStatus by viewModel.testStatus.collectAsStateWithLifecycle()
    val chatIdDiscovery by viewModel.chatIdDiscovery.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val currentKey = backStack.lastOrNull() ?: Route.Dashboard
    val openKeys = {
        backStack.clear()
        backStack.add(Route.Settings)
        Unit
    }
    val openRoute = {
        backStack.clear()
        backStack.add(Route.Config)
        Unit
    }

    // When a share lands while the user is on Dashboard / History / Settings,
    // hop to Config so the confirmation card is visible. Triggered only when
    // pending becomes non-null — accepting/dismissing won't re-navigate.
    LaunchedEffect(pendingLocation) {
        if (pendingLocation != null && currentKey !is Route.Config) {
            openRoute()
        }
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            item(
                selected = currentKey is Route.Dashboard,
                onClick = {
                    backStack.clear()
                    backStack.add(Route.Dashboard)
                },
                icon = { Icon(Icons.Rounded.Dashboard, contentDescription = null) },
                label = { Text("Dashboard") },
            )
            item(
                selected = currentKey is Route.Config,
                onClick = openRoute,
                icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                label = { Text("Route") },
            )
            item(
                selected = currentKey is Route.History,
                onClick = {
                    backStack.clear()
                    backStack.add(Route.History)
                },
                icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                label = { Text("History") },
            )
            item(
                selected = currentKey is Route.Settings,
                onClick = openKeys,
                icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                label = { Text("Keys") },
            )
        },
    ) {
        NavDisplay(
            backStack = backStack,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { noScreenTransition() },
            popTransitionSpec = { noScreenTransition() },
            predictivePopTransitionSpec = { noScreenTransition() },
            entryProvider = { key ->
                when (key) {
                    is Route.Dashboard -> {
                        androidx.navigation3.runtime.NavEntry(
                            key = key,
                            content = {
                                DashboardScreen(
                                    config = config,
                                    secrets = secrets,
                                    history = history,
                                    onMonitoringToggled = {
                                        viewModel.updateConfig(
                                            config.copy(
                                                isMonitoringEnabled = it,
                                            ),
                                        )
                                    },
                                    onOpenKeys = openKeys,
                                    onOpenRoute = openRoute,
                                )
                            },
                        )
                    }

                    is Route.Config -> {
                        androidx.navigation3.runtime.NavEntry(
                            key = key,
                            content = {
                                ConfigScreen(
                                    config = config,
                                    pendingLocation = pendingLocation,
                                    pasteStatus = pasteStatus,
                                    testStatus = testStatus,
                                    onConfigChanged = { viewModel.updateConfig(it) },
                                    onApplyPendingLocationTo = { viewModel.applyPendingLocationTo(it) },
                                    onDismissPendingLocation = { viewModel.dismissPendingLocation() },
                                    onPasteForTarget = { text, target ->
                                        viewModel.receivePastedTextFor(text, target)
                                    },
                                    onDismissPasteStatus = { viewModel.dismissPasteStatus(it) },
                                    onRunDirectionTest = { viewModel.runDirectionTest(it) },
                                    onDismissTestStatus = { viewModel.dismissTestStatus(it) },
                                )
                            },
                        )
                    }

                    is Route.History -> {
                        androidx.navigation3.runtime.NavEntry(
                            key = key,
                            content = {
                                HistoryScreen(
                                    history = history,
                                    onExportRequested = { viewModel.exportHistory(context) },
                                )
                            },
                        )
                    }

                    is Route.Settings -> {
                        androidx.navigation3.runtime.NavEntry(
                            key = key,
                            content = {
                                SettingsScreen(
                                    currentSecrets = secrets,
                                    telegramChatId = config.telegramChatId,
                                    chatIdDiscovery = chatIdDiscovery,
                                    onTelegramChatIdChanged = {
                                        viewModel.updateConfig(config.copy(telegramChatId = it))
                                    },
                                    onSecretsSaved = { viewModel.saveSecrets(it) },
                                    onDiscoverChatId = { viewModel.discoverChatId() },
                                )
                            },
                        )
                    }

                    else -> {
                        throw IllegalStateException("Unknown key")
                    }
                }
            },
        )
    }
}

private fun noScreenTransition(): ContentTransform =
    ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit = ExitTransition.None,
    )
