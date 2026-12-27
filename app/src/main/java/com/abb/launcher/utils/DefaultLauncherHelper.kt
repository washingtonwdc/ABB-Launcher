package com.abb.launcher.utils

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import com.abb.launcher.R

/**
 * Checks whether ABB-Launcher is currently set as the Android default Home launcher
 * and safely launches the official system picker to replace the stock Android launcher.
 */
object DefaultLauncherHelper {

    fun isDefaultHomeLauncher(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return roleManager.isRoleHeld(RoleManager.ROLE_HOME)
            }
        }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolveInfo = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfo?.activityInfo?.packageName == context.packageName
    }

    fun createSetDefaultHomeIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
            }
        }
        return Intent(Settings.ACTION_HOME_SETTINGS)
    }

    /**
     * Opens the default Home launcher picker with a safe multi-stage fallback so devices
     * without ROLE_HOME or ACTION_HOME_SETTINGS never crash with ActivityNotFoundException.
     */
    fun launchSetDefaultHome(activity: Activity, launcher: ActivityResultLauncher<Intent>) {
        try {
            launcher.launch(createSetDefaultHomeIntent(activity))
            return
        } catch (_: Exception) {
            // Fall through to Home settings
        }
        try {
            activity.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            return
        } catch (_: Exception) {
            // Fall through to general Settings
        }
        try {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (_: Exception) {
            Toast.makeText(activity, activity.getString(R.string.error_action_unavailable), Toast.LENGTH_SHORT).show()
        }
    }
}
