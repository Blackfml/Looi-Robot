package com.looi.app.wake

import android.content.res.AssetManager
import java.io.File
import java.io.FileOutputStream

object WakeModelFiles {
    const val MARKER = ".copy_complete"

    val requiredFiles = listOf(
        "final.mdl",
        "Gr.fst",
        "HCLr.fst",
        "mfcc.conf",
        "phones.txt",
        "word_boundary.int",
        "disambig_tid.int",
        "ivector/final.ie",
        "ivector/final.mat",
        "ivector/final.dubm",
        "ivector/online_cmvn.conf",
        "ivector/global_cmvn.stats"
    )

    fun isComplete(dir: File): Boolean =
        requiredFiles.all { File(dir, it).let { f -> f.isFile && f.length() > 0L } }

    fun ensureMarker(dir: File): Boolean {
        if (!isComplete(dir)) return false
        return try {
            File(dir, MARKER).writeText("ok\n")
            true
        } catch (_: Exception) {
            false
        }
    }

    fun installedDir(filesDir: File): File? =
        listOf(File(filesDir, "vosk-model"), File(filesDir, "vosk-model-small-pt-0.3"))
            .firstOrNull { isComplete(it) }

    fun assetSource(assets: AssetManager): String? =
        listOf("vosk-model-small-pt-0.3", "vosk-model").firstOrNull {
            try { !assets.list(it).isNullOrEmpty() } catch (_: Exception) { false }
        }

    fun install(assets: AssetManager, filesDir: File): File? {
        installedDir(filesDir)?.let { existing ->
            ensureMarker(existing)
            return existing
        }
        val source = assetSource(assets) ?: return null
        val target = File(filesDir, "vosk-model")
        val tmp = File(filesDir, "vosk-model.tmp")
        if (tmp.exists()) tmp.deleteRecursively()
        if (!copyDir(assets, source, tmp)) {
            tmp.deleteRecursively()
            return null
        }
        if (!ensureMarker(tmp) || !isComplete(tmp)) {
            tmp.deleteRecursively()
            return null
        }
        if (target.exists() && !target.deleteRecursively()) {
            tmp.deleteRecursively()
            return null
        }
        if (!tmp.renameTo(target)) {
            tmp.deleteRecursively()
            return null
        }
        return target
    }

    private fun copyDir(assets: AssetManager, assetPath: String, targetDir: File): Boolean {
        return try {
            val children = assets.list(assetPath) ?: return false
            if (children.isEmpty()) return false
            if (!targetDir.exists() && !targetDir.mkdirs()) return false
            for (child in children) {
                val full = "$assetPath/$child"
                val nested = assets.list(full)
                val ok = if (!nested.isNullOrEmpty()) {
                    copyDir(assets, full, File(targetDir, child))
                } else {
                    copyFile(assets, full, File(targetDir, child))
                }
                if (!ok) return false
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun copyFile(assets: AssetManager, assetPath: String, out: File): Boolean = try {
        out.parentFile?.mkdirs()
        assets.open(assetPath).use { input ->
            FileOutputStream(out).use { output -> input.copyTo(output) }
        }
        out.length() > 0L
    } catch (_: Exception) {
        false
    }
}
