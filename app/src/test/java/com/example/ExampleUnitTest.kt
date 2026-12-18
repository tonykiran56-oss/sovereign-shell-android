package com.example

import com.example.network.LlmNetworkClient
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun buildPcCommandUrl_normalizesHostAndPath() {
        val client = LlmNetworkClient()
        assertEquals(
            "http://192.168.1.50:8000/api/v1/command",
            client.buildPcCommandUrl("192.168.1.50:8000")
        )
        assertEquals(
            "http://192.168.1.50:8000/api/v1/command",
            client.buildPcCommandUrl("http://192.168.1.50:8000/")
        )
        assertEquals(
            "https://pc.local:8443/api/v1/command",
            client.buildPcCommandUrl("https://pc.local:8443/api/v1/command")
        )
    }
}
