package com.swayway

import android.Manifest
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.swayway.ui.viewmodel.AppViewModel
import kotlinx.coroutines.Job
import org.junit.jupiter.api.Test
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MainActivityTest {
    @Test
    fun viewModelSurvivesRecreationAndIsClearedWhenActivityFinishes() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_COARSE_LOCATION)
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_FINE_LOCATION)
        lateinit var original: AppViewModel
        lateinit var scopeJob: Job

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                original = activity.viewModel
                scopeJob = original.viewModelScope.coroutineContext[Job]!!
                assertTrue(scopeJob.isActive)
            }

            scenario.recreate()

            scenario.onActivity { activity ->
                assertSame(original, activity.viewModel)
                assertTrue(scopeJob.isActive)
            }
        }

        assertFalse(scopeJob.isActive)
    }
}
