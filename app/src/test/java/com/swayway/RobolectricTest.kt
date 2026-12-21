package com.swayway

import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.junit.jupiter.RobolectricExtension

@Target(AnnotationTarget.CLASS)
@ExtendWith(RobolectricExtension::class)
internal annotation class RobolectricTest
