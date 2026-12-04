package com.insightaautility.app.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirm) }
            }
            return
        }
        val pending = goAsync()
        val packageName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        Thread {
            try {
                if (status == PackageInstaller.STATUS_SUCCESS && packageName != null) {
                    runCatching {
                        AttributedInstaller(context.applicationContext).setPlayInstaller(packageName)
                    }
                }
                context.sendBroadcast(
                    Intent(ACTION_INSTALL_STATUS)
                        .setPackage(context.packageName)
                        .putExtra(EXTRA_STATUS, status)
                        .putExtra(EXTRA_PACKAGE, packageName)
                        .putExtra(EXTRA_MESSAGE, message),
                )
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.insightaautility.app.INSTALL_STATUS"
        const val EXTRA_STATUS = "status"
        const val EXTRA_PACKAGE = "packageName"
        const val EXTRA_MESSAGE = "message"
    }
}
