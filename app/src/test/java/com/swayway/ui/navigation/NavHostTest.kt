package com.swayway.ui.navigation

import androidx.navigation3.runtime.NavKey
import org.junit.jupiter.api.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class NavHostTest {
    @Test
    fun replaceTopLevelRouteDoesNotPublishAnEmptyBackStack() {
        val backStack = RecordingBackStack(listOf(Route.Dashboard, Route.Config, Route.History))

        replaceTopLevelRoute(backStack, Route.Settings)

        assertFalse(
            backStack.snapshots.any { it.isEmpty() },
            "Top-level navigation must not show NavDisplay an empty stack.",
        )
        assertEquals(listOf(Route.Settings), backStack.toList())
    }

    @Test
    fun replaceTopLevelRouteRepairsAnEmptyBackStack() {
        val backStack = RecordingBackStack(emptyList())

        replaceTopLevelRoute(backStack, Route.History)

        assertEquals(listOf(Route.History), backStack.toList())
    }

    @Test
    fun routeSaveableStateKeyReturnsBundleSafeStrings() {
        val keys =
            listOf(
                Route.Dashboard,
                Route.Config,
                Route.History,
                Route.Settings,
            ).map(::routeSaveableStateKey)

        assertEquals(keys.distinct(), keys)
        keys.forEach { key ->
            assertContains(listOf("dashboard", "route", "history", "keys"), key)
        }
    }
}

private class RecordingBackStack(
    initial: List<NavKey>,
) : AbstractMutableList<NavKey>() {
    private val entries = initial.toMutableList()
    val snapshots = mutableListOf<List<NavKey>>()

    override val size: Int
        get() = entries.size

    override fun get(index: Int): NavKey = entries[index]

    override fun add(
        index: Int,
        element: NavKey,
    ) {
        entries.add(index, element)
        record()
    }

    override fun removeAt(index: Int): NavKey {
        val removed = entries.removeAt(index)
        record()
        return removed
    }

    override fun set(
        index: Int,
        element: NavKey,
    ): NavKey {
        val previous = entries.set(index, element)
        record()
        return previous
    }

    private fun record() {
        snapshots += entries.toList()
    }
}
