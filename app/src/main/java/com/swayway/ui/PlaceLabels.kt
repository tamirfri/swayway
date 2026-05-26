package com.swayway.ui

import com.swayway.domain.Direction
import com.swayway.domain.RouteSample

internal fun Direction.routeEmojiLabel(): String =
    when (this) {
        Direction.HomeToWork -> "🏠 → 🏢"
        Direction.WorkToHome -> "🏢 → 🏠"
    }

internal fun RouteSample.routeEmojiLabel(): String = direction.routeEmojiLabel()
