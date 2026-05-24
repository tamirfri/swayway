package com.swayway.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data object Dashboard : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data object Config : Route

    @Serializable
    data object History : Route
}
