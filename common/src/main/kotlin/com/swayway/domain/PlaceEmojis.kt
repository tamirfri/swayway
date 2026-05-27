package com.swayway.domain

const val HOME_EMOJI = "🏡"
const val WORK_EMOJI = "🏢"

fun Direction.compactRouteEmojiLabel(): String =
    when (this) {
        Direction.HomeToWork -> "$HOME_EMOJI→$WORK_EMOJI"
        Direction.WorkToHome -> "$WORK_EMOJI→$HOME_EMOJI"
    }

fun Direction.spacedRouteEmojiLabel(): String =
    when (this) {
        Direction.HomeToWork -> "$HOME_EMOJI → $WORK_EMOJI"
        Direction.WorkToHome -> "$WORK_EMOJI → $HOME_EMOJI"
    }
