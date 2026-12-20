package com.skeler.verba

import com.skeler.verba.data.remote.readTranslation
import java.io.EOFException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TranslationStreamTest {
    @Test
    fun emitsOnlyVisibleContentAndPreservesWhitespaceAcrossChunks() {
        val events = listOf(
            ": keep-alive",
            """data: {"choices":[{"delta":{"role":"assistant","content":null}}]}""",
            """data: {"choices":[{"delta":{"reasoning_content":"hidden"}}]}""",
            """data: {"choices":[{"delta":{"content":"  Buenos"}}]}""",
            """data: {"choices":[{"delta":{"content":" "}}]}""",
            """data: {"choices":[{"delta":{"content":"días\n世界"}}]}""",
            """data: {"choices":[],"usage":{}}""",
            "data: [DONE]",
        )
        val partials = mutableListOf<String>()
        val result = events.joinToString("\r\n\r\n").toResponseBody().use {
            it.readTranslation(Json, partials::add)
        }
        assertEquals(listOf("Buenos", "Buenos ", "Buenos días\n世界"), partials)
        assertEquals("Buenos días\n世界", result)
    }

    @Test
    fun prematureEofNeverCompletesAPartialTranslation() {
        val event = """data: {"choices":[{"delta":{"content":"partial"}}]}"""
        assertThrows(EOFException::class.java) {
            event.toResponseBody().use { it.readTranslation(Json) {} }
        }
    }

    @Test
    fun acceptsLegacyWorkerUntilDeployment() {
        val body = """{"translation":" Hola "}""".toResponseBody("application/json".toMediaType())
        assertEquals("Hola", body.use { it.readTranslation(Json) { error("Unexpected delta") } })
    }
}
