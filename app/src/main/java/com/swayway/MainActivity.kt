package com.swayway

import android.content.Intent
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
    private lateinit var viewModel: AppViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val secretRepository = SecretRepository(this)
        val configRepository = ConfigRepository(this)
        val routeHistoryRepository = RouteHistoryRepository(this)
        viewModel = AppViewModel(configRepository, secretRepository, routeHistoryRepository)

        // Handle a share that launched a fresh process (cold start path).
        handleShareIntent(intent)

        setContent {
            SwayWayTheme {
                val backStack = rememberNavBackStack(Route.Dashboard)
                SwayWayNavHost(viewModel, backStack)
            }
        }
    }

    /**
     * launchMode="singleTop" routes a share into an already-running SwayWay
     * here instead of stacking a new activity. The new intent doesn't replace
     * `getIntent()` automatically — callers should consume it from the
     * parameter, not the property.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        if (intent.type != "text/plain") return
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        viewModel.receiveSharedText(shared)
    }
}
