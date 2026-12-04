package com.insightaautility.app.engine

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

internal class InvalidXapk(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

object XapkPackages {
    private val unsafeDrive = Regex("^[A-Za-z]:")
    private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val SAFE_FILE = Regex("^[A-Za-z0-9._-]+$")
    private val CONTROL_CHARACTERS = Regex("[\\u0000-\\u001f\\u007f]")
    private val WINDOWS_RESERVED = Regex("^(con|prn|aux|nul|com[1-9]|lpt[1-9])(\\..*)?$", RegexOption.IGNORE_CASE)
    private const val MAX_METADATA_BYTES = 32L * 1024 * 1024

    data class ObbFile(val file: File, val packageName: String, val name: String)
    data class BundleParts(val apks: List<File>, val obbs: List<ObbFile>)
    data class Limits(
        val maxEntries: Int = 200_000,
        val maxEntryBytes: Long = 4L * 1024 * 1024 * 1024,
        val maxTotalBytes: Long = 8L * 1024 * 1024 * 1024,
    )

    fun validateEntryName(entryName: String): String {
        val name = entryName.replace('\\', '/')
        if (name.isEmpty() || name.startsWith("/") || unsafeDrive.containsMatchIn(name) ||
            name.contains('\u0000') || CONTROL_CHARACTERS.containsMatchIn(name) || name.contains(':')
        ) {
            throw InvalidXapk("The XAPK contains an unsafe path.")
        }
        val parts = name.split('/').toMutableList()
        if (parts.isNotEmpty() && parts.last().isEmpty()) parts.removeAt(parts.size - 1)
        if (parts.isEmpty()) throw InvalidXapk("The XAPK contains an unsafe path.")
        for (part in parts) {
            if (part.isEmpty() || part == "." || part == ".." ||
                part.endsWith(".") || part.endsWith(" ") || WINDOWS_RESERVED.matches(part)
            ) {
                throw InvalidXapk("The XAPK contains an unsafe path.")
            }
        }
        return name
    }

    fun assertUniqueEntries(names: Iterable<String>) {
        val seen = HashSet<String>()
        for (raw in names) {
            val key = validateEntryName(raw).trimEnd('/').lowercase(Locale.ROOT)
            if (key.isEmpty()) continue
            if (!seen.add(key)) throw InvalidXapk("The XAPK contains duplicate files.")
        }
    }

    fun assertSafeEntry(root: File, entryName: String) {
        val name = validateEntryName(entryName)
        val base = root.canonicalFile
        val target = File(root, name).canonicalFile
        val relative = base.toPath().relativize(target.toPath()).toString()
        if (relative == ".." || relative.startsWith("..${File.separator}") || relative.startsWith("../")) {
            throw InvalidXapk("The XAPK contains an unsafe path.")
        }
    }

    fun isAuxiliarySplit(fileName: String): Boolean {
        val lower = File(fileName).name.lowercase()
        return lower.startsWith("config.") || lower.startsWith("split_") || Regex("asset[-_]?pack").containsMatchIn(lower)
    }

    fun listApks(root: File): List<File> {
        val found = ArrayList<File>()
        fun walk(dir: File) {
            for (child in dir.listFiles().orEmpty()) {
                if (child.isDirectory) walk(child)
                else if (child.name.lowercase().endsWith(".apk")) found.add(child)
            }
        }
        walk(root)
        return found
    }

    internal fun findPackageFiles(
        extracted: File,
        nested: File,
        cancelled: () -> Boolean,
        onProgress: (Long, Long) -> Unit,
    ): List<File> {
        val files = listFiles(extracted)
        val apks = files.filter { it.extension.equals("apk", ignoreCase = true) }
        val archives = files.filter { it.extension.equals("apks", ignoreCase = true) }
        if (apks.isNotEmpty() && archives.isEmpty()) {
            validateDeclaredSplits(extracted, apks)
            return apks
        }
        if (archives.isEmpty()) throw InvalidXapk("The XAPK does not contain an APK.")
        if (archives.size != 1 || apks.isNotEmpty()) {
            throw InvalidXapk("The XAPK contains multiple APK sets. Choose an export for one device.")
        }
        val limits = Limits()
        val remaining = limits.maxTotalBytes - files.sumOf { it.length() }
        extractZip(
            archives.single(), nested, cancelled,
            limits.copy(maxTotalBytes = remaining), recordMethods = false, onProgress = onProgress,
        )
        val nestedApks = listApks(nested)
        if (nestedApks.isEmpty()) throw InvalidXapk("The nested APK set does not contain an APK.")
        validateDeclaredSplits(nested, nestedApks)
        return nestedApks
    }

    private fun validateDeclaredSplits(root: File, apks: List<File>) {
        val splits = readManifest(root)?.optJSONArray("split_apks") ?: return
        val paths = apks.mapTo(HashSet()) { relativeZipPath(root, it).lowercase(Locale.ROOT) }
        for (index in 0 until splits.length()) {
            val split = splits.optJSONObject(index) ?: continue
            val path = normalizeZipPath(split.optString("file")) ?: continue
            if (path.lowercase(Locale.ROOT) !in paths) {
                throw InvalidXapk("The XAPK is missing one or more APKs listed in its manifest.")
            }
        }
    }

    fun relativeZipPath(root: File, file: File): String {
        return root.canonicalFile.toPath().relativize(file.canonicalFile.toPath()).toString().replace('\\', '/')
    }

    fun chooseBaseApk(root: File, apks: List<File> = listApks(root)): File {
        if (apks.isEmpty()) throw InvalidXapk("The XAPK does not contain an APK.")
        val manifest = readManifest(root)
        val byZipPath = apks.associateBy { relativeZipPath(root, it) }
        val splits = manifest?.optJSONArray("split_apks")
        if (splits != null && splits.length() > 0) {
            for (index in 0 until splits.length()) {
                val item = splits.optJSONObject(index) ?: continue
                val id = item.optString("id")
                if (id == "base" || id == "base.apk") {
                    val listed = normalizeZipPath(item.optString("file"))
                    if (listed != null && byZipPath.containsKey(listed)) return byZipPath.getValue(listed)
                }
            }
            for (index in 0 until splits.length()) {
                val item = splits.optJSONObject(index) ?: continue
                val file = normalizeZipPath(item.optString("file")) ?: continue
                if (Regex("(^|/)(config\\.|split_)").containsMatchIn(file)) continue
                if (byZipPath.containsKey(file)) return byZipPath.getValue(file)
            }
        }
        val installable = apks.filter { !isAuxiliarySplit(it.path) }
        val pool = if (installable.isNotEmpty()) installable else apks
        val packageName = manifest?.optString("package_name").orEmpty()
        if (packageName.isNotEmpty()) {
            val named = pool.firstOrNull { it.name == "$packageName.apk" }
            if (named != null) return named
        }
        if (pool.size == 1) return pool[0]
        return pool
            .map { it to apkScore(it) }
            .sortedWith(compareByDescending<Pair<File, Int>> { it.second }.thenByDescending { it.first.length() })
            .first()
            .first
    }

    fun listBundle(root: File, packageName: String = ""): BundleParts {
        val apks = listApks(root)
        val base = chooseBaseApk(root, apks)
        val ordered = listOf(base) + apks.filter { it.canonicalFile != base.canonicalFile }
        val manifestName = readManifest(root)?.optString("package_name").orEmpty()
        val fallback = packageName.ifBlank { manifestName }.trim()
        val obbs = listFiles(root)
            .filter { it.name.lowercase().endsWith(".obb") }
            .mapNotNull { file ->
                val owner = fallback.ifBlank { packageFromObbPath(root, file) }
                if (!PACKAGE_NAME.matches(owner) || !SAFE_FILE.matches(file.name)) null
                else ObbFile(file, owner, file.name)
            }
        return BundleParts(ordered, obbs)
    }

    private fun listFiles(root: File): List<File> {
        val found = ArrayList<File>()
        fun walk(dir: File) {
            for (child in dir.listFiles().orEmpty()) {
                if (child.isDirectory) walk(child) else found.add(child)
            }
        }
        walk(root)
        return found
    }

    private fun packageFromObbPath(root: File, file: File): String {
        val relative = relativeZipPath(root, file)
        val match = Regex("(?:^|/)obb/([^/]+)/", RegexOption.IGNORE_CASE).find(relative)
        return match?.groupValues?.getOrNull(1).orEmpty()
    }

    fun extractZip(
        zipPath: File,
        dest: File,
        cancelled: () -> Boolean = { false },
        limits: Limits = Limits(),
        recordMethods: Boolean = true,
        onProgress: (done: Long, total: Long) -> Unit = { _, _ -> },
    ) {
        val root = dest.canonicalFile
        root.mkdirs()
        val methods = methodsFile(root)
        if (methods.exists()) methods.delete()
        try {
            extractZipEntries(zipPath, root, cancelled, onProgress, limits, methods.takeIf { recordMethods })
        } catch (error: Throwable) {
            root.deleteRecursively()
            methods.delete()
            throw error
        }
    }

    private fun extractZipEntries(
        zipPath: File,
        root: File,
        cancelled: () -> Boolean,
        onProgress: (done: Long, total: Long) -> Unit,
        limits: Limits,
        methods: File?,
    ) {
        ZipFile(zipPath).use { zip ->
            val entries = ArrayList<ZipEntry>()
            val enumeration = zip.entries()
            while (enumeration.hasMoreElements()) {
                if (entries.size >= limits.maxEntries) {
                    throw InvalidXapk("The XAPK contains too many files.")
                }
                entries.add(enumeration.nextElement())
            }
            var declared = 0L
            for (entry in entries) {
                assertSafeEntry(root, entry.name)
                if (entry.isDirectory) continue
                val size = entry.size.coerceAtLeast(0L)
                if (size > limits.maxEntryBytes) {
                    throw InvalidXapk("The XAPK contains a file that is too large.")
                }
                declared += size
                if (declared > limits.maxTotalBytes) {
                    throw InvalidXapk("The XAPK expands to more data than this tool can handle.")
                }
            }
            assertUniqueEntries(entries.map { it.name })
            val total = declared
            var done = 0L
            onProgress(0L, total)
            val buffer = ByteArray(256 * 1024)
            for (entry in entries) {
                val name = validateEntryName(entry.name)
                val target = File(root, name)
                if (entry.isDirectory) {
                    target.mkdirs()
                    continue
                }
                target.parentFile?.mkdirs()
                var entryBytes = 0L
                zip.getInputStream(entry).use { input ->
                    target.outputStream().use { output ->
                        while (true) {
                            if (cancelled()) throw CancelledConversion()
                            val read = input.read(buffer)
                            if (read < 0) break
                            entryBytes += read.toLong()
                            done += read.toLong()
                            if (entryBytes > limits.maxEntryBytes) {
                                throw InvalidXapk("The XAPK contains a file that is too large.")
                            }
                            if (done > limits.maxTotalBytes) {
                                throw InvalidXapk("The XAPK expands to more data than this tool can handle.")
                            }
                            output.write(buffer, 0, read)
                            onProgress(done, total)
                        }
                    }
                }
                methods?.appendText("${entry.method}\t$name\n")
            }
            onProgress(if (total > 0L) total else done, if (total > 0L) total else done)
        }
    }

    fun packZip(sourceDir: File, destPath: File) {
        val methods = readMethods(sourceDir)
        if (destPath.exists()) destPath.delete()
        ZipOutputStream(destPath.outputStream()).use { zip ->
            val files = ArrayList<File>()
            fun walk(dir: File) {
                for (child in dir.listFiles().orEmpty().sortedBy { it.name }) {
                    if (child.isDirectory) walk(child)
                    else files.add(child)
                }
            }
            walk(sourceDir)
            for (file in files) {
                val name = relativeZipPath(sourceDir, file)
                val method = methods[name] ?: ZipEntry.DEFLATED
                val entry = ZipEntry(name)
                if (method == ZipEntry.STORED) {
                    entry.method = ZipEntry.STORED
                    entry.size = file.length()
                    entry.compressedSize = file.length()
                    entry.crc = crc32(file)
                    zip.putNextEntry(entry)
                    file.inputStream().use { it.copyTo(zip) }
                } else {
                    zip.setLevel(Deflater.DEFAULT_COMPRESSION)
                    entry.method = ZipEntry.DEFLATED
                    zip.putNextEntry(entry)
                    file.inputStream().use { it.copyTo(zip) }
                }
                zip.closeEntry()
            }
        }
        if (!destPath.isFile) throw IllegalStateException("The XAPK could not be packed.")
        methodsFile(sourceDir).delete()
    }

    fun refreshManifestSize(root: File) {
        val manifestPath = File(root, "manifest.json")
        if (!manifestPath.isFile) return
        val manifest = readManifest(root) ?: return
        var total = 0L
        fun walk(dir: File) {
            for (child in dir.listFiles().orEmpty()) {
                if (child.isDirectory) walk(child)
                else if (child.absolutePath != manifestPath.absolutePath) {
                    total += child.length()
                }
            }
        }
        walk(root)
        manifest.put("total_size", total)
        manifestPath.writeText(manifest.toString(2) + "\n")
    }

    private fun apkScore(file: File): Int {
        val signals = manifestSignals(file)
        val stem = file.name.removeSuffix(".apk").removeSuffix(".APK")
        var score = 0
        if (signals.launcher) score += 10
        if (!signals.featureSplit) score += 5
        if (stem.contains('.')) score += 3
        if (stem.equals("base", ignoreCase = true)) score += 2
        return score
    }

    private data class Signals(val launcher: Boolean, val featureSplit: Boolean)

    private fun manifestSignals(apkPath: File): Signals {
        val data = readZipEntry(apkPath, "AndroidManifest.xml") ?: return Signals(false, false)
        val utf16 = String(data, Charsets.UTF_16LE)
        val latin = String(data, Charset.forName("ISO-8859-1"))
        val blob = "$utf16\n$latin"
        return Signals(
            launcher = blob.contains("android.intent.category.LAUNCHER"),
            featureSplit = blob.contains("isFeatureSplit") || blob.contains("asset-pack"),
        )
    }

    private fun readZipEntry(zipPath: File, wantedName: String): ByteArray? {
        return try {
            ZipFile(zipPath).use { zip ->
                val entry = zip.getEntry(wantedName) ?: return null
                if (entry.size > MAX_METADATA_BYTES) return null
                zip.getInputStream(entry).use { input -> readBounded(input) }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readBounded(input: InputStream): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read.toLong()
            if (total > MAX_METADATA_BYTES) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun readManifest(root: File): JSONObject? {
        val manifestPath = File(root, "manifest.json")
        if (!manifestPath.isFile) return null
        if (manifestPath.length() > MAX_METADATA_BYTES) {
            throw InvalidXapk("The XAPK manifest.json is too large.")
        }
        val text = manifestPath.readText().removePrefix("\uFEFF")
        return try {
            JSONObject(text)
        } catch (_: Exception) {
            throw InvalidXapk("The XAPK manifest.json could not be read.")
        }
    }

    private fun normalizeZipPath(value: String?): String? {
        if (value.isNullOrBlank()) return null
        return value.replace('\\', '/').removePrefix("./")
    }

    private fun methodsFile(root: File) = File(root.parentFile, ".${root.name}.methods")

    private fun readMethods(root: File): Map<String, Int> {
        val file = methodsFile(root)
        if (!file.isFile) return emptyMap()
        return file.readLines().mapNotNull { line ->
            val parts = line.split('\t', limit = 2)
            if (parts.size != 2) null else parts[1] to parts[0].toIntOrNull()
        }.mapNotNull { (name, method) -> method?.let { name to it } }.toMap()
    }

    private fun crc32(file: File): Long {
        val crc = java.util.zip.CRC32()
        file.inputStream().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                crc.update(buffer, 0, count)
            }
        }
        return crc.value
    }
}
