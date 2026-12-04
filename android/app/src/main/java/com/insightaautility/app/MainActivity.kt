package com.insightaautility.app

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.insightaautility.app.databinding.ActivityMainBinding
import com.insightaautility.app.databinding.DialogPackageOptionsBinding
import com.insightaautility.app.databinding.ItemSessionBinding
import com.insightaautility.app.engine.InstalledApps
import rikka.shizuku.Shizuku
import com.insightaautility.app.install.AttributedInstaller
import com.insightaautility.app.install.BundleInstall
import com.insightaautility.app.install.InstallResultReceiver
import com.insightaautility.app.install.PlayStoreInstall
import com.insightaautility.app.install.RootAccess
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

internal data class PreparedBuild(
    val file: File,
    val sourcePackage: String,
    val name: String,
    val kind: String,
    val notes: List<String>,
    val gamepad: Boolean,
)

class PickerModel : ViewModel() {
    internal var pendingBuild: PreparedBuild? = null
    internal var uninstallRequested = false
    internal var preparing = false
    internal val handoff = MutableStateFlow<PreparedBuild?>(null)

    override fun onCleared() {
        pendingBuild?.file?.delete()
    }

    var uri: Uri? = null
    var installedPackage: String? = null
    var name: String? = null
    var size: Long = -1
    var kind: String = "game"
    var gamepad: Boolean = false
}

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val picker by viewModels<PickerModel>()
    private var pendingSaveId: String? = null
    private var pendingInstallId: String? = null

    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        val name = queryName(uri)
        val size = querySize(uri)
        val lower = name.lowercase(Locale.US)
        if (!lower.endsWith(".apk") && !lower.endsWith(".xapk")) {
            snack(getString(R.string.choose_file_type))
            return@registerForActivityResult
        }
        picker.uri = uri
        picker.installedPackage = null
        picker.name = name
        picker.size = size
        showSelection()
    }

    private val pickInstalled = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val data = result.data ?: return@registerForActivityResult
        val packageName = data.getStringExtra(InstalledAppActivity.EXTRA_PACKAGE) ?: return@registerForActivityResult
        picker.uri = null
        picker.installedPackage = packageName
        picker.name = data.getStringExtra(InstalledAppActivity.EXTRA_LABEL) ?: packageName
        picker.size = data.getLongExtra(InstalledAppActivity.EXTRA_SIZE, -1)
        allowMissingStorage = false
        showSelection()
        binding.cockpitTabs.getTabAt(0)?.select()
    }

    private val storageAccess = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (picker.installedPackage != null) beginConvert()
    }

    private val uninstallSource = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val prepared = picker.pendingBuild ?: return@registerForActivityResult
        picker.uninstallRequested = false
        if (result.resultCode == RESULT_OK && packageStamp(prepared.sourcePackage) == null) {
            submitPreparedBuild(prepared)
        } else {
            discardPreparedBuild()
            snack(getString(R.string.uninstall_source_cancelled))
        }
    }

    private val saveApk = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.android.package-archive"),
    ) { uri -> onSave(uri) }

    private val saveXapk = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> onSave(uri) }

    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        startSelected()
    }

    private val legacyStoragePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            lifecycleScope.launch(Dispatchers.IO) {
                (application as InsightAAApp).sessions.ensureDownloadFolder()
            }
        }
        startSelected()
    }

    private val donation = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != RESULT_OK) snack(getString(R.string.donation_cancelled))
        beginConvert()
    }

    private val installLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        installResult?.complete(it.resultCode)
    }

    private val installPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val session = sessionById(pendingInstallId)
        pendingInstallId = null
        if (session == null) return@registerForActivityResult
        if (result.resultCode == RESULT_OK && packageManager.canRequestPackageInstalls()) {
            launchAttributedInstall(session)
        } else {
            snack(getString(R.string.install_permission_denied))
            render(latestSessions)
        }
    }

    private var installResult: CompletableDeferred<Int>? = null
    private val installerMutex = Mutex()
    private var latestSessions: List<SessionSnapshot> = emptyList()
    private var allowMissingStorage = false
    private var wordmarkPulse: ObjectAnimator? = null
    private val installingIds = mutableSetOf<String>()
    private val openLogs = mutableSetOf<String>()
    private val installedIds = mutableSetOf<String>()
    private val failedSidecarCopies = mutableSetOf<String>()
    private val installJobs = mutableMapOf<String, Job>()

    private val shizukuPermission = Shizuku.OnRequestPermissionResultListener { requestCode, result ->
        if (requestCode != AttributedInstaller.SHIZUKU_REQUEST) return@OnRequestPermissionResultListener
        val session = sessionById(pendingInstallId)
        pendingInstallId = null
        if (session == null) return@OnRequestPermissionResultListener
        if (result == PackageManager.PERMISSION_GRANTED) {
            launchAttributedInstall(session)
        } else {
            snack(getString(R.string.shizuku_denied))
            render(latestSessions)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)
        // wordmark.png carries the brand lockup on its light plate; no color filter needed.
        configureCockpitTabs(savedInstanceState?.getInt("cockpitTab") ?: 0)
        pendingSaveId = savedInstanceState?.getString("pendingSaveId")
        pendingInstallId = savedInstanceState?.getString("pendingInstallId")
        runCatching { Shizuku.addRequestPermissionResultListener(shizukuPermission) }
        binding.choose.setOnClickListener {
            openFile.launch(arrayOf("*/*"))
        }
        binding.chooseInstalled.setOnClickListener {
            pickInstalled.launch(Intent(this, InstalledAppActivity::class.java))
        }
        binding.clearFile.setOnClickListener {
            picker.uri = null
            picker.installedPackage = null
            picker.name = null
            picker.size = -1
            showSelection()
        }
        binding.convert.setOnClickListener { showPackageOptions() }
        picker.preparing = picker.pendingBuild != null
        showSelection()
        if (!picker.uninstallRequested) picker.pendingBuild?.let(::warnBeforeUninstall)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    (application as InsightAAApp).sessions.state.collect { render(it) }
                }
                launch {
                    picker.handoff.collect { prepared ->
                        if (prepared != null) {
                            picker.handoff.value = null
                            if (isDestroyed || isFinishing) return@collect
                            val sourceInstalled = packageStamp(prepared.sourcePackage) != null
                            if (sourceInstalled) warnBeforeUninstall(prepared) else submitPreparedBuild(prepared)
                        }
                    }
                }
            }
        }
    }

    private fun configureCockpitTabs(selected: Int) {
        val tabs = binding.cockpitTabs
        tabs.addTab(tabs.newTab().setText(R.string.cockpit_package_tab))
        tabs.addTab(tabs.newTab().setText(R.string.sessions_title))
        val panels = listOf(binding.packagePanel, binding.sessionsPanel)
        val scrollPositions = IntArray(panels.size)
        fun showPanel(position: Int) {
            panels.forEachIndexed { index, panel ->
                panel.visibility = if (index == position) View.VISIBLE else View.GONE
            }
            binding.packageActions.visibility = if (position == 0) View.VISIBLE else View.GONE
            binding.cockpitScroll.scrollTo(0, 0)
            binding.cockpitScroll.post {
                if (tabs.selectedTabPosition == position) {
                    binding.cockpitScroll.scrollTo(0, scrollPositions[position])
                }
            }
        }
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = showPanel(tab.position)

            override fun onTabUnselected(tab: TabLayout.Tab) {
                scrollPositions[tab.position] = binding.cockpitScroll.scrollY
            }

            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        tabs.getTabAt(selected.coerceIn(panels.indices))?.select()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("cockpitTab", binding.cockpitTabs.selectedTabPosition)
        outState.putString("pendingSaveId", pendingSaveId)
        outState.putString("pendingInstallId", pendingInstallId)
    }

    private val installStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val packageName = intent.getStringExtra(InstallResultReceiver.EXTRA_PACKAGE).orEmpty()
            when (intent.getIntExtra(InstallResultReceiver.EXTRA_STATUS, -1)) {
                PackageInstaller.STATUS_SUCCESS -> onInstallReported(packageName, true, null)
                PackageInstaller.STATUS_FAILURE,
                PackageInstaller.STATUS_FAILURE_BLOCKED,
                PackageInstaller.STATUS_FAILURE_ABORTED,
                PackageInstaller.STATUS_FAILURE_INVALID,
                PackageInstaller.STATUS_FAILURE_CONFLICT,
                PackageInstaller.STATUS_FAILURE_STORAGE,
                PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
                -> onInstallReported(packageName, false, intent.getStringExtra(InstallResultReceiver.EXTRA_MESSAGE))
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(InstallResultReceiver.ACTION_INSTALL_STATUS)
        ContextCompat.registerReceiver(this, installStatusReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStop() {
        stopWordmarkAnimation()
        runCatching { unregisterReceiver(installStatusReceiver) }
        super.onStop()
    }

    private fun updateWordmarkAnimation() {
        val working = picker.preparing || latestSessions.any { it.status == "running" }
        if (!working || !ValueAnimator.areAnimatorsEnabled() ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        ) {
            stopWordmarkAnimation()
            return
        }
        if (wordmarkPulse != null) return
        wordmarkPulse = ObjectAnimator.ofPropertyValuesHolder(
            binding.cockpitWordmark,
            PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.55f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 0.96f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 0.96f),
        ).apply {
            duration = 720
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    private fun stopWordmarkAnimation() {
        val pulse = wordmarkPulse ?: return
        pulse.cancel()
        wordmarkPulse = null
        binding.cockpitWordmark.apply {
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
        }
    }

    override fun onResume() {
        super.onResume()
        updateWordmarkAnimation()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_phone -> {
                openPhoneDashboard()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun openPhoneDashboard() {
        startActivity(Intent(this, PhoneActivity::class.java))
    }

    override fun onDestroy() {
        runCatching { Shizuku.removeRequestPermissionResultListener(shizukuPermission) }
        super.onDestroy()
    }

    private fun askDonation() {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.donation_title)
            .setMessage(R.string.donation_body)
            .setNegativeButton(R.string.donation_skip, null)
            .setPositiveButton(R.string.donation_yes, null)
            .create()
        dialog.setOnShowListener {
            val donate = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            val skip = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
            donate.isEnabled = false
            skip.isEnabled = false
            donate.postDelayed({
                if (!dialog.isShowing) return@postDelayed
                donate.isEnabled = true
                skip.isEnabled = true
            }, 400)
            donate.setOnClickListener {
                if (!donate.isEnabled) return@setOnClickListener
                dialog.dismiss()
                donation.launch(Intent(this, DonationActivity::class.java))
            }
            skip.setOnClickListener {
                if (!skip.isEnabled) return@setOnClickListener
                dialog.dismiss()
                beginConvert()
            }
        }
        dialog.show()
    }

    private fun beginConvert() {
        if (picker.uri == null && picker.installedPackage == null) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (Build.VERSION.SDK_INT <= 28 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            legacyStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        startSelected()
    }

    @SuppressLint("InlinedApi")
    private fun startSelected() {
        if (picker.preparing) return
        val installed = picker.installedPackage
        val uri = picker.uri
        if (installed == null && uri == null) return
        val name = if (installed != null) {
            val label = picker.name ?: installed
            if (label.lowercase(Locale.US).endsWith(".xapk")) label else "$label.xapk"
        } else {
            picker.name ?: "app.apk"
        }
        if (installed != null && Build.VERSION.SDK_INT >= 30 &&
            !Environment.isExternalStorageManager() && !allowMissingStorage
        ) {
            allowMissingStorage = true
            storageAccess.launch(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")),
            )
            return
        }
        val kind = picker.kind
        val gamepad = picker.gamepad
        val skipStorage = allowMissingStorage && !Environment.isExternalStorageManager()
        picker.preparing = true
        showSelection()
        updateWordmarkAnimation()
        val appContext = applicationContext
        val sessions = (application as InsightAAApp).sessions
        sessions.scope.launch {
            var stagedFile: File? = null
            try {
                val prepared = withContext(Dispatchers.IO) {
                    val staging = File.createTempFile("incoming-", ".package", appContext.cacheDir)
                    stagedFile = staging
                    val notes = if (installed != null) {
                        InstalledApps.export(appContext, installed, staging, skipStorage)
                    } else {
                        val source = requireNotNull(uri)
                        requireNotNull(appContext.contentResolver.openInputStream(source)) {
                            appContext.getString(R.string.file_unreadable)
                        }.use { input ->
                            staging.outputStream().use { output -> input.copyTo(output, 1024 * 1024) }
                        }
                        emptyList()
                    }
                    val xapk = name.endsWith(".xapk", ignoreCase = true)
                    sessions.checkCanStart(staging)
                    val original = sessions.sourcePackageName(staging, xapk)
                    check(installed == null || installed == original) {
                        appContext.getString(R.string.export_mismatch)
                    }
                    PreparedBuild(staging, original, name, kind, notes, gamepad)
                }
                if (prepared.sourcePackage == appContext.packageName) {
                    postSnack(getString(R.string.uninstall_source_self))
                    return@launch
                }
                picker.pendingBuild = prepared
                picker.handoff.value = prepared
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: InstalledApps.StorageAccessRequired) {
                withContext(Dispatchers.Main.immediate) {
                    if (!isDestroyed && !isFinishing) {
                        allowMissingStorage = true
                        storageAccess.launch(
                            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")),
                        )
                    }
                }
            } catch (error: Exception) {
                postSnack(error.message ?: getString(R.string.start_failed))
            } finally {
                if (picker.pendingBuild == null) {
                    stagedFile?.delete()
                    withContext(Dispatchers.Main.immediate) {
                        if (!isDestroyed && !isFinishing) finishPreparingPackage()
                    }
                }
            }
        }
    }

    private fun warnBeforeUninstall(prepared: PreparedBuild) {
        val label = runCatching {
            @Suppress("DEPRECATION")
            val info = packageManager.getApplicationInfo(prepared.sourcePackage, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(prepared.sourcePackage)
        val description = if (label == prepared.sourcePackage) label else "$label (${prepared.sourcePackage})"
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.uninstall_source_title)
            .setMessage(getString(R.string.uninstall_source_message, description))
            .setNegativeButton(android.R.string.cancel) { _, _ -> discardPreparedBuild() }
            .setPositiveButton(R.string.uninstall_source_confirm) { _, _ -> requestSourceUninstall(prepared) }
            .setOnCancelListener { discardPreparedBuild() }
            .show()
    }

    @Suppress("DEPRECATION")
    private fun requestSourceUninstall(prepared: PreparedBuild) {
        try {
            (application as InsightAAApp).sessions.checkCanStart(prepared.file)
            picker.uninstallRequested = true
            uninstallSource.launch(
                Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.fromParts("package", prepared.sourcePackage, null))
                    .putExtra(Intent.EXTRA_RETURN_RESULT, true),
            )
        } catch (error: Exception) {
            discardPreparedBuild()
            snack(getString(R.string.uninstaller_failed))
        }
    }

    private fun submitPreparedBuild(prepared: PreparedBuild) {
        val sessions = (application as InsightAAApp).sessions
        sessions.scope.launch {
            var started = false
            try {
                sessions.start(
                    prepared.file, prepared.name, prepared.kind, prepared.notes, prepared.gamepad,
                )
                started = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                postSnack(error.message ?: getString(R.string.start_failed))
            } finally {
                picker.pendingBuild?.file?.delete()
                picker.pendingBuild = null
                picker.uninstallRequested = false
                withContext(Dispatchers.Main.immediate) {
                    if (!isDestroyed && !isFinishing) {
                        if (started) {
                            picker.uri = null
                            picker.installedPackage = null
                            picker.name = null
                            picker.size = -1
                            allowMissingStorage = false
                            if (binding.cockpitTabs.selectedTabPosition == 0) binding.cockpitTabs.getTabAt(1)?.select()
                        }
                        finishPreparingPackage()
                    }
                }
            }
        }
    }

    private fun discardPreparedBuild() {
        picker.pendingBuild?.file?.delete()
        picker.pendingBuild = null
        picker.uninstallRequested = false
        finishPreparingPackage()
    }

    private fun finishPreparingPackage() {
        picker.preparing = false
        showSelection()
        updateWordmarkAnimation()
    }

    private fun showPackageOptions() {
        val selectedName = picker.name ?: return
        val options = DialogPackageOptionsBinding.inflate(layoutInflater)
        options.packageSource.text = selectedName
        options.gamepad.isChecked = picker.gamepad
        options.kind.check(if (picker.kind == "navigation") R.id.kind_navigation else R.id.kind_game)

        var rootAvailable = false
        fun updateGuidance() {
            val navigation = options.kind.checkedRadioButtonId == R.id.kind_navigation
            options.useRoot.visibility = if (navigation && rootAvailable) View.VISIBLE else View.GONE
            val rootSelected = navigation && rootAvailable && options.useRoot.isChecked
            options.profileNote.visibility = if (!navigation || rootSelected) View.VISIBLE else View.GONE
            options.profileNote.setText(if (navigation) R.string.driving_note_root else R.string.parked_note)
        }
        options.kind.setOnCheckedChangeListener { _, _ -> updateGuidance() }
        options.useRoot.setOnCheckedChangeListener { _, _ -> updateGuidance() }
        updateGuidance()

        val dialog = MaterialAlertDialogBuilder(this)
            .setBackground(ContextCompat.getDrawable(this, R.drawable.package_options_background))
            .setTitle(R.string.package_options_title)
            .setView(options.root)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.package_options_confirm) { _, _ ->
                val navigation = options.kind.checkedRadioButtonId == R.id.kind_navigation
                picker.kind = if (navigation) "navigation" else "game"
                picker.gamepad = options.gamepad.isChecked
                if (navigation && rootAvailable) RootAccess.setPreferRoot(this, options.useRoot.isChecked)
                if (navigation) askDonation() else beginConvert()
            }
            .show()
        lifecycleScope.launch {
            val rootPreference = withContext(Dispatchers.IO) {
                if (RootAccess.available()) RootAccess.storedPreferRoot(this@MainActivity) else null
            }
            if (dialog.isShowing && rootPreference != null) {
                rootAvailable = true
                options.useRoot.isChecked = rootPreference
                updateGuidance()
            }
        }
    }

    private fun showSelection() {
        val name = picker.name
        binding.fileRow.visibility = if (name == null) View.GONE else View.VISIBLE
        binding.fileName.text = name.orEmpty()
        binding.fileSize.text = buildString {
            if (picker.installedPackage != null) append(picker.installedPackage)
            if (picker.size >= 0) {
                if (isNotEmpty()) append(" · ")
                append(formatSize(picker.size))
            }
        }
        binding.choose.isEnabled = !picker.preparing
        binding.chooseInstalled.isEnabled = !picker.preparing
        binding.clearFile.isEnabled = !picker.preparing
        binding.convert.isEnabled = name != null && !picker.preparing
        binding.convert.setText(if (picker.preparing) R.string.preparing_package else R.string.convert)
    }

    private fun render(sessions: List<SessionSnapshot>) {
        latestSessions = sessions
        updateWordmarkAnimation()
        binding.sessionsEmpty.visibility = if (sessions.isEmpty()) View.VISIBLE else View.GONE
        binding.cockpitTabs.getTabAt(1)?.let { tab ->
            val badge = if (sessions.isEmpty()) null else tab.orCreateBadge
            if (badge == null) {
                tab.removeBadge()
            } else {
                badge.number = sessions.size
                badge.setContentDescriptionQuantityStringsResource(R.plurals.cockpit_session_count)
            }
        }
        val container = binding.sessions
        val seen = HashSet<String>()
        for (session in sessions) {
            seen.add(session.id)
            val current = findSessionView(container, session.id)
            val binding = if (current == null) {
                ItemSessionBinding.inflate(layoutInflater, container, false).also { created ->
                    created.root.tag = session.id
                    container.addView(created.root)
                }
            } else {
                ItemSessionBinding.bind(current)
            }
            bindSession(binding, session)
        }
        for (index in container.childCount - 1 downTo 0) {
            val child = container.getChildAt(index)
            if (child.tag !in seen) container.removeViewAt(index)
        }
    }

    private fun findSessionView(container: LinearLayout, id: String): View? {
        for (index in 0 until container.childCount) {
            val child = container.getChildAt(index)
            if (child.tag == id) return child
        }
        return null
    }

    private fun bindSession(binding: ItemSessionBinding, session: SessionSnapshot) {
        val waiting = session.id in installingIds
        binding.sessionTitle.text = session.originalName
        val extracting = session.progress in 0..100
        binding.sessionStatus.text = when {
            waiting -> getString(R.string.install_waiting)
            session.id in installedIds -> getString(R.string.install_done)
            extracting -> getString(R.string.phase_progress, session.phase.ifBlank { getString(R.string.session_working) }, session.progress)
            session.status == "running" -> getString(R.string.session_working)
            session.status == "done" -> {
                if (!session.savedPath.isNullOrBlank()) getString(R.string.session_ready_saved)
                else getString(R.string.session_ready)
            }
            else -> getString(R.string.session_failed)
        }
        binding.sessionStatus.setTextColor(
            ContextCompat.getColor(
                this,
                when {
                    session.status == "error" -> R.color.error
                    waiting || session.status == "running" -> R.color.primary
                    else -> R.color.on_surface_variant
                },
            ),
        )
        binding.progress.visibility = if (session.status == "running" || waiting) View.VISIBLE else View.GONE
        if (extracting) {
            binding.progress.isIndeterminate = false
            binding.progress.max = 100
            binding.progress.setProgressCompat(session.progress, true)
        } else if (session.status == "running" || waiting) {
            binding.progress.isIndeterminate = true
        }
        binding.steps.removeAllViews()
        for (step in session.steps) {
            val row = TextView(this)
            row.text = stepLabel(step)
            row.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
            val color = when (step.state) {
                "done" -> R.color.success
                "active" -> R.color.primary
                "error" -> R.color.error
                else -> R.color.text_muted
            }
            row.setTextColor(ContextCompat.getColor(this, color))
            binding.steps.addView(row)
        }
        val detail = buildString {
            if (session.packageName.isNotBlank()) append(session.packageName).append('\n')
            session.changes.forEach { append("• ").append(it).append('\n') }
            if (!session.error.isNullOrBlank()) append(session.error).append('\n')
            if (session.id in failedSidecarCopies) append(getString(R.string.install_sidecars_failed))
        }.trim()
        binding.changes.text = detail
        binding.changes.visibility = if (detail.isBlank()) View.GONE else View.VISIBLE
        binding.savedPath.text = session.savedPath?.let { getString(R.string.saved_copy, it) }.orEmpty()
        binding.savedPath.visibility = if (session.savedPath.isNullOrBlank()) View.GONE else View.VISIBLE
        binding.extractRow.visibility = if (extracting) View.VISIBLE else View.GONE
        if (extracting) binding.extractLabel.text = getString(R.string.phase_progress, session.phase.ifBlank { "Working" }, session.progress)
        val showLog = session.id in openLogs
        val logText = session.log.joinToString("\n")
        val followLog = !binding.logScroll.canScrollVertically(1)
        if (binding.log.text.toString() != logText) {
            binding.log.text = logText
            if (showLog && followLog) binding.logScroll.post { binding.logScroll.fullScroll(View.FOCUS_DOWN) }
        }
        binding.logScroll.visibility = if (showLog) View.VISIBLE else View.GONE
        binding.showLog.visibility = View.VISIBLE
        binding.showLog.setText(if (showLog) R.string.hide_log else R.string.show_log)
        binding.showLog.setOnClickListener {
            if (session.id in openLogs) openLogs.remove(session.id) else openLogs.add(session.id)
            bindSession(binding, session)
        }
        binding.save.visibility = if (session.status == "done") View.VISIBLE else View.GONE
        binding.save.setOnClickListener {
            pendingSaveId = session.id
            if (session.format == "xapk") {
                saveXapk.launch(xapkSaveName(session.downloadName))
            } else {
                saveApk.launch(session.downloadName)
            }
        }
        val canInstall = session.status == "done"
        binding.install.visibility = if (canInstall) View.VISIBLE else View.GONE
        binding.install.isEnabled = !waiting
        binding.install.setOnClickListener { beginInstall(session) }
        binding.discard.setOnClickListener {
            installJobs.remove(session.id)?.cancel()
            installingIds.remove(session.id)
            installedIds.remove(session.id)
            (application as InsightAAApp).sessions.discard(session.id)
            snack(getString(R.string.session_discarded, SessionRepository.DOWNLOADS_FOLDER_NAME))
        }
    }

    private fun stepLabel(step: StepView): String {
        val mark = when (step.state) {
            "done" -> "●"
            "active" -> "●"
            "error" -> "●"
            else -> "○"
        }
        return "$mark  ${step.label}"
    }

    private fun beginInstall(session: SessionSnapshot) {
        if (!packageManager.canRequestPackageInstalls()) {
            pendingInstallId = session.id
            installPermission.launch(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")),
            )
            return
        }
        launchAttributedInstall(session)
    }

    private fun launchAttributedInstall(session: SessionSnapshot) {
        if (session.format == "xapk") {
            launchBundleInstall(session)
            return
        }
        val file = (application as InsightAAApp).sessions.outputFile(session.id)
        if (file == null) {
            snack(getString(R.string.package_not_ready))
            return
        }
        failedSidecarCopies.remove(session.id)
        startInstallWatch(session) {
            val before = packageStamp(session.packageName)
            val installer = AttributedInstaller(this@MainActivity)
            val openedAsShell = withContext(Dispatchers.IO) { installer.openAsShell(file) }
            val timeout = if (openedAsShell) {
                180_000L
            } else {
                val code = launchInstaller(PlayStoreInstall.createInstallIntent(this@MainActivity, file, session.packageName))
                if (code == RESULT_CANCELED) 15_000L else 180_000L
            }
            val installed = awaitPackageChange(session.packageName, before, timeout)
            val sidecars = (application as InsightAAApp).sessions.directory(session.id)?.let { File(it, "sidecars") }
            if (installed && sidecars?.isDirectory == true) {
                try {
                    withContext(Dispatchers.IO) { installer.installSidecars(sidecars) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.util.Log.w("Install", "Could not restore expansion or app data files", error)
                    failedSidecarCopies.add(session.id)
                }
            }
            installed
        }
    }

    private fun launchBundleInstall(session: SessionSnapshot) {
        val file = (application as InsightAAApp).sessions.outputFile(session.id)
        if (file == null) {
            snack(getString(R.string.package_not_ready))
            return
        }
        startInstallWatch(session) {
            val before = packageStamp(session.packageName)
            val outcome = try {
                withContext(Dispatchers.IO) {
                    val parts = BundleInstall.prepare(file, session.packageName)
                    val installer = AttributedInstaller(this@MainActivity)
                    when {
                        parts.apks.size > 1 && installer.installBundle(parts.apks, parts.obbs) -> {
                            installer.setPlayInstaller(session.packageName)
                            "installed"
                        }
                        parts.apks.size > 1 && installer.requestPermission() -> "waiting"
                        parts.apks.size == 1 -> {
                            runCatching { installer.copyObbs(parts.obbs) }
                            val staged = BundleInstall.stageBase(file, parts.apks[0])
                            if (installer.openAsShell(staged)) {
                                "opened"
                            } else {
                                "dialog:${staged.absolutePath}"
                            }
                        }
                        else -> {
                            BundleInstall.commit(this@MainActivity, parts.apks)
                            "opened"
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.e("BundleInstall", "Could not open the installer", error)
                "failed"
            }
            when {
                outcome == "waiting" -> null
                outcome == "failed" -> false
                outcome.startsWith("dialog:") -> {
                    val staged = File(outcome.removePrefix("dialog:"))
                    val code = launchInstaller(PlayStoreInstall.createInstallIntent(this@MainActivity, staged, session.packageName))
                    val timeout = if (code == RESULT_CANCELED) 15_000L else 180_000L
                    awaitPackageChange(session.packageName, before, timeout)
                }
                outcome == "installed" -> awaitPackageChange(session.packageName, before, 60_000L)
                else -> awaitPackageChange(session.packageName, before, 180_000L)
            }
        }
    }

    private fun startInstallWatch(session: SessionSnapshot, confirm: suspend () -> Boolean?) {
        if (!PACKAGE_NAME.matches(session.packageName)) {
            snack(getString(R.string.install_missing))
            return
        }
        installJobs.remove(session.id)?.cancel()
        installingIds.add(session.id)
        installedIds.remove(session.id)
        render(latestSessions)
        val self = CompletableDeferred<Job>()
        val job = lifecycleScope.launch {
            val current = self.await()
            val confirmed = try {
                confirm()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.e("Install", "Could not confirm the install", error)
                false
            }
            if (installJobs[session.id] != current) return@launch
            installJobs.remove(session.id)
            installingIds.remove(session.id)
            if (confirmed == true) installedIds.add(session.id)
            render(latestSessions)
            if (confirmed != null) {
                snack(getString(if (confirmed) R.string.install_done else R.string.install_missing))
            }
        }
        self.complete(job)
        installJobs[session.id] = job
    }

    private suspend fun launchInstaller(intent: Intent): Int {
        return installerMutex.withLock {
            val deferred = CompletableDeferred<Int>()
            installResult = deferred
            withContext(Dispatchers.Main) {
                installLauncher.launch(intent)
            }
            val code = deferred.await()
            intent.data?.let { uri -> PlayStoreInstall.revokeInstallUriPermissions(applicationContext, uri) }
            code
        }
    }

    private fun packageStamp(packageName: String): Long? {
        if (!PACKAGE_NAME.matches(packageName)) return null
        return try {
            val info = if (Build.VERSION.SDK_INT >= 33) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            info.lastUpdateTime
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private suspend fun awaitPackageChange(packageName: String, before: Long?, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val stamp = withContext(Dispatchers.IO) { packageStamp(packageName) }
            if (stamp != null && stamp != before) return true
            delay(1000)
        }
        return false
    }

    private fun onSave(uri: Uri?) {
        val session = sessionById(pendingSaveId)
        pendingSaveId = null
        if (session == null) {
            if (uri != null) snack(getString(R.string.session_missing))
            return
        }
        if (uri == null) return
        lifecycleScope.launch {
            val error = withContext(Dispatchers.IO) {
                (application as InsightAAApp).sessions.exportAndDelete(session.id, uri)
            }
            if (error != null) {
                snack(error)
            } else {
                snack(getString(R.string.saved_done, session.downloadName, SessionRepository.DOWNLOADS_FOLDER_NAME))
            }
        }
    }

    private fun queryName(uri: Uri): String {
        val projection = arrayOf(android.provider.OpenableColumns.DISPLAY_NAME)
        contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index) ?: "app.apk"
            }
        }
        return uri.lastPathSegment ?: "app.apk"
    }

    private fun querySize(uri: Uri): Long {
        val projection = arrayOf(android.provider.OpenableColumns.SIZE)
        contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) return cursor.getLong(index)
            }
        }
        return -1
    }

    private fun snack(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }

    private suspend fun postSnack(message: String) {
        withContext(Dispatchers.Main.immediate) {
            if (!isDestroyed && !isFinishing) snack(message)
        }
    }

    private fun onInstallReported(packageName: String, success: Boolean, message: String?) {
        if (packageName.isBlank()) return
        val affected = latestSessions.filter { it.packageName == packageName }
        if (affected.isEmpty()) return
        for (session in affected) {
            installJobs.remove(session.id)?.cancel()
            installingIds.remove(session.id)
            if (success) installedIds.add(session.id)
        }
        render(latestSessions)
        snack(
            when {
                success -> getString(R.string.install_done)
                !message.isNullOrBlank() -> getString(R.string.install_failed_detail, message)
                else -> getString(R.string.install_missing)
            },
        )
    }

    private fun sessionById(id: String?): SessionSnapshot? {
        if (id == null) return null
        return latestSessions.firstOrNull { it.id == id }
            ?: (application as InsightAAApp).sessions.snapshot(id)
    }

    private fun xapkSaveName(downloadName: String): String {
        return if (downloadName.lowercase(Locale.US).endsWith(".apk")) {
            downloadName.dropLast(4) + ".xapk"
        } else {
            downloadName
        }
    }

    private fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kilobytes = bytes / 1024.0
        if (kilobytes < 1024) return String.format(Locale.US, "%.1f KB", kilobytes)
        val megabytes = kilobytes / 1024.0
        if (megabytes < 1024) return String.format(Locale.US, "%.1f MB", megabytes)
        return String.format(Locale.US, "%.1f GB", megabytes / 1024.0)
    }

    companion object {
        private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+$")
    }
}
