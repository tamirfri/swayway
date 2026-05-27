package com.swayway.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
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
    val telegramChatOpen by viewModel.telegramChatOpen.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val currentKey = backStack.lastOrNull() ?: Route.Dashboard
    val currentStateKey = routeSaveableStateKey(currentKey)
    val stateHolder = rememberSaveableStateHolder()

    var routeHasUnsavedChanges by remember { mutableStateOf(false) }
    var pendingNavigation by remember { mutableStateOf<Route?>(null) }

    fun navigateNow(route: Route) {
        replaceTopLevelRoute(backStack, route)
    }

    fun navigateTo(route: Route) {
        if (currentKey == route) return
        if (currentKey is Route.Config && routeHasUnsavedChanges) {
            pendingNavigation = route
            return
        }
        navigateNow(route)
    }

    val openKeys = {
        navigateTo(Route.Settings)
        Unit
    }
    val openRoute = {
        navigateTo(Route.Config)
        Unit
    }

    BackHandler(enabled = currentKey is Route.Config && routeHasUnsavedChanges) {
        pendingNavigation = Route.Dashboard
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
                    navigateTo(Route.Dashboard)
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
                    navigateTo(Route.History)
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
        stateHolder.SaveableStateProvider(currentStateKey) {
            androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                when (currentKey) {
                    is Route.Dashboard -> {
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
                    }

                    is Route.Config -> {
                        ConfigScreen(
                            config = config,
                            pendingLocation = pendingLocation,
                            pasteStatus = pasteStatus,
                            testStatus = testStatus,
                            onConfigChanged = { viewModel.updateConfig(it) },
                            onUnsavedChangesChanged = { routeHasUnsavedChanges = it },
                            onDismissPendingLocation = { viewModel.dismissPendingLocation() },
                            onPasteForTarget = { text, target ->
                                viewModel.receivePastedTextFor(text, target)
                            },
                            onDismissPasteStatus = { viewModel.dismissPasteStatus() },
                            onRunDirectionTest = { direction, draftConfig ->
                                viewModel.runDirectionTest(direction, draftConfig)
                            },
                            onDismissTestStatus = { viewModel.dismissTestStatus(it) },
                        )
                    }

                    is Route.History -> {
                        HistoryScreen(
                            history = history,
                            onExportRequested = { viewModel.exportHistory(context) },
                            onDeleteRequested = viewModel::deleteHistorySamples,
                        )
                    }

                    is Route.Settings -> {
                        SettingsScreen(
                            currentSecrets = secrets,
                            telegramChatId = config.telegramChatId,
                            chatIdDiscovery = chatIdDiscovery,
                            telegramChatOpen = telegramChatOpen,
                            onTelegramChatIdChanged = {
                                viewModel.updateConfig(config.copy(telegramChatId = it))
                            },
                            onSecretsSaved = { viewModel.saveSecrets(it) },
                            onDiscoverChatId = { viewModel.discoverChatId() },
                            onOpenTelegramChat = { viewModel.openTelegramChat(context) },
                        )
                    }

                    else -> {
                        throw IllegalStateException("Unknown key")
                    }
                }
            }
        }
    }

    pendingNavigation?.let { route ->
        AlertDialog(
            onDismissRequest = { pendingNavigation = null },
            title = { Text("Discard route changes?") },
            text = { Text("Unsaved route settings will be lost.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        routeHasUnsavedChanges = false
                        pendingNavigation = null
                        navigateNow(route)
                    },
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingNavigation = null }) {
                    Text("Stay")
                }
            },
        )
    }
}

internal fun replaceTopLevelRoute(
    backStack: MutableList<NavKey>,
    route: Route,
) {
    while (backStack.size > 1) {
        backStack.removeAt(backStack.lastIndex)
    }

    if (backStack.isEmpty()) {
        backStack.add(route)
    } else {
        backStack[0] = route
    }
}

internal fun routeSaveableStateKey(key: NavKey): String =
    when (key) {
        is Route.Dashboard -> "dashboard"
        is Route.Config -> "route"
        is Route.History -> "history"
        is Route.Settings -> "keys"
        else -> error("Unknown key")
    }
