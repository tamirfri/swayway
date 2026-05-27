package com.swayway.ui

import com.swayway.domain.Direction
import com.swayway.domain.RouteSample
import com.swayway.domain.spacedRouteEmojiLabel

internal fun Direction.routeEmojiLabel(): String = spacedRouteEmojiLabel()

internal fun RouteSample.routeEmojiLabel(): String = direction.routeEmojiLabel()
