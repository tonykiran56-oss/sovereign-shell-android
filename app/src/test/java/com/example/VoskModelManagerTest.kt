package com.example

import com.example.storage.VoskModelManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class VoskModelManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun constantsMatchOfficialVoskSmallRu022() {
        assertEquals(
            "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip",
            VoskModelManager.VOSK_MODEL_URL
        )
        assertEquals(
            "961d5ff98a17f4aa6de69864d0aa71fa5bac682301d2b5d17a3f24c5c99a46d4",
            VoskModelManager.VOSK_MODEL_SHA256
        )
        assertEquals("vosk-model-small-ru-0.22/", VoskModelManager.VOSK_ARCHIVE_ROOT_PREFIX)
    }

    @Test
    fun extractZipSafelyStripsRootFolderAndValidatesInstalled() {
        val zipFile = tempFolder.newFile("vosk-test.zip")
        val targetDir = tempFolder.newFolder("vosk-target")
        val root = VoskModelManager.VOSK_ARCHIVE_ROOT_PREFIX

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            listOf(
                "${root}am/final.mdl" to "am-data",
                "${root}conf/model.conf" to "conf-data",
                "${root}graph/Gr.fst" to "graph-data",
                "${root}ivector/final.ie" to "ivector-data"
            ).forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }

        VoskModelManager.extractZipSafely(zipFile, targetDir)

        assertTrue(VoskModelManager.isModelInstalled(targetDir))
        assertTrue(File(targetDir, "am/final.mdl").isFile)
        assertTrue(File(targetDir, "conf/model.conf").isFile)
        assertTrue(File(targetDir, "graph/Gr.fst").isFile)
        assertTrue(File(targetDir, "ivector/final.ie").isFile)
        assertFalse(File(targetDir, "vosk-model-small-ru-0.22").exists())
    }

    @Test(expected = SecurityException::class)
    fun extractZipSafelyRejectsZipSlipTraversal() {
        val zipFile = tempFolder.newFile("evil.zip")
        val targetDir = tempFolder.newFolder("safe-target")

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("vosk-model-small-ru-0.22/../../evil.txt"))
            zos.write("pwned".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        VoskModelManager.extractZipSafely(zipFile, targetDir)
    }

    @Test
    fun isModelInstalledRequiresAmAndConfDirs() {
        val dir = tempFolder.newFolder("partial-vosk")
        assertFalse(VoskModelManager.isModelInstalled(dir))
        File(dir, "am").mkdirs()
        assertFalse(VoskModelManager.isModelInstalled(dir))
        File(dir, "conf").mkdirs()
        assertTrue(VoskModelManager.isModelInstalled(dir))
    }

    @Test
    fun computeFileSha256MatchesReferenceDigest() {
        val file = tempFolder.newFile("sample.bin")
        val bytes = "Sovereign Shell v8.1 Vosk test payload".toByteArray(Charsets.UTF_8)
        file.writeBytes(bytes)

        val expected = MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
        assertEquals(expected, VoskModelManager.computeFileSha256(file))
    }
}
