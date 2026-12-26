package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.DownloadManager
import com.example.data.repository.PodcastBackupFirestoreDto
import com.example.ui.screens.decodeNavArg
import com.example.ui.screens.encodeNavArg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    assertEquals("LydraCast", appName)
  }

  @Test
  fun `buildSafeFileName sanitizes URL-based RSS GUIDs`() {
    val guid = "https://feeds.megaphone.fm/episode/1234?token=abc/def"
    val fileName = DownloadManager.buildSafeFileName(guid)
    assertFalse(fileName.contains("/"))
    assertFalse(fileName.contains("?"))
    assertFalse(fileName.contains(":"))
    assertTrue(fileName.startsWith("episode_"))
    assertTrue(fileName.endsWith(".mp3"))
  }

  @Test
  fun `encodeNavArg and decodeNavArg preserve URLs with slashes and queries`() {
    val feedUrl = "https://anchor.fm/s/103807178/podcast/rss?foo=bar&baz=1"
    val encoded = encodeNavArg(feedUrl)
    assertFalse(encoded.contains("/"))
    assertEquals(feedUrl, decodeNavArg(encoded))
  }

  @Test
  fun `PodcastBackupFirestoreDto roundtrips to domain safely`() {
    val dto = PodcastBackupFirestoreDto(
      subscribedPodcastIds = listOf("https://anchor.fm/s/test/podcast/rss"),
      likedEpisodeIds = listOf("ep-1"),
      streakDays = 4
    )
    val domain = dto.toBackup()
    assertEquals(listOf("https://anchor.fm/s/test/podcast/rss"), domain.subscribedPodcastIds)
    assertEquals(listOf("ep-1"), domain.likedEpisodeIds)
    assertEquals(4, domain.streakDays)
  }

  @Test
  fun `PodcastChannel displayImageUrl falls back to rssImageUrl when imageUrl is blank`() {
    val channelFromRss = com.example.data.database.PodcastChannel(
      feedUrl = "https://example.com/rss",
      title = "Demo Show",
      description = "Desc",
      imageUrl = "",
      rssImageUrl = "https://cdn.example.com/cover.jpg",
      category = "Tecnologia"
    )
    assertEquals("https://cdn.example.com/cover.jpg", channelFromRss.displayImageUrl)

    val channelWithSheetImage = channelFromRss.copy(imageUrl = "https://sheet.example.com/custom.jpg")
    assertEquals("https://sheet.example.com/custom.jpg", channelWithSheetImage.displayImageUrl)
  }

  @Test
  fun `RssParser extracts channel artwork from itunes image and preserves rssImageUrl`() {
    val xml = """
      <?xml version="1.0" encoding="UTF-8"?>
      <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
        <channel>
          <title>Podcast Teste</title>
          <description>Descrição do canal</description>
          <itunes:image href="http://cdn.example.com/art.png" />
          <item>
            <title>Ep 1</title>
            <enclosure url="https://cdn.example.com/ep1.mp3" type="audio/mpeg" />
          </item>
        </channel>
      </rss>
    """.trimIndent()

    val result = com.example.data.rss.RssParser().parseResult(xml, "https://example.com/rss")
    assertEquals("https://cdn.example.com/art.png", result.channel.rssImageUrl)
    assertEquals("https://cdn.example.com/art.png", result.channel.displayImageUrl)
    assertEquals(1, result.episodes.size)
  }
}
