package com.example

import com.example.core.player.ActiveEpisodeSnapshotDto
import com.example.core.player.PlaybackHandoffPlanner
import com.example.data.database.PodcastEpisode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CrossDeviceHandoffTest {

    private fun sampleEpisode(
        id: String = "ep_x",
        title: String = "Episódio X",
        durationMs: Long = 1_800_000L
    ) = PodcastEpisode(
        id = id,
        title = title,
        description = "Descrição de teste",
        creatorName = "LydraCast Studio",
        creatorAvatar = "https://example.com/art.jpg",
        topic = "Tecnologia",
        audioUrl = "https://example.com/audio.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "30:00",
        fullDurationMs = durationMs,
        cutDuration = "30:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        feedUrl = "https://example.com/rss.xml"
    )

    @Test
    fun formatPlaybackTime_formatsMinutesAndHoursCorrectly() {
        assertEquals("14:32", PlaybackHandoffPlanner.formatPlaybackTime(872_000L))
        assertEquals("00:05", PlaybackHandoffPlanner.formatPlaybackTime(5_000L))
        assertEquals("1:05:09", PlaybackHandoffPlanner.formatPlaybackTime(3_909_000L))
        assertEquals("00:00", PlaybackHandoffPlanner.formatPlaybackTime(-500L))
    }

    @Test
    fun buildBannerMessage_matchesExpectedPortugueseFormat() {
        val message = PlaybackHandoffPlanner.buildBannerMessage(
            episodeTitle = "Episódio X",
            positionMs = 872_000L
        )
        assertEquals("Continuar Episódio X aos 14:32 ouvido no outro dispositivo", message)
    }

    @Test
    fun evaluateCandidate_returnsCandidate_whenPlayedOnAnotherDevice() {
        val ep = sampleEpisode()
        val candidate = PlaybackHandoffPlanner.evaluateCandidate(
            remoteEpisodeId = ep.id,
            remotePositionMs = 872_000L,
            remoteDeviceId = "dev_other_phone",
            remoteDeviceName = "Pixel 9",
            remotePlaybackUpdatedAtMs = 20_000L,
            remoteBackupUpdatedAtMs = 20_000L,
            remoteEpisodeSnapshot = null,
            resolvedEpisode = ep,
            completedEpisodeIds = emptySet(),
            localDeviceId = "dev_current_tablet",
            localLastPlaybackEpisodeId = null,
            localLastPlaybackPositionMs = null,
            localLastPlaybackUpdatedAtMs = null,
            currentlyPlayingEpisodeId = null,
            isCurrentlyPlayingLocally = false,
            dismissedSignature = null
        )

        assertNotNull(candidate)
        assertEquals("ep_x", candidate?.episodeId)
        assertEquals("Episódio X", candidate?.episodeTitle)
        assertEquals(872_000L, candidate?.positionMs)
        assertEquals("Pixel 9", candidate?.sourceDeviceName)
    }

    @Test
    fun evaluateCandidate_fallsBackToSnapshot_whenEpisodeNotYetInLocalDb() {
        val snapshot = ActiveEpisodeSnapshotDto.fromEpisode(sampleEpisode()).toPodcastEpisode(872_000L)
        val candidate = PlaybackHandoffPlanner.evaluateCandidate(
            remoteEpisodeId = "ep_x",
            remotePositionMs = 872_000L,
            remoteDeviceId = "dev_other",
            remoteDeviceName = "Galaxy S25",
            remotePlaybackUpdatedAtMs = 50_000L,
            remoteBackupUpdatedAtMs = 50_000L,
            remoteEpisodeSnapshot = snapshot,
            resolvedEpisode = null,
            completedEpisodeIds = emptySet(),
            localDeviceId = "dev_local",
            localLastPlaybackEpisodeId = "ep_old",
            localLastPlaybackPositionMs = 10_000L,
            localLastPlaybackUpdatedAtMs = 10_000L,
            currentlyPlayingEpisodeId = null,
            isCurrentlyPlayingLocally = false,
            dismissedSignature = null
        )

        assertNotNull(candidate)
        assertEquals("Episódio X", candidate?.episodeTitle)
        assertEquals("https://example.com/audio.mp3", candidate?.episodeSnapshot?.audioUrl)
    }

    @Test
    fun evaluateCandidate_returnsNull_forSameDeviceOrDismissedOrCompletedOrFinished() {
        val ep = sampleEpisode(durationMs = 900_000L)

        // Same device
        assertNull(
            PlaybackHandoffPlanner.evaluateCandidate(
                remoteEpisodeId = ep.id,
                remotePositionMs = 872_000L,
                remoteDeviceId = "dev_same",
                remoteDeviceName = "Pixel 9",
                remotePlaybackUpdatedAtMs = 20_000L,
                remoteBackupUpdatedAtMs = 20_000L,
                remoteEpisodeSnapshot = null,
                resolvedEpisode = ep,
                completedEpisodeIds = emptySet(),
                localDeviceId = "dev_same",
                localLastPlaybackEpisodeId = null,
                localLastPlaybackPositionMs = null,
                localLastPlaybackUpdatedAtMs = null,
                currentlyPlayingEpisodeId = null,
                isCurrentlyPlayingLocally = false,
                dismissedSignature = null
            )
        )

        // Completed episode
        assertNull(
            PlaybackHandoffPlanner.evaluateCandidate(
                remoteEpisodeId = ep.id,
                remotePositionMs = 872_000L,
                remoteDeviceId = "dev_other",
                remoteDeviceName = "Pixel 9",
                remotePlaybackUpdatedAtMs = 20_000L,
                remoteBackupUpdatedAtMs = 20_000L,
                remoteEpisodeSnapshot = null,
                resolvedEpisode = ep,
                completedEpisodeIds = setOf(ep.id),
                localDeviceId = "dev_local",
                localLastPlaybackEpisodeId = null,
                localLastPlaybackPositionMs = null,
                localLastPlaybackUpdatedAtMs = null,
                currentlyPlayingEpisodeId = null,
                isCurrentlyPlayingLocally = false,
                dismissedSignature = null
            )
        )

        // Near end of episode (895s of 900s)
        assertNull(
            PlaybackHandoffPlanner.evaluateCandidate(
                remoteEpisodeId = ep.id,
                remotePositionMs = 895_000L,
                remoteDeviceId = "dev_other",
                remoteDeviceName = "Pixel 9",
                remotePlaybackUpdatedAtMs = 20_000L,
                remoteBackupUpdatedAtMs = 20_000L,
                remoteEpisodeSnapshot = null,
                resolvedEpisode = ep,
                completedEpisodeIds = emptySet(),
                localDeviceId = "dev_local",
                localLastPlaybackEpisodeId = null,
                localLastPlaybackPositionMs = null,
                localLastPlaybackUpdatedAtMs = null,
                currentlyPlayingEpisodeId = null,
                isCurrentlyPlayingLocally = false,
                dismissedSignature = null
            )
        )

        // Dismissed signature
        assertNull(
            PlaybackHandoffPlanner.evaluateCandidate(
                remoteEpisodeId = ep.id,
                remotePositionMs = 872_000L,
                remoteDeviceId = "dev_other",
                remoteDeviceName = "Pixel 9",
                remotePlaybackUpdatedAtMs = 20_000L,
                remoteBackupUpdatedAtMs = 20_000L,
                remoteEpisodeSnapshot = null,
                resolvedEpisode = ep,
                completedEpisodeIds = emptySet(),
                localDeviceId = "dev_local",
                localLastPlaybackEpisodeId = null,
                localLastPlaybackPositionMs = null,
                localLastPlaybackUpdatedAtMs = null,
                currentlyPlayingEpisodeId = null,
                isCurrentlyPlayingLocally = false,
                dismissedSignature = "${ep.id}:dev_other:20000"
            )
        )

        // Local device played more recently
        assertNull(
            PlaybackHandoffPlanner.evaluateCandidate(
                remoteEpisodeId = ep.id,
                remotePositionMs = 872_000L,
                remoteDeviceId = "dev_other",
                remoteDeviceName = "Pixel 9",
                remotePlaybackUpdatedAtMs = 20_000L,
                remoteBackupUpdatedAtMs = 20_000L,
                remoteEpisodeSnapshot = null,
                resolvedEpisode = ep,
                completedEpisodeIds = emptySet(),
                localDeviceId = "dev_local",
                localLastPlaybackEpisodeId = ep.id,
                localLastPlaybackPositionMs = 880_000L,
                localLastPlaybackUpdatedAtMs = 25_000L,
                currentlyPlayingEpisodeId = null,
                isCurrentlyPlayingLocally = false,
                dismissedSignature = null
            )
        )
    }
}
