package com.insightaautility.app

import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.Formatter
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import com.insightaautility.app.databinding.ActivityPhoneBinding
import com.insightaautility.app.install.RootAccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.util.Date
import java.util.Locale

class PhoneActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPhoneBinding
    private var autoInstalled = false
    private var loading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPhoneBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationIcon(R.drawable.ic_arrow_back)
        binding.toolbar.setNavigationIconTint(ContextCompat.getColor(this, R.color.on_primary))
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.refresh.setOnClickListener { refresh() }
        binding.openAuto.setOnClickListener { openAndroidAuto() }
        binding.autoInfo.setOnClickListener { openAndroidAutoInfo() }
        binding.installedApps.setOnClickListener {
            startActivity(Intent(this, InstalledAppActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        if (loading) return
        loading = true
        binding.status.setText(R.string.phone_checking)
        updateActions()
        lifecycleScope.launch {
            val snapshot = try {
                withContext(Dispatchers.IO) { readPhone() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            loading = false
            if (snapshot == null) {
                autoInstalled = false
                binding.status.setText(R.string.phone_not_available)
                snack(getString(R.string.phone_read_failed))
            } else {
                render(snapshot)
                val time = DateFormat.getTimeFormat(this@PhoneActivity).format(Date())
                binding.status.text = getString(R.string.phone_updated, time)
            }
            updateActions()
        }
    }

    private fun render(snapshot: PhoneSnapshot) {
        autoInstalled = snapshot.autoInstalled
        binding.phoneName.text = snapshot.name
        binding.androidValue.text = snapshot.androidValue
        binding.androidDetail.text = snapshot.androidDetail
        binding.accessValue.text = snapshot.accessValue
        binding.autoValue.text = snapshot.autoValue
        binding.autoDetail.text = snapshot.autoDetail
        binding.autoDetail.visibility = if (snapshot.autoDetail.isBlank()) View.GONE else View.VISIBLE
        binding.storageValue.text = snapshot.storageValue
        binding.storageDetail.text = snapshot.storageDetail
        binding.batteryValue.text = snapshot.batteryValue
        binding.batteryDetail.text = snapshot.batteryDetail
    }

    private fun updateActions() {
        binding.refresh.isEnabled = !loading
        binding.openAuto.isEnabled = !loading && autoInstalled
        binding.autoInfo.isEnabled = !loading && autoInstalled
        binding.installedApps.isEnabled = !loading
    }

    private fun readPhone(): PhoneSnapshot {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val name = when {
            manufacturer.isEmpty() && model.isEmpty() -> getString(R.string.phone_not_available)
            model.lowercase(Locale.US).startsWith(manufacturer.lowercase(Locale.US)) -> model
            else -> listOf(manufacturer, model).filter { it.isNotEmpty() }.joinToString(" ")
        }
        val auto = readAndroidAuto(packageManager)
        val storage = readStorage()
        val battery = readBattery()
        val release = Build.VERSION.RELEASE.orEmpty().trim()
        val access = when {
            runCatching { RootAccess.available() }.getOrDefault(false) -> getString(R.string.phone_access_root)
            shizukuAvailable() -> getString(R.string.phone_access_shizuku)
            else -> getString(R.string.phone_access_standard)
        }
        return PhoneSnapshot(
            name = name,
            androidValue = if (release.isNotEmpty()) {
                getString(R.string.phone_android_value, release)
            } else {
                getString(R.string.phone_not_available)
            },
            androidDetail = getString(R.string.phone_android_detail, Build.VERSION.SDK_INT),
            accessValue = access,
            autoValue = auto.displayValue(this),
            autoDetail = auto.detail(this),
            storageValue = storage.value,
            storageDetail = storage.detail,
            batteryValue = battery.value,
            batteryDetail = battery.detail,
            autoInstalled = auto.installed == true,
        )
    }

    private fun readStorage(): StorageSnapshot {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.blockCountLong * stat.blockSizeLong
            val free = stat.availableBytes
            val used = (total - free).coerceAtLeast(0L)
            val percent = if (total > 0) ((used * 100) / total).toInt() else 0
            StorageSnapshot(
                value = getString(R.string.phone_storage_value, Formatter.formatShortFileSize(this, free)),
                detail = getString(
                    R.string.phone_storage_detail,
                    percent,
                    Formatter.formatShortFileSize(this, total),
                ),
            )
        } catch (_: Exception) {
            StorageSnapshot(
                value = getString(R.string.phone_not_available),
                detail = getString(R.string.phone_storage_unavailable),
            )
        }
    }

    private fun readBattery(): BatterySnapshot {
        return try {
            val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return unavailableBattery()
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level < 0 || scale <= 0) return unavailableBattery()
            val percent = level * 100 / scale
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            val plugged = when (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
                BatteryManager.BATTERY_PLUGGED_AC -> getString(R.string.phone_plugged_ac)
                BatteryManager.BATTERY_PLUGGED_USB -> getString(R.string.phone_plugged_usb)
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> getString(R.string.phone_plugged_wireless)
                else -> ""
            }
            val temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            val temperatureC = if (temperature == Int.MIN_VALUE) null else temperature / 10
            val detail = when {
                charging && temperatureC != null && plugged.isNotEmpty() ->
                    getString(R.string.phone_battery_charging_plugged_temp, plugged, temperatureC)
                charging && temperatureC != null ->
                    getString(R.string.phone_battery_charging_temp, temperatureC)
                charging && plugged.isNotEmpty() ->
                    getString(R.string.phone_battery_charging_plugged, plugged)
                charging -> getString(R.string.phone_battery_charging)
                temperatureC != null -> getString(R.string.phone_battery_on_temp, temperatureC)
                else -> getString(R.string.phone_battery_on)
            }
            BatterySnapshot(getString(R.string.phone_battery_value, percent), detail)
        } catch (_: Exception) {
            unavailableBattery()
        }
    }

    private fun unavailableBattery(): BatterySnapshot {
        return BatterySnapshot(
            value = getString(R.string.phone_not_available),
            detail = getString(R.string.phone_battery_unavailable),
        )
    }

    private fun shizukuAvailable(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
    }

    private fun openAndroidAuto() {
        if (!autoInstalled) {
            snack(getString(R.string.phone_auto_missing))
            return
        }
        val intent = runCatching { packageManager.getLaunchIntentForPackage(ANDROID_AUTO_PACKAGE) }.getOrNull()
        if (intent == null) {
            snack(getString(R.string.phone_auto_open_failed))
            return
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            snack(getString(R.string.phone_auto_open_failed))
        }
    }

    private fun openAndroidAutoInfo() {
        if (!autoInstalled) {
            snack(getString(R.string.phone_auto_missing))
            return
        }
        try {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$ANDROID_AUTO_PACKAGE"),
                ),
            )
        } catch (_: Exception) {
            snack(getString(R.string.phone_settings_failed))
        }
    }

    private fun snack(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }

    private data class PhoneSnapshot(
        val name: String,
        val androidValue: String,
        val androidDetail: String,
        val accessValue: String,
        val autoValue: String,
        val autoDetail: String,
        val storageValue: String,
        val storageDetail: String,
        val batteryValue: String,
        val batteryDetail: String,
        val autoInstalled: Boolean,
    )

    private data class StorageSnapshot(val value: String, val detail: String)

    private data class BatterySnapshot(val value: String, val detail: String)

}
