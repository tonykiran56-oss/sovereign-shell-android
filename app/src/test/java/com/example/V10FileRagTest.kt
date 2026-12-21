package com.example

import com.example.data.ReadmeRagIndexer
import com.example.storage.FileAttachmentHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V10FileRagTest {

    @Test
    fun fileAttachment_truncatesAndFormatsActiveContext() {
        val longText = "A".repeat(4000)
        val attached = FileAttachmentHelper.truncateForActiveContext(
            fileName = "skill_example.py",
            rawText = longText,
            maxChars = 2800
        )
        assertEquals("skill_example.py", attached.fileName)
        assertEquals(2800, attached.text.length)
        assertEquals(4000, attached.originalLength)
        assertTrue(attached.truncated)

        val block = FileAttachmentHelper.formatActiveFilePromptBlock(attached)
        assertTrue(block.contains("Контекст из файла skill_example.py"))
        assertTrue(block.contains("2800 из 4000"))
    }

    @Test
    fun fileAttachment_routesExtensionsAndSourcesProperly() {
        assertTrue(FileAttachmentHelper.isLocalTextFile("notes.md"))
        assertTrue(FileAttachmentHelper.isLocalTextFile("commands.txt"))
        assertTrue(FileAttachmentHelper.isLocalTextFile("weather.py"))
        assertTrue(FileAttachmentHelper.requiresPcParser("report.pdf"))
        assertTrue(FileAttachmentHelper.requiresPcParser("spec.docx"))
        assertTrue(FileAttachmentHelper.requiresPcParser("budget.xlsx"))
        assertTrue(FileAttachmentHelper.requiresPcParser("bundle.zip"))
        assertFalse(FileAttachmentHelper.requiresPcParser("notes.md"))

        assertEquals("readme", FileAttachmentHelper.sanitizeRagSourceFromFileName("README.md"))
        assertEquals("commands", FileAttachmentHelper.sanitizeRagSourceFromFileName("commands.txt"))
        assertEquals("notes", FileAttachmentHelper.sanitizeRagSourceFromFileName("notes.md"))
        assertEquals("file:weather.py", FileAttachmentHelper.sanitizeRagSourceFromFileName("weather.py"))

        assertTrue(ReadmeRagIndexer.isRagSource("readme"))
        assertTrue(ReadmeRagIndexer.isRagSource("commands"))
        assertTrue(ReadmeRagIndexer.isRagSource("notes"))
        assertTrue(ReadmeRagIndexer.isRagSource("code"))
        assertTrue(ReadmeRagIndexer.isRagSource("file:weather.py"))
        assertFalse(ReadmeRagIndexer.isRagSource("phone"))
        assertFalse(ReadmeRagIndexer.isRagSource("pc"))
    }

    @Test
    fun chunkMarkdown_keepsCodeBlockIntactWithCodeSource() {
        val md = """
            # Скилл погоды
            Описание работы скилла погоды для автономного агента и пример кода ниже.

            ```python
            def get_weather(city: str) -> str:
                return f"Погода в {city}: ясно"
            ```

            ## Запуск
            Запускается командой погода Москва прямо из консоли терминала.
        """.trimIndent()

        val chunks = ReadmeRagIndexer.chunkMarkdown(md, source = "file:weather_skill.md")
        val textChunks = chunks.filter { it.source == "file:weather_skill.md" }
        val codeChunks = chunks.filter { it.source == ReadmeRagIndexer.CODE_SOURCE }

        assertTrue("Expected text chunks under file:weather_skill.md", textChunks.isNotEmpty())
        assertEquals(1, codeChunks.size)
        val code = codeChunks.first()
        assertTrue(code.content.contains("def get_weather"))
        assertTrue(code.content.contains("return f\"Погода"))
        assertTrue(code.id.contains("_code_"))
        assertNotNull(textChunks.firstOrNull { it.content.contains("погода Москва") })
    }

    @Test
    fun chunkCodeFile_splitsByFunctionDefinitions() {
        val py = """
            def alpha(x: int) -> int:
                result = x + 1
                return result

            def beta(y: str) -> str:
                cleaned = y.strip()
                return cleaned.upper()
        """.trimIndent()

        val chunks = ReadmeRagIndexer.chunkCodeFile(py, fileName = "utils.py", source = "file:utils.py")
        assertTrue(chunks.isNotEmpty())
        assertTrue(chunks.all { it.source == "file:utils.py" })
        assertTrue(chunks.any { it.content.contains("def alpha") })
        assertTrue(chunks.any { it.content.contains("def beta") })
    }
}
