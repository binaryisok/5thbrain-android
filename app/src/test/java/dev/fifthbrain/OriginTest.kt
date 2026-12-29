package dev.fifthbrain

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import org.junit.Assert.*
import org.junit.Test

class OriginTest {
    @Test
    fun restrictsCleartextAndMatchesTutorTransport() {
        assertTrue(validServer(BuildConfig.API_BASE_URL))
        assertFalse(validServer("http://example.invalid"))
        assertFalse(validServer("http://10.0.2.2.example.invalid:8080"))
        HttpClient(MockEngine { error("unexpected request") }).use {
            assertEquals(
                "ws://10.0.2.2:8080/v1/tutor",
                Backend(it, "http://10.0.2.2:8080").tutorUrl,
            )
            assertEquals(
                "wss://example.invalid/v1/tutor",
                Backend(it, "https://example.invalid").tutorUrl,
            )
        }
    }
}
