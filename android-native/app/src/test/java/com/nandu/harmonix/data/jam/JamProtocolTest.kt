package com.nandu.harmonix.data.jam

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JamProtocolTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    @Test
    fun testParseJamCodeFromDifferentFormats() {
        assertEquals("ABCD12", parseJamCode("ABCD12"))
        assertEquals("ABCD12", parseJamCode("  abcd12  "))
        assertEquals("WXYZ99", parseJamCode("harmonix://jam?code=wxyz99"))
        assertEquals("WXYZ99", parseJamCode("https://harmonix.app/jam?code=WXYZ99&user=alice"))
        assertEquals("ROOM42", parseJamCode("code=room42#hash"))
    }

    @Test
    fun testEnvelopeSerializationRoundtrip() {
        val createReq = CreateRoomRequest(name = "DJ Harmonix", roomMode = JamProtocolConstants.MODE_COLLABORATIVE)
        val payloadEl = json.encodeToJsonElement(createReq)
        val envelope = JamEnvelope(type = JamProtocolConstants.MSG_CREATE_ROOM, payload = payloadEl)

        val serialized = json.encodeToString(JamEnvelope.serializer(), envelope)
        assertTrue(serialized.contains("create_room"))
        assertTrue(serialized.contains("DJ Harmonix"))

        val parsed = json.decodeFromString(JamEnvelope.serializer(), serialized)
        assertEquals(JamProtocolConstants.MSG_CREATE_ROOM, parsed.type)
        assertNotNull(parsed.payload)
    }

    @Test
    fun testPlaybackActionSerialization() {
        val action = PlaybackActionPayload(
            action = JamProtocolConstants.ACTION_CHANGE_TRACK,
            track = TrackInfoPayload(
                id = "track_123",
                title = "Starboy",
                artist = "The Weeknd",
                album = "Starboy",
                artworkUrl = "https://images.example.com/starboy.jpg",
                durationMs = 230000L,
            ),
            positionMs = 45000L,
            isPlaying = true,
        )

        val serialized = json.encodeToString(PlaybackActionPayload.serializer(), action)
        val deserialized = json.decodeFromString(PlaybackActionPayload.serializer(), serialized)

        assertEquals("track_123", deserialized.track?.id)
        assertEquals("Starboy", deserialized.track?.title)
        assertEquals(45000L, deserialized.positionMs)
        assertTrue(deserialized.isPlaying)
    }

    @Test
    fun testQueueUpdateRequestSerialization() {
        val req = QueueUpdateRequest(
            queue = listOf(
                TrackInfoPayload(id = "1", title = "Song A", artist = "Artist A"),
                TrackInfoPayload(id = "2", title = "Song B", artist = "Artist B"),
            )
        )

        val serialized = json.encodeToString(QueueUpdateRequest.serializer(), req)
        val deserialized = json.decodeFromString(QueueUpdateRequest.serializer(), serialized)

        assertEquals(2, deserialized.queue.size)
        assertEquals("Song B", deserialized.queue[1].title)
    }
}
