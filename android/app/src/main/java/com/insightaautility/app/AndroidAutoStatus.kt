package com.insightaautility.app

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat

internal const val ANDROID_AUTO_PACKAGE = "com.google.android.projection.gearhead"

internal fun readAndroidAuto(packageManager: PackageManager): AutoSnapshot {
    return try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(ANDROID_AUTO_PACKAGE, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(ANDROID_AUTO_PACKAGE, 0)
        }
        val versionName = info.versionName.orEmpty()
        val versionCode = PackageInfoCompat.getLongVersionCode(info)
        AutoSnapshot(true, versionName, versionCode)
    } catch (_: PackageManager.NameNotFoundException) {
        AutoSnapshot(false, "", 0L)
    } catch (_: Exception) {
        AutoSnapshot(null, "", 0L)
    }
}

internal data class AutoSnapshot(
    val installed: Boolean?,
    val versionName: String,
    val versionCode: Long,
) {
    fun displayValue(context: Context): String = when (installed) {
        true -> versionName.ifBlank { context.getString(R.string.phone_installed) }
        false -> context.getString(R.string.phone_not_installed)
        null -> context.getString(R.string.phone_not_available)
    }

    fun detail(context: Context): String {
        return when {
            installed == null -> context.getString(R.string.phone_auto_unavailable)
            versionName.isNotBlank() && versionCode > 0 ->
                context.getString(R.string.phone_auto_detail_code, versionName, versionCode)
            versionName.isNotBlank() -> context.getString(R.string.phone_auto_detail, versionName)
            versionCode > 0 ->
                context.getString(R.string.phone_auto_detail_code, context.getString(R.string.phone_not_available), versionCode)
            else -> ""
        }
    }
}

