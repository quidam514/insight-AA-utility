package com.insightaautility.app.engine

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object Sidecars {
    fun stash(roots: List<File>, destRoot: File, packageName: String, packageSuffix: String) {
        destRoot.deleteRecursively()
        val outputName = if (packageSuffix.isBlank()) packageName else PackageNames.withSuffix(packageName, packageSuffix)
        for (root in roots) {
            for ((file, relative) in files(root)) {
                val parts = relative.split('/')
                if (parts.size < 4 || parts[1] !in listOf("obb", "data") || parts[2] != packageName) continue
                val destination = File(destRoot, rewritePackageSegment(relative, packageName, outputName))
                destination.parentFile?.mkdirs()
                if (!destination.exists()) file.copyTo(destination)
            }
            // Some single-APK bundles place their expansion file beside the APK.
            for (file in root.listFiles().orEmpty()) {
                if (!file.isFile || !file.name.endsWith(".${packageName}.obb")) continue
                val name = file.name.removeSuffix(".${packageName}.obb") + ".${outputName}.obb"
                val destination = File(destRoot, "Android/obb/${outputName}/${name}")
                destination.parentFile?.mkdirs()
                if (!destination.exists()) file.copyTo(destination)
            }
        }
    }

    fun files(root: File): List<Pair<File, String>> {
        if (!root.isDirectory) return emptyList()
        val found = ArrayList<Pair<File, String>>()
        fun walk(dir: File) {
            for (child in dir.listFiles().orEmpty()) {
                if (child.isDirectory) walk(child)
                else {
                    val relative = root.canonicalFile.toPath().relativize(child.canonicalFile.toPath()).toString().replace('\\', '/')
                    if (!relative.startsWith("Android/") || relative.contains("..")) continue
                    found.add(child to relative)
                }
            }
        }
        walk(root)
        return found
    }

    fun storeZip(sourceDir: File, dest: File) {
        if (dest.exists()) dest.delete()
        val files = ArrayList<File>()
        fun walk(dir: File) {
            for (child in dir.listFiles().orEmpty().sortedBy { it.name }) {
                if (child.isDirectory) walk(child) else files.add(child)
            }
        }
        walk(sourceDir)
        ZipOutputStream(dest.outputStream()).use { zip ->
            for (file in files) {
                val name = sourceDir.canonicalFile.toPath().relativize(file.canonicalFile.toPath()).toString().replace('\\', '/')
                val crc = CRC32()
                file.inputStream().use { input ->
                    val buffer = ByteArray(1024 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        crc.update(buffer, 0, count)
                    }
                }
                val entry = ZipEntry(name)
                entry.method = ZipEntry.STORED
                entry.size = file.length()
                entry.compressedSize = file.length()
                entry.crc = crc.value
                zip.putNextEntry(entry)
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        if (!dest.isFile) throw IllegalStateException("The installed app could not be packed.")
    }

    private fun rewritePackageSegment(relative: String, oldName: String, newName: String): String {
        if (oldName.isBlank() || oldName == newName) return relative
        return relative.split('/').joinToString("/") { segment ->
            when {
                segment == oldName -> newName
                segment.endsWith(".${oldName}.obb") -> segment.removeSuffix(".${oldName}.obb") + ".${newName}.obb"
                else -> segment
            }
        }
    }
}
