package com.nandu.harmonix.data.backend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HarmonixCloudSyncParsingTest {
  @Test
  fun parseLibraryJson_handlesNullDocAndNullNestedFieldsSafely() {
    val emptyResponse = """{"updatedAt":0,"revision":0,"doc":null}"""
    val parsed = HarmonixCloudSyncRepository.parseLibraryJson(emptyResponse)
    assertEquals(0L, HarmonixCloudSyncRepository.optLong(parsed["revision"]))
    assertNull(HarmonixCloudSyncRepository.optObj(parsed["doc"]))

    val nullableNested =
      """{"revision":123,"doc":{"likes":null,"playlists":[{"id":"p1","name":"Mix","tracks":null}],"preferences":null,"tombstones":null}}"""
    val parsed2 = HarmonixCloudSyncRepository.parseLibraryJson(nullableNested)
    val doc = HarmonixCloudSyncRepository.optObj(parsed2["doc"])!!
    assertEquals(0, HarmonixCloudSyncRepository.optArr(doc["likes"]).size)
    assertEquals(1, HarmonixCloudSyncRepository.optArr(doc["playlists"]).size)
    assertNull(HarmonixCloudSyncRepository.optObj(doc["preferences"]))
    assertEquals(0, HarmonixCloudSyncRepository.optArr(doc["tombstones"]).size)
  }
}
