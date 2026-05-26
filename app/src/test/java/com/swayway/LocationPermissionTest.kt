package com.swayway

import android.Manifest
import com.swayway.permissions.LocationPermissions
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LocationPermissionTest {
    @Test
    fun manifestDeclaresFineLocationForActivationRadiusGating() {
        val manifest = String(Files.readAllBytes(projectFile("src/main/AndroidManifest.xml")))

        assertTrue(
            manifest.contains("""android.permission.ACCESS_FINE_LOCATION"""),
            "Activation-radius gating must use precise foreground location; coarse-only fixes can be far outside the configured radius.",
        )
    }

    @Test
    fun foregroundRequestAsksForFineAndCoarseTogether() {
        assertEquals(
            listOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
            LocationPermissions.foregroundRequest().toList(),
        )
    }

    private fun projectFile(path: String): Path {
        val candidates =
            listOf(
                Path.of(path),
                Path.of("app", path),
            )
        return candidates.firstOrNull(Files::exists)
            ?: error("Could not find $path from ${Path.of("").toAbsolutePath()}")
    }
}
