package com.swayway

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation3.runtime.rememberNavBackStack
import com.swayway.data.ConfigRepository
import com.swayway.data.history.RouteHistoryRepository
import com.swayway.security.SecretRepository
import com.swayway.ui.navigation.Route
import com.swayway.ui.navigation.SwayWayNavHost
import com.swayway.ui.theme.SwayWayTheme
import com.swayway.ui.viewmodel.AppViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val secretRepository = SecretRepository(this)
        val configRepository = ConfigRepository(this)
        val routeHistoryRepository = RouteHistoryRepository(this)
        val viewModel = AppViewModel(configRepository, secretRepository, routeHistoryRepository)

        setContent {
            SwayWayTheme {
                val backStack = rememberNavBackStack(Route.Dashboard)
                SwayWayNavHost(viewModel, backStack)
            }
        }
    }
}
