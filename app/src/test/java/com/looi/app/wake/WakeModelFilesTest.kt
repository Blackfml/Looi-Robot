package com.looi.app.wake

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class WakeModelFilesTest {
    private fun createDir(): File =
        Files.createTempDirectory("wake-model-test").toFile()

    private fun populate(dir: File, files: List<String> = WakeModelFiles.requiredFiles) {
        files.forEach { rel ->
            val f = File(dir, rel)
            f.parentFile?.mkdirs()
            f.writeText("conteudo")
        }
    }

    @Test fun completeOnlyWithEveryRequiredFile() {
        val dir = createDir()
        try {
            populate(dir, WakeModelFiles.requiredFiles.dropLast(1))
            assertFalse(WakeModelFiles.isComplete(dir))
            File(dir, WakeModelFiles.requiredFiles.last()).apply {
                parentFile?.mkdirs()
                writeText("conteudo")
            }
            assertTrue(WakeModelFiles.isComplete(dir))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun emptyOrPartialFilesAreNotComplete() {
        val dir = createDir()
        try {
            populate(dir)
            File(dir, "final.mdl").writeText("")
            assertFalse(WakeModelFiles.isComplete(dir))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun markerIsOnlyCreatedForCompleteDirectory() {
        val dir = createDir()
        try {
            populate(dir, WakeModelFiles.requiredFiles.drop(1))
            assertFalse(WakeModelFiles.ensureMarker(dir))
            assertFalse(File(dir, WakeModelFiles.MARKER).exists())
            populate(dir, listOf(WakeModelFiles.requiredFiles.first()))
            assertTrue(WakeModelFiles.ensureMarker(dir))
            assertTrue(File(dir, WakeModelFiles.MARKER).isFile)
            assertFalse(File(dir, WakeModelFiles.MARKER).readText().isBlank())
        } finally {
            dir.deleteRecursively()
        }
    }
}
