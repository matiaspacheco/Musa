package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("MUSA", appName)
  }

  @Test
  fun `findDuplicates groups matching local tracks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val scanner = com.example.data.local.LocalMusicScanner(context)
    val tracks = listOf(
      com.example.data.model.Track("1", "u1", "Industry Baby", "Lil Nas X", "Montero", 150_000L),
      com.example.data.model.Track("2", "u2", "Industry Baby!", "Lil Nas X", "Montero", 150_500L),
      com.example.data.model.Track("3", "u3", "Don't be lazy", "Artist", "Album", 230_000L)
    )
    val groups = scanner.findDuplicates(tracks)
    assertEquals(1, groups.size)
    assertEquals(2, groups.first().songs.size)
  }
}
