package com.swayway

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation3.runtime.rememberNavBackStack
import com.swayway.data.ConfigRepository
import com.swayway.data.history.RouteHistoryRepository
import com.swayway.location.AndroidPlaceNameResolver
import com.swayway.location.FusedLocationProviderImpl
import com.swayway.permissions.LocationPermissions
import com.swayway.security.SecretRepository
import com.swayway.ui.navigation.Route
import com.swayway.ui.navigation.SwayWayNavHost
import com.swayway.ui.screens.CrashReportScreen
import com.swayway.ui.theme.SwayWayTheme
import com.swayway.ui.viewmodel.AppViewModel
import com.swayway.worker.WorkManagerCommuteWorkScheduler

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: AppViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReporter.install(this)
        enableEdgeToEdge()

        CrashReporter.get(this)?.let { crashReport ->
            setContent {
                SwayWayTheme {
                    CrashReportScreen(
                        report = crashReport,
                        onDismiss = {
                            CrashReporter.clear(this@MainActivity)
                            recreate()
                        },
                    )
                }
            }
            return
        }

        val secretRepository = SecretRepository(this)
        val configRepository = ConfigRepository(this)
        val routeHistoryRepository = RouteHistoryRepository(this)
        val locationProvider = FusedLocationProviderImpl(this)
        val placeNameResolver = AndroidPlaceNameResolver(this)
        viewModel =
            AppViewModel(
                configRepository = configRepository,
                secretRepository = secretRepository,
                routeHistoryRepository = routeHistoryRepository,
                locationProvider = locationProvider,
                commuteWorkScheduler = WorkManagerCommuteWorkScheduler(this),
                placeNameResolver = placeNameResolver,
            )

        // Handle a share that launched a fresh process (cold start path).
        handleShareIntent(intent)

        setContent {
            SwayWayTheme {
                // Compose-side one-shot permission request. Worker (and the
                // manual test path) need ACCESS_FINE_LOCATION to gate route
                // checks on whether the device is near the configured origin.
                // If denied, location-unavailable is treated as "skip the
                // Routes call" — the app stays functional, just doesn't fire
                // while away.
                val permissionLauncher =
                    rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.RequestMultiplePermissions(),
                        onResult = { /* observed via PackageManager.checkSelfPermission */ },
                    )
                LaunchedEffect(Unit) {
                    if (!LocationPermissions.isPreciseForegroundGranted(this@MainActivity)) {
                        permissionLauncher.launch(LocationPermissions.foregroundRequest())
                    }
                }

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
