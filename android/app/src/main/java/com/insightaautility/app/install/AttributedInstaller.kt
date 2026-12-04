package com.insightaautility.app.install

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Environment
import android.os.IBinder
import android.util.Log
import com.insightaautility.app.engine.Sidecars
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.io.File
import java.util.concurrent.TimeUnit

@SuppressLint("SdCardPath")
class AttributedInstaller(private val context: Context) {
    fun shizukuReady(): Boolean {
        if (!shizukuInstalled()) return false
        return try {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    fun rootReady(): Boolean = RootAccess.preferRoot(context)

    fun privilegedReady(): Boolean = rootReady() || shizukuReady()

    fun requestPermission(): Boolean {
        if (rootReady()) return false
        if (!shizukuInstalled()) return false
        return try {
            if (!Shizuku.pingBinder()) return false
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return false
            Shizuku.requestPermission(SHIZUKU_REQUEST)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun setPlayInstaller(packageName: String): Boolean = synchronized(INSTALL_LOCK) {
        if (!privilegedReady() || !PACKAGE_NAME.matches(packageName)) {
            false
        } else {
            val commands = listOf(
                "cmd package set-installer-package --user 0 $packageName ${PlayStoreInstall.VENDING_PACKAGE}",
                "cmd package set-installer --user 0 $packageName ${PlayStoreInstall.VENDING_PACKAGE}",
                "pm set-installer $packageName ${PlayStoreInstall.VENDING_PACKAGE}",
            )
            commands.any { command ->
                runCatching { shell(command) }.isSuccess
            }
        }
    }

    fun openAsShell(file: File): Boolean = synchronized(INSTALL_LOCK) {
        val installedWithRoot = if (rootReady()) {
            try {
                installWithRoot(file)
            } catch (error: Throwable) {
                Log.e(TAG, "Could not install with root", error)
                RootAccess.invalidate()
                false
            }
        } else {
            false
        }
        if (installedWithRoot) {
            true
        } else if (!shizukuReady()) {
            false
        } else {
            try {
                val intent = PlayStoreInstall.createShellInstallIntent(context, file)
                startInstallActivityAsShell(intent)
            } catch (error: Throwable) {
                Log.e(TAG, "Could not open the installer as shell", error)
                false
            }
        }
    }

    fun installBundle(apks: List<File>, obbs: List<com.insightaautility.app.engine.XapkPackages.ObbFile>): Boolean = synchronized(INSTALL_LOCK) {
        if (!privilegedReady() || apks.isEmpty()) {
            false
        } else {
            val id = java.util.UUID.randomUUID().toString()
            val remotes = ArrayList<String>()
            var sessionId: Int? = null
            try {
                val sdk = shell("getprop ro.build.version.sdk").trim().toIntOrNull() ?: 0
                val created = runCatching { shell(BundleInstall.sessionCreateCommand(sdk)) }.getOrElse {
                    shell("pm install-create -r -i com.android.vending")
                }
                val session = BundleInstall.parseSessionId(created) ?: return@synchronized false
                sessionId = session
                apks.forEachIndexed { index, file ->
                    val remote = "/data/local/tmp/insightaautility-$id-$index.apk"
                    copyToRemote(file, remote)
                    remotes += remote
                    val split = if (index == 0) "base.apk" else "split$index.apk"
                    shell("pm install-write -S ${file.length()} $session $split $remote")
                }
                val committed = shell("pm install-commit $session")
                if (committed.contains("Failure") || committed.contains("INSTALL_FAILED")) {
                    throw IllegalStateException(committed.trim().ifBlank { "The package install did not succeed." })
                }
                runCatching { copyObbs(obbs) }
                true
            } catch (error: Throwable) {
                Log.e(TAG, "Could not install the bundle", error)
                if (sessionId != null) runCatching { shell("pm install-abandon $sessionId") }
                false
            } finally {
                remotes.forEach { remote -> runCatching { shell("rm -f $remote") } }
            }
        }
    }

    fun installSidecars(root: File) {
        synchronized(INSTALL_LOCK) {
            val files = Sidecars.files(root)
            if (files.isEmpty()) return
            if (privilegedReady()) {
                var rejected = 0
                for ((file, relative) in files) {
                    val remote = "/sdcard/$relative"
                    if (!safeSidecarPath(remote)) {
                        rejected++
                        continue
                    }
                    shell("mkdir -p '${remote.substringBeforeLast('/')}'")
                    copyQuoted(file, remote)
                }
                if (rejected > 0) {
                    throw IllegalStateException(
                        "$rejected expansion or app data file(s) have unsupported names and were not restored.",
                    )
                }
                return
            }
            val storage = Environment.getExternalStorageDirectory()
            for ((file, relative) in files) {
                if (relative.contains("..")) continue
                val dest = File(storage, relative)
                dest.parentFile?.mkdirs()
                file.copyTo(dest, overwrite = true)
            }
        }
    }

    fun copyObbs(obbs: List<com.insightaautility.app.engine.XapkPackages.ObbFile>) {
        synchronized(INSTALL_LOCK) {
            if (!privilegedReady()) return
            for (obb in obbs) {
                val remoteDir = "/sdcard/Android/obb/${obb.packageName}"
                val remote = "$remoteDir/${obb.name}"
                if (!safeSidecarPath(remote)) continue
                shell("mkdir -p '$remoteDir'")
                copyToRemote(obb.file, remote)
            }
        }
    }

    private fun installWithRoot(file: File): Boolean {
        val id = java.util.UUID.randomUUID().toString()
        val remote = "/data/local/tmp/insightaautility-root-$id.apk"
        return try {
            copyToRemote(file, remote)
            val output = shell("pm install -r -i ${PlayStoreInstall.VENDING_PACKAGE} $remote")
            !output.contains("Failure") && !output.contains("INSTALL_FAILED")
        } finally {
            runCatching { shell("rm -f $remote") }
        }
    }

    @SuppressLint("DiscouragedPrivateApi", "PrivateApi", "BlockedPrivateApi")
    private fun startInstallActivityAsShell(intent: android.content.Intent): Boolean {
        val binder = SystemServiceHelper.getSystemService("activity_task")
            ?: SystemServiceHelper.getSystemService("activity")
            ?: return false
        val wrappedBinder = ShizukuBinderWrapper(binder)
        val atmStubClass = Class.forName("android.app.IActivityTaskManager\$Stub")
        val asInterfaceMethod = atmStubClass.getDeclaredMethod("asInterface", IBinder::class.java)
        asInterfaceMethod.isAccessible = true
        val atmInstance = asInterfaceMethod.invoke(null, wrappedBinder) ?: return false
        val method = atmInstance.javaClass.methods.firstOrNull { it.name == "startActivityAsUser" }
            ?: atmInstance.javaClass.declaredMethods.firstOrNull { it.name == "startActivityAsUser" }
            ?: return false
        method.isAccessible = true
        val args = arrayOfNulls<Any>(method.parameterTypes.size)
        for (index in method.parameterTypes.indices) {
            val paramType = method.parameterTypes[index]
            args[index] = when {
                paramType.isAssignableFrom(android.content.Intent::class.java) -> intent
                paramType == String::class.java && (index == 1 || index == 2) -> PlayStoreInstall.SHELL_PACKAGE
                paramType == Int::class.javaPrimitiveType -> 0
                else -> null
            }
        }
        method.invoke(atmInstance, *args)
        return true
    }

    private fun shell(command: String): String {
        val process = remoteProcess(arrayOf("sh", "-c", command))
        val output = StringBuilder()
        val error = StringBuilder()
        val outThread = Thread { runCatching { output.append(process.inputStream.bufferedReader().readText()) } }
        val errThread = Thread { runCatching { error.append(process.errorStream.bufferedReader().readText()) } }
        outThread.isDaemon = true
        errThread.isDaemon = true
        outThread.start()
        errThread.start()
        val code = waitForProcess(process)
        outThread.join(5_000)
        errThread.join(5_000)
        if (outThread.isAlive || errThread.isAlive) {
            process.destroyForcibly()
        }
        val text = output.toString() + error.toString()
        if (code != 0) throw IllegalStateException(text.ifBlank { "Command failed." })
        return text
    }

    private fun copyQuoted(file: File, remote: String) {
        require(safeSidecarPath(remote))
        copyIntoProcess(file, remoteProcess(arrayOf("sh", "-c", "cat > '$remote'")))
    }

    private fun copyToRemote(file: File, remote: String) {
        require(REMOTE_PATH.matches(remote))
        copyIntoProcess(file, remoteProcess(arrayOf("sh", "-c", "cat > $remote")))
    }

    private fun copyIntoProcess(file: File, process: Process) {
        val error = StringBuilder()
        val drain = Thread { runCatching { process.inputStream.readBytes() } }
        val errThread = Thread { runCatching { error.append(process.errorStream.bufferedReader().readText()) } }
        val writer = Thread {
            try {
                file.inputStream().use { it.copyTo(process.outputStream) }
                process.outputStream.close()
            } catch (_: Exception) {
                runCatching { process.outputStream.close() }
            }
        }
        listOf(drain, errThread, writer).forEach { it.isDaemon = true }
        drain.start()
        errThread.start()
        writer.start()
        try {
            val code = waitForProcess(process, 300)
            writer.join(5_000)
            errThread.join(5_000)
            if (code != 0) throw IllegalStateException(error.toString().ifBlank { "The file could not be copied." })
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    private fun waitForProcess(process: Process, seconds: Long = 120): Int {
        if (!process.waitFor(seconds, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw IllegalStateException("The privileged command did not finish in time.")
        }
        return process.exitValue()
    }

    private fun safeSidecarPath(remote: String): Boolean {
        if (!remote.startsWith("/sdcard/Android/")) return false
        if (remote.contains("..") || remote.contains('\'') || remote.contains('\\')) return false
        return remote.none { it.code < 0x20 || it.code == 0x7f }
    }

    private fun remoteProcess(command: Array<String>): Process {
        if (rootReady()) return rootProcess(command)
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        method.isAccessible = true
        return method.invoke(null, command, null, null) as Process
    }

    private fun rootProcess(command: Array<String>): Process {
        val joined = command.joinToString(" ") { arg ->
            if (arg.isEmpty() || arg.any { it.isWhitespace() || "'\"\\$`;&|()<>".indexOf(it) >= 0 }) {
                "'" + arg.replace("'", "'\\''") + "'"
            } else {
                arg
            }
        }
        return Runtime.getRuntime().exec(arrayOf("su", "-c", joined))
    }

    private fun shizukuInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val TAG = "AttributedInstaller"
        private val INSTALL_LOCK = Any()
        const val SHIZUKU_REQUEST = 5001
        private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+$")
        private val REMOTE_PATH = Regex("^/(?:data/local/tmp/insightaautility-(?:root-)?[0-9a-fA-F-]+(?:-\\d+)?\\.apk|sdcard/Android/obb/[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+/[A-Za-z0-9._-]+)$")
    }
}
