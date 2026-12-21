package com.swayway

import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.testing.WorkManagerTestInitHelper
import com.swayway.permissions.LocationPermissions
import com.swayway.ui.viewmodel.AppViewModel
import kotlinx.coroutines.Job
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RobolectricTest
class MainActivityTest {
    private val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

    @AfterEach
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    @Test
    fun viewModelSurvivesRecreationAndIsClearedWhenActivityFinishes() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        for (permission in LocationPermissions.foregroundRequest()) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
        lateinit var firstActivity: MainActivity
        lateinit var original: AppViewModel
        lateinit var scopeJob: Job

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                firstActivity = activity
                original = activity.viewModel
                scopeJob = original.viewModelScope.coroutineContext[Job]!!
                assertTrue(scopeJob.isActive)
            }

            scenario.recreate()

            scenario.onActivity { activity ->
                assertNotSame(firstActivity, activity)
                assertSame(original, activity.viewModel)
                assertTrue(scopeJob.isActive)
            }
        }

        assertFalse(scopeJob.isActive)
    }
}
