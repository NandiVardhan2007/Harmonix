package com.nandu.harmonix.utils

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class ExportDirectoryUtilsTest {

  @Test
  fun parseDocumentTreeDisplayNameFormatsCommonStorageRoots() {
    assertEquals(
      "Internal storage / Music / Harmonix",
      ExportDirectoryUtils.parseDocumentTreeDisplayName("primary:Music/Harmonix"),
    )
    assertEquals(
      "Documents / Exports",
      ExportDirectoryUtils.parseDocumentTreeDisplayName("home:Exports"),
    )
    assertEquals(
      "Internal storage",
      ExportDirectoryUtils.parseDocumentTreeDisplayName("primary:"),
    )
    assertEquals(
      "SDCARD / Music",
      ExportDirectoryUtils.parseDocumentTreeDisplayName("SDCARD:Music"),
    )
    assertNull(ExportDirectoryUtils.parseDocumentTreeDisplayName(""))
  }

  @Test
  fun parseIdSetAndRemoveIdFromCsvHandleWhitespaceAndTargetRemoval() {
    val raw = " song1, song2 , ,song3 "
    assertEquals(setOf("song1", "song2", "song3"), ExportDirectoryUtils.parseIdSet(raw))
    assertEquals("song1,song3", ExportDirectoryUtils.removeIdFromCsv(raw, "song2"))
    assertEquals("", ExportDirectoryUtils.removeIdFromCsv("song1", "song1"))
  }

  @Test
  fun hasValidExportDirectoryAccessAndDisplaySupportFileUris() {
    val context = RuntimeEnvironment.getApplication()
    val tempDir = File(context.cacheDir, "export_dir_test_${System.currentTimeMillis()}").apply {
      mkdirs()
    }
    try {
      val uriString = tempDir.toURI().toString()
      assertTrue(ExportDirectoryUtils.hasValidExportDirectoryAccess(context, uriString))
      assertEquals(tempDir.name, ExportDirectoryUtils.formatExportDirectoryDisplay(context, uriString))
      assertFalse(ExportDirectoryUtils.hasValidExportDirectoryAccess(context, ""))
    } finally {
      tempDir.deleteRecursively()
    }
  }
}
