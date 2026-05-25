package com.swayway.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Pure-ish read helpers + Settings-deep-link launchers for the two grants
 * the worker needs to run reliably while the app isn't visible:
 *
 * - **Background location**: ACCESS_BACKGROUND_LOCATION. Must be granted
 *   ("Allow all the time" in the system permission picker) for
 *   FusedLocationProviderClient to return a fix when SwayWay isn't in the
 *   foreground. SwayWay only asks for *Approximate* (Coarse) precision —
 *   accurate enough for "near home/work?" gating, less invasive than Fine.
 *   On Android 11+ (API 30+) this can't be requested via a normal runtime
 *   dialog — the conventional pattern is to deep-link the user to the
 *   app's permission Settings page.
 *
 * - **Battery optimization opt-out**: lets WorkManager wake without Doze /
 *   app-standby deferrals. Without this, "check in 15 min" can be batched
 *   into the next maintenance window (potentially hours later). The
 *   ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS intent deep-links to the
 *   per-app battery picker.
 *
 * Kept out of any composable so unit tests can read state without a
 * Compose context.
 */
object BackgroundAccess {
    fun isBackgroundLocationGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    fun isBatteryOptimizationDisabled(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * Deep-link to the app's system permission page. From there the user
     * can pick "Allow all the time" for Location. We can't programmatically
     * grant background location on API 30+ — this is the conventional
     * fallback.
     */
    fun openAppLocationSettings(context: Context) {
        val intent =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        context.startActivity(intent)
    }

    /**
     * Deep-link to the per-app battery optimization picker. The user picks
     * "Don't optimize" / "Unrestricted" depending on the OEM skin.
     */
    fun requestIgnoreBatteryOptimizations(context: Context) {
        val intent =
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        context.startActivity(intent)
    }
}
