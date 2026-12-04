package com.insightaautility.app

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.insightaautility.app.engine.CancelledConversion
import com.insightaautility.app.engine.InvalidXapk
import com.insightaautility.app.engine.PackageConverter
import com.insightaautility.app.engine.PackageNames
import com.insightaautility.app.engine.SigningKeys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class StepView(val id: String, val label: String, val state: String)

data class SessionSnapshot(
    val id: String,
    val originalName: String,
    val downloadName: String,
    val format: String,
    val status: String,
    val step: String,
    val steps: List<StepView>,
    val log: List<String>,
    val error: String?,
    val changes: List<String>,
    val packageName: String,
    val size: Long,
    val progress: Int = -1,
    val phase: String = "",
    val savedPath: String? = null,
)

class InsightAAApp : Application() {
    lateinit var sessions: SessionRepository
        private set

    override fun onCreate() {
        super.onCreate()
        SessionRepository.createNotificationChannel(this)
        sessions = SessionRepository(this)
        sessions.scope.launch { sessions.ensureDownloadFolder() }
        sessions.restore()
        sessions.scope.launch {
            while (true) {
                delay(10 * 60 * 1000)
                sessions.purgeExpired()
            }
        }
    }
}

class SessionRepository(private val context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val snapshots = MutableStateFlow<List<SessionSnapshot>>(emptyList())
    val state: StateFlow<List<SessionSnapshot>> = snapshots
    private val converter by lazy {
        val keys = SigningKeys()
        PackageConverter { packageName -> keys.signerFor(packageName) }
    }

    private fun navigationDex(): ByteArray = assetBytes("navigation.dex")

    private fun lifecycleDex(): ByteArray = assetBytes("lifecycle.dex")

    private fun carDex(): ByteArray = assetBytes("car.dex")

    private fun supportDex(): ByteArray = assetBytes("car-support.dex")

    private fun archDex(): ByteArray = assetBytes("arch.dex")

    private fun activityDex(): ByteArray = assetBytes("activity.dex")

    private fun shizukuDex(): ByteArray = assetBytes("shizuku.dex")

    private fun keyboardDex(): ByteArray = assetBytes("keyboard.dex")

    private fun assetBytes(name: String): ByteArray {
        return context.assets.open(name).use { it.readBytes() }
    }

    fun restore() {
        scope.launch {
            val root = sessionsDir()
            for (dir in root.listFiles().orEmpty()) {
                if (!dir.isDirectory) continue
                val record = File(dir, "session.json")
                if (!record.isFile) {
                    dir.deleteRecursively()
                    continue
                }
                val job = readJob(record)
                if (job == null) {
                    dir.deleteRecursively()
                    continue
                }
                var relabelled = false
                if (job.status == "running") {
                    job.status = "error"
                    job.error = "The conversion stopped because the app closed. Start it again."
                    job.finishedAt = System.currentTimeMillis()
                    relabelled = true
                }
                jobs[job.id] = job
                if (relabelled) writeJob(job)
            }
            purgeExpired()
            publish()
        }
    }

    fun snapshot(id: String): SessionSnapshot? {
        val job = jobs[id] ?: return null
        return if (job.status == "done") job.snapshot() else null
    }

    fun sourcePackageName(input: File, xapk: Boolean): String = converter.sourcePackageName(input, xapk)

    @Synchronized
    fun checkCanStart(input: File) {
        if (jobs.values.count { it.status == "running" } >= MAX_RUNNING) {
            throw IllegalStateException("Two conversions are already running. Wait for one to finish.")
        }
        val needed = input.length() * 3 + 128L * 1024 * 1024
        if (input.length() > 0 && sessionsDir().usableSpace < needed) {
            throw IllegalStateException("Not enough free storage to convert this package. Free up space and try again.")
        }
    }

    @Synchronized
    fun start(
        input: File,
        originalName: String,
        kind: String = "game",
        notes: List<String> = emptyList(),
        gamepad: Boolean = false,
    ): String {
        checkCanStart(input)
        val id = UUID.randomUUID().toString()
        val xapk = originalName.lowercase().endsWith(".xapk")
        val directory = File(sessionsDir(), id)
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Could not create the session folder.")
        }
        val storedInput = File(directory, if (xapk) "input.xapk" else "input.apk")
        if (!input.renameTo(storedInput)) {
            input.copyTo(storedInput, overwrite = true)
            input.delete()
        }
        val selected = if (kind == "navigation") "navigation" else "game"
        val job = Job(
            id = id,
            originalName = File(originalName).name.ifBlank { if (xapk) "app.xapk" else "app.apk" },
            downloadName = downloadName(originalName),
            format = "apk",
            status = "running",
            step = "decode",
            directory = directory,
            output = File(directory, "signed.apk"),
            createdAt = System.currentTimeMillis(),
            kind = selected,
            packageSuffix = PackageNames.SUFFIX,
            gamepad = gamepad,
            initialLog = notes,
        )
        jobs[id] = job
        writeJob(job)
        publish()
        keepAlive()
        job.task = scope.launch {
            run(job, storedInput, xapk)
        }
        return id
    }

    fun discard(id: String) {
        val job = jobs[id] ?: return
        if (job.status == "running") {
            job.cancelled = true
            val task = job.task
            jobs.remove(id)
            publish()
            scope.launch {
                task?.cancelAndJoin()
                job.directory.deleteRecursively()
            }
            return
        }
        remove(id)
    }

    private fun stopWorker(worker: Thread?) {
        if (worker == null) return
        worker.interrupt()
    }

    fun directory(id: String): File? = jobs[id]?.directory

    fun outputFile(id: String): File? {
        val job = jobs[id] ?: return null
        if (job.status != "done" || !job.output.isFile) return null
        return job.output
    }

    fun exportAndDelete(id: String, destination: Uri): String? {
        val job = jobs[id] ?: return "That session is no longer on this phone."
        if (job.status != "done" || !job.output.isFile) return "The signed package is not ready."
        return try {
            context.contentResolver.openOutputStream(destination)?.use { out ->
                job.output.inputStream().use { it.copyTo(out) }
            } ?: return "The file could not be saved."
            remove(id)
            null
        } catch (error: Exception) {
            error.message ?: "The file could not be saved."
        }
    }

    fun purgeExpired() {
        val now = System.currentTimeMillis()
        for (job in jobs.values.toList()) {
            if (job.status == "running") continue
            val finished = job.finishedAt ?: job.createdAt
            if (now - finished >= JOB_TTL_MS) remove(job.id)
        }
    }

    private suspend fun run(job: Job, input: File, xapk: Boolean) {
        try {
            if (job.cancelled || !jobs.containsKey(job.id)) return
            val result = withTimeout(CONVERSION_TIMEOUT_MS) {
                runWorker(job) {
                    val logLine = { line: String ->
                        if (!job.cancelled && jobs.containsKey(job.id)) {
                            job.log.add(line)
                            if (job.log.size % LOG_WRITE_INTERVAL == 0) writeJob(job)
                            publish()
                        }
                    }
                    val onStep = { step: String ->
                        if (!job.cancelled && jobs.containsKey(job.id)) {
                            job.step = step
                            writeJob(job)
                            publish()
                        }
                    }
                    val onProgress = { percent: Int, label: String ->
                        if (!job.cancelled && jobs.containsKey(job.id)) {
                            job.progress = percent
                            job.phase = label
                            publish()
                        }
                    }
                    if (xapk) {
                        converter.convertXapk(
                            input,
                            job.output,
                            logLine,
                            onStep,
                            { job.cancelled },
                            job.kind,
                            navigationDex(),
                            lifecycleDex(),
                            carDex(),
                            supportDex(),
                            archDex(),
                            activityDex(),
                            shizukuDex(),
                            keyboardDex(),
                            job.packageSuffix,
                            job.gamepad,
                            onProgress,
                        )
                    } else {
                        converter.convertApk(
                            input,
                            job.output,
                            logLine,
                            onStep,
                            { job.cancelled },
                            job.kind,
                            navigationDex(),
                            lifecycleDex(),
                            carDex(),
                            supportDex(),
                            archDex(),
                            activityDex(),
                            shizukuDex(),
                            keyboardDex(),
                            job.packageSuffix,
                            job.gamepad,
                            onProgress,
                        )
                    }
                }
            }
            if (job.cancelled || !jobs.containsKey(job.id)) {
                if (jobs.containsKey(job.id)) remove(job.id)
                return
            }
            job.status = "done"
            job.step = "sign"
            job.progress = -1
            job.phase = ""
            job.changes = result.changes
            job.packageName = result.packageName
            job.format = result.format
            job.size = result.size
            job.finishedAt = System.currentTimeMillis()
            writeJob(job)
            input.delete()
            try {
                val saved = saveToDownloadFolder(job)
                if (saved != null) {
                    job.savedPath = saved
                    job.log.add("Saved copy: $saved")
                } else {
                    if (Build.VERSION.SDK_INT <= 28 &&
                        context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                    ) {
                        job.log.add("Storage permission not granted: copy not saved to Download/$DOWNLOADS_FOLDER_NAME")
                    } else {
                        job.log.add("Could not save copy to Download/$DOWNLOADS_FOLDER_NAME")
                    }
                }
            } catch (error: Exception) {
                job.log.add("Could not save copy: ${error.message ?: "unknown error"}")
            }
            job.finishedAt = System.currentTimeMillis()
            writeJob(job)
        } catch (timeout: TimeoutCancellationException) {
            if (jobs.containsKey(job.id)) {
                job.status = "error"
                job.progress = -1
                job.phase = ""
                job.error = "The conversion took too long and was stopped."
                job.log.add(job.error ?: "")
                job.finishedAt = System.currentTimeMillis()
                writeJob(job)
            }
        } catch (_: CancelledConversion) {
            if (jobs.containsKey(job.id)) remove(job.id)
        } catch (_: CancellationException) {
            if (jobs.containsKey(job.id)) remove(job.id)
        } catch (error: Throwable) {
            if (job.cancelled) {
                if (jobs.containsKey(job.id)) remove(job.id)
                return
            }
            job.status = "error"
            job.progress = -1
            job.phase = ""
            job.error = when {
                error is InvalidXapk -> error.message
                xapk && error is java.util.zip.ZipException -> "The XAPK is damaged or is not a ZIP archive."
                else -> "This package could not be converted."
            }
            job.log.add(job.error ?: "")
            job.finishedAt = System.currentTimeMillis()
            writeJob(job)
        } finally {
            publish()
            if (jobs.values.none { it.status == "running" }) {
                context.stopService(Intent(context, ConvertService::class.java))
            }
        }
    }

    private suspend fun <T> runWorker(job: Job, block: () -> T): T = suspendCancellableCoroutine { continuation ->
        val worker = Thread({
            try {
                if (job.cancelled) {
                    if (continuation.isActive) continuation.resumeWithException(CancelledConversion())
                    return@Thread
                }
                val value = block()
                if (continuation.isActive) continuation.resume(value)
            } catch (error: Throwable) {
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }, "convert-${job.id}")
        worker.isDaemon = true
        job.worker = worker
        continuation.invokeOnCancellation { stopWorker(worker) }
        if (continuation.isActive) worker.start() else stopWorker(worker)
    }

    private fun remove(id: String) {
        val job = jobs.remove(id) ?: return
        job.directory.deleteRecursively()
        publish()
    }

    private fun keepAlive() {
        val intent = Intent(context, ConvertService::class.java)
        try {
            context.startForegroundService(intent)
        } catch (_: Exception) {
        }
    }

    private fun publish() {
        snapshots.value = jobs.values
            .sortedByDescending { it.createdAt }
            .map { it.snapshot() }
    }

    private fun sessionsDir(): File = File(context.filesDir, "sessions").also { it.mkdirs() }

    fun ensureDownloadFolder() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, ".insight_aa_utility_keep")
                    put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOADS_FOLDER_NAME/")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.delete(uri, null, null)
                }
            } catch (_: Exception) {
            }
        }
        try {
            @Suppress("DEPRECATION")
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val folder = File(downloads, DOWNLOADS_FOLDER_NAME)
            if (!folder.exists()) {
                folder.mkdirs()
            }
        } catch (_: Exception) {
        }
    }

    private fun saveToDownloadFolder(job: Job): String? {
        ensureDownloadFolder()
        return if (Build.VERSION.SDK_INT >= 29) {
            saveToDownloadsApi29(job)
        } else {
            saveToDownloadsLegacy(job)
        }
    }

    @Suppress("DEPRECATION")
    private fun saveToDownloadsApi29(job: Job): String? {
        if (Build.VERSION.SDK_INT < 29) return null
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOADS_FOLDER_NAME"
        val displayName = uniqueDownloadNameApi29(resolver, relativePath, job.downloadName)
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
            put(MediaStore.Downloads.RELATIVE_PATH, "$relativePath/")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                job.output.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IOException("Could not open output stream for $uri")
            val published = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            if (resolver.update(uri, published, null, null) <= 0) {
                throw IOException("Could not publish $uri")
            }
            val actualName = resolver.query(
                uri,
                arrayOf(MediaStore.Downloads.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }?.ifBlank { null } ?: displayName
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            File(File(downloads, DOWNLOADS_FOLDER_NAME), actualName).absolutePath
        } catch (_: Exception) {
            try {
                resolver.delete(uri, null, null)
            } catch (_: Exception) {
            }
            null
        }
    }

    private fun uniqueDownloadNameApi29(resolver: ContentResolver, relativePath: String, baseName: String): String {
        val name = File(baseName).name
        val dotIndex = name.lastIndexOf('.')
        val stem = if (dotIndex > 0) name.substring(0, dotIndex) else name
        val ext = if (dotIndex > 0) name.substring(dotIndex + 1) else "apk"
        var candidate = name
        var index = 2
        val folderWithSlash = if (relativePath.endsWith('/')) relativePath else "$relativePath/"
        val folderWithoutSlash = folderWithSlash.removeSuffix("/")
        while (existsInDownloadsApi29(resolver, folderWithSlash, folderWithoutSlash, candidate) && index < 1000) {
            candidate = "$stem ($index).$ext"
            index++
        }
        return candidate
    }

    private fun existsInDownloadsApi29(
        resolver: ContentResolver,
        folderWithSlash: String,
        folderWithoutSlash: String,
        displayName: String,
    ): Boolean {
        try {
            @Suppress("DEPRECATION")
            val directFile = File(
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), DOWNLOADS_FOLDER_NAME),
                displayName,
            )
            if (directFile.exists()) return true
        } catch (_: Exception) {
        }

        if (Build.VERSION.SDK_INT < 29) return false

        val projection = arrayOf(MediaStore.Downloads._ID)
        val selection = "(${MediaStore.Downloads.RELATIVE_PATH}=? OR ${MediaStore.Downloads.RELATIVE_PATH}=?) AND ${MediaStore.Downloads.DISPLAY_NAME}=?"
        val args = arrayOf(folderWithSlash, folderWithoutSlash, displayName)
        return try {
            resolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, projection, selection, args, null)?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun saveToDownloadsLegacy(job: Job): String? {
        if (context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val folder = File(downloads, DOWNLOADS_FOLDER_NAME)
        if (!folder.isDirectory && !folder.mkdirs()) return null
        repeat(20) {
            val target = uniqueFileLegacy(folder, job.downloadName)
            try {
                job.output.copyTo(target, overwrite = false)
                return target.absolutePath
            } catch (_: FileAlreadyExistsException) {
                // A concurrent conversion took that name; try the next suffix.
            } catch (_: Exception) {
                return null
            }
        }
        return null
    }

    private fun uniqueFileLegacy(folder: File, baseName: String): File {
        val name = File(baseName).name
        val dotIndex = name.lastIndexOf('.')
        val stem = if (dotIndex > 0) name.substring(0, dotIndex) else name
        val ext = if (dotIndex > 0) name.substring(dotIndex + 1) else "apk"
        var candidate = File(folder, name)
        var index = 2
        while (candidate.exists() && index < 1000) {
            candidate = File(folder, "$stem ($index).$ext")
            index++
        }
        return candidate
    }

    private fun writeJob(job: Job) {
        if (job.cancelled || !jobs.containsKey(job.id)) return
        val json = JSONObject()
        json.put("id", job.id)
        json.put("originalName", job.originalName)
        json.put("downloadName", job.downloadName)
        json.put("format", job.format)
        json.put("status", job.status)
        json.put("step", job.step)
        json.put("error", job.error)
        json.put("packageName", job.packageName)
        json.put("size", job.size)
        json.put("kind", job.kind)
        json.put("createdAt", job.createdAt)
        json.put("finishedAt", job.finishedAt ?: 0L)
        json.put("packageSuffix", job.packageSuffix)
        json.put("gamepad", job.gamepad)
        if (job.savedPath != null) json.put("savedPath", job.savedPath)
        json.put("changes", JSONArray(job.changes))
        json.put("log", JSONArray(job.log.takeLast(200)))
        File(job.directory, "session.json").writeText(json.toString())
    }

    private fun readJob(file: File): Job? {
        return try {
            val json = JSONObject(file.readText())
            val directory = file.parentFile ?: return null
            val format = json.optString("format", "apk")
            val log = ArrayList<String>()
            val logArray = json.optJSONArray("log") ?: JSONArray()
            for (index in 0 until logArray.length()) log.add(logArray.optString(index))
            val changes = ArrayList<String>()
            val changeArray = json.optJSONArray("changes") ?: JSONArray()
            for (index in 0 until changeArray.length()) changes.add(changeArray.optString(index))
            Job(
                id = json.getString("id"),
                originalName = json.optString("originalName", "app.apk"),
                downloadName = json.optString("downloadName", "app-android-auto.apk"),
                format = format,
                status = json.optString("status", "error"),
                step = json.optString("step", "decode"),
                directory = directory,
                output = File(directory, if (format == "xapk") "signed.xapk" else "signed.apk"),
                createdAt = json.optLong("createdAt", file.lastModified()),
                kind = json.optString("kind", "game"),
                packageSuffix = json.optString("packageSuffix"),
                gamepad = json.optBoolean("gamepad", false),
                error = json.optString("error").ifBlank { null },
                packageName = json.optString("packageName"),
                size = json.optLong("size"),
                changes = changes,
                initialLog = log,
                savedPath = json.optString("savedPath").ifBlank { null },
                finishedAt = json.optLong("finishedAt", 0L).takeIf { it > 0L },
            )
        } catch (_: Exception) {
            null
        }
    }

    private class Job(
        val id: String,
        val originalName: String,
        val downloadName: String,
        @Volatile var format: String,
        @Volatile var status: String,
        @Volatile var step: String,
        val directory: File,
        val output: File,
        val createdAt: Long,
        val kind: String = "game",
        val packageSuffix: String = "",
        val gamepad: Boolean = false,
        @Volatile var error: String? = null,
        @Volatile var packageName: String = "",
        @Volatile var size: Long = 0,
        @Volatile var changes: List<String> = emptyList(),
        initialLog: List<String> = emptyList(),
        @Volatile var savedPath: String? = null,
        @Volatile var finishedAt: Long? = null,
    ) {
        val log: MutableList<String> = java.util.concurrent.CopyOnWriteArrayList(initialLog)
        @Volatile var cancelled: Boolean = false
        @Volatile var progress: Int = -1
        @Volatile var phase: String = ""
        @Volatile var worker: Thread? = null
        @Volatile var task: kotlinx.coroutines.Job? = null

        fun snapshot(): SessionSnapshot {
            val lines = log.toList()
            return SessionSnapshot(
                id = id,
                originalName = originalName,
                downloadName = downloadName,
                format = format,
                status = status,
                step = step,
                steps = STEPS.map { (stepId, label) ->
                    StepView(stepId, label, stepState(stepId))
                },
                log = lines.takeLast(80),
                error = error,
                changes = changes,
                packageName = packageName,
                size = size,
                progress = progress,
                phase = phase,
                savedPath = savedPath,
            )
        }

        private fun stepState(id: String): String {
            val index = STEPS.indexOfFirst { it.first == id }
            val current = STEPS.indexOfFirst { it.first == step }
            if (status == "error" && index == current) return "error"
            if (status == "done" || index < current) return "done"
            if (index == current) return "active"
            return "pending"
        }
    }

    companion object {
        const val NOTIFICATION_ID = 41
        private const val CHANNEL_ID = "conversions"
        private const val JOB_TTL_MS = 60 * 60 * 1000L
        private const val MAX_RUNNING = 2
        private const val CONVERSION_TIMEOUT_MS = 45 * 60 * 1000L
        private const val LOG_WRITE_INTERVAL = 20
        const val DOWNLOADS_FOLDER_NAME = "Insight AA Utility APK"
        val STEPS = listOf(
            "decode" to "Prepare",
            "patch" to "Update",
            "build" to "Build",
            "sign" to "Finish",
        )

        fun downloadName(originalName: String): String {
            val base = File(originalName).name.replace(Regex("[^a-zA-Z0-9._-]+"), "_")
            val lower = base.lowercase()
            val stem = when {
                lower.endsWith(".xapk") -> base.dropLast(5)
                lower.endsWith(".apk") -> base.dropLast(4)
                else -> base
            }.ifBlank { "app" }
            return "${stem.removeSuffix(PackageNames.SUFFIX)}${PackageNames.SUFFIX}.apk"
        }

        fun createNotificationChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(CHANNEL_ID, "Conversions", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Insight AA Utility keeps converting while a session is running."
            manager.createNotificationChannel(channel)
        }

        fun notification(context: Context): Notification {
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_car)
                .setContentTitle("Insight AA Utility")
                .setContentText("Converting packages")
                .setContentIntent(open)
                .setOngoing(true)
                .build()
        }
    }
}

class ConvertService : Service() {
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = SessionRepository.notification(this)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                SessionRepository.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(SessionRepository.NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }
}
