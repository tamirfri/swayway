package com.swayway

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.swayway.api.factory.ApiClientFactory
import com.swayway.data.ConfigRepository
import com.swayway.data.WorkerStateRepository
import com.swayway.data.history.RouteHistoryRepository
import com.swayway.data.history.createSwayWayDatabase
import com.swayway.domain.defaultShortLinkExpander
import com.swayway.location.AndroidPlaceNameResolver
import com.swayway.location.FusedLocationProviderImpl
import com.swayway.security.SecretRepository
import com.swayway.ui.viewmodel.AppViewModel
import com.swayway.worker.WorkManagerCommuteWorkScheduler

class SwayWayApplication : Application() {
    internal val graph by lazy { SwayWayGraph(this) }
}

// A boot receiver only needs configuration and scheduling; open other resources on first use.
internal class SwayWayGraph(
    application: Application,
) {
    val configRepository = ConfigRepository(application)
    val secretRepository by lazy { SecretRepository(application) }
    val routeHistoryRepository by lazy { RouteHistoryRepository(createSwayWayDatabase(application).routeSampleDao()) }
    val workerStateRepository by lazy { WorkerStateRepository(application) }
    val locationProvider by lazy { FusedLocationProviderImpl(application) }
    val commuteWorkScheduler by lazy { WorkManagerCommuteWorkScheduler(application) }
    val googleApi by lazy { ApiClientFactory.createGoogleRoutesApi() }
    val telegramApi by lazy { ApiClientFactory.createTelegramApi() }
    private val shortLinkExpander by lazy { defaultShortLinkExpander() }
    private val placeNameResolver by lazy { AndroidPlaceNameResolver(application) }

    // Keep construction explicit while Android retains and clears the activity's ViewModel.
    // https://developer.android.com/topic/libraries/architecture/viewmodel/viewmodel-factories
    val viewModelFactory: ViewModelProvider.Factory =
        viewModelFactory {
            initializer {
                AppViewModel(
                    configRepository = configRepository,
                    secretRepository = secretRepository,
                    routeHistoryRepository = routeHistoryRepository,
                    locationProvider = locationProvider,
                    commuteWorkScheduler = commuteWorkScheduler,
                    shortLinkExpander = shortLinkExpander,
                    placeNameResolver = placeNameResolver,
                    googleApi = googleApi,
                    telegramApi = telegramApi,
                )
            }
        }
}
