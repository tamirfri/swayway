package com.swayway.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface Route : NavKey {
    /** Stable key for `SaveableStateHolder` — must remain consistent across
     *  process death so list scroll positions and form drafts restore. */
    val saveableStateKey: String

    @Serializable
    data object Dashboard : Route {
        override val saveableStateKey: String get() = "dashboard"
    }

    @Serializable
    data object Settings : Route {
        override val saveableStateKey: String get() = "keys"
    }

    @Serializable
    data object Config : Route {
        override val saveableStateKey: String get() = "route"
    }

    @Serializable
    data object History : Route {
        override val saveableStateKey: String get() = "history"
    }
}
