package com.example

import com.example.audio.StreamSentenceBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamSentenceBufferTest {

    @Test
    fun emitsSentencesAndStripsThinkAndBracketTags() {
        val buf = StreamSentenceBuffer()
        val out = mutableListOf<String>()

        out += buf.append("<thi")
        out += buf.append("nk>hidden reasoning step.</think>При")
        out += buf.append("вет! [SYSTEM] Как твои дела? ")
        out += buf.append("Все работает отлично")
        val flushed = buf.flush()
        if (flushed != null) out += flushed

        assertEquals(
            listOf("Привет!", "Как твои дела?", "Все работает отлично"),
            out
        )
    }

    @Test
    fun doesNotBreakOnAbbreviationsOrDecimals() {
        val buf = StreamSentenceBuffer()
        val out = mutableListOf<String>()

        out += buf.append("Встреча в 10.00 утра, т.е. ровно через час. ")
        out += buf.append("Не опаздывай")
        buf.flush()?.let { out += it }

        assertEquals(2, out.size)
        assertTrue(out[0].contains("10.00"))
        assertTrue(out[0].contains("т.е."))
        assertEquals("Не опаздывай", out[1])
    }

    @Test
    fun flushReturnsNullWhenEmpty() {
        val buf = StreamSentenceBuffer()
        assertNull(buf.flush())
    }
}
