package com.example

import com.example.data.model.CatalogEntry
import com.example.data.model.DriveVideo
import com.example.data.model.SeriesGrouping
import com.example.data.model.ServerFolder
import com.example.data.model.cleanVideoTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesGroupingTest {

    private fun makeVideo(
        id: String,
        rawName: String,
        folderName: String? = null,
        parents: List<String> = emptyList(),
        modifiedTime: String? = "2026-12-10T10:00:00Z"
    ): DriveVideo = DriveVideo(
        id = id,
        rawName = rawName,
        title = cleanVideoTitle(rawName),
        mimeType = "video/mp4",
        sizeBytes = 500_000_000L,
        thumbnailLink = null,
        durationMs = 1_800_000L,
        width = 1920,
        height = 1080,
        modifiedTime = modifiedTime,
        parents = parents,
        folderName = folderName
    )

    @Test
    fun `groupCatalog collapses shuffled Panchayat episodes into one series sorted numerically 1 to 10`() {
        val ep10 = makeVideo("p10", "Panchayat.S01E10.1080p.mkv")
        val ep2 = makeVideo("p2", "Panchayat.S01E02.1080p.mkv")
        val ep1 = makeVideo("p1", "Panchayat.S01E01.1080p.mkv")
        val ep3 = makeVideo("p3", "Panchayat.S01E03.1080p.mkv")
        val movie = makeVideo("m1", "Inception.2010.1080p.mkv")

        val entries = SeriesGrouping.groupCatalog(listOf(ep10, ep2, movie, ep1, ep3))

        assertEquals(2, entries.size)
        val series = entries.filterIsInstance<CatalogEntry.Series>().single().group
        assertEquals("Panchayat", series.title)
        assertEquals(1, series.seasonCount)
        assertEquals(4, series.episodeCount)
        assertEquals(listOf(1, 2, 3, 10), series.episodes.map { it.episodeNumber })
        assertEquals(listOf("p1", "p2", "p3", "p10"), series.episodes.map { it.video.id })

        val singleMovie = entries.filterIsInstance<CatalogEntry.Movie>().single()
        assertEquals("m1", singleMovie.video.id)
    }

    @Test
    fun `groupCatalog merges multiple seasons of Panchayat regardless of release year tag`() {
        val s2e2 = makeVideo("s2e2", "Panchayat.S02E02.WEB-DL.mkv")
        val s1e1 = makeVideo("s1e1", "Panchayat.2020.S01E01.1080p.mkv")
        val s2e1 = makeVideo("s2e1", "Panchayat.S02E01.WEB-DL.mkv")
        val s1e2 = makeVideo("s1e2", "Panchayat.2020.S01E02.1080p.mkv")

        val entries = SeriesGrouping.groupCatalog(listOf(s2e2, s1e1, s2e1, s1e2))

        assertEquals(1, entries.size)
        val series = (entries.single() as CatalogEntry.Series).group
        assertEquals("Panchayat", series.title)
        assertEquals(listOf(1, 2), series.seasonNumbers)
        assertEquals(
            listOf(1 to 1, 1 to 2, 2 to 1, 2 to 2),
            series.episodes.map { it.seasonNumber to it.episodeNumber }
        )
    }

    @Test
    fun `groupCatalog handles folder-based Panchayat episodes with Episode Ep 1x and leading number formats`() {
        val folders = listOf(
            ServerFolder(id = "f_panchayat", folderId = "f_panchayat", name = "Panchayat", parentId = "root"),
            ServerFolder(id = "f_s2", folderId = "f_s2", name = "Season 2", parentId = "f_panchayat")
        )
        val ep3 = makeVideo("v3", "Episode 3.mp4", folderName = "Panchayat", parents = listOf("f_panchayat"))
        val ep1 = makeVideo("v1", "Episode 1 - Abhishek.mp4", folderName = "Panchayat", parents = listOf("f_panchayat"))
        val ep2 = makeVideo("v2", "02 - Gram Panchayat.mkv", folderName = "Panchayat", parents = listOf("f_panchayat"))
        val s2e1 = makeVideo("v4", "1.mkv", folderName = "Season 2", parents = listOf("f_s2"))

        val entries = SeriesGrouping.groupCatalog(listOf(ep3, ep1, ep2, s2e1), folders)

        assertEquals(1, entries.size)
        val series = (entries.single() as CatalogEntry.Series).group
        assertEquals("Panchayat", series.title)
        assertEquals(listOf(1, 2), series.seasonNumbers)
        assertEquals(listOf(1, 2, 3), series.seasons[1]?.map { it.episodeNumber })
        assertEquals(listOf(1), series.seasons[2]?.map { it.episodeNumber })
    }

    @Test
    fun `groupCatalog handles plain trailing numbers like Panchayat 1 Panchayat 2 Panchayat 3`() {
        val v3 = makeVideo("p3", "Panchayat 3.mp4")
        val v1 = makeVideo("p1", "Panchayat 1.mp4")
        val v2 = makeVideo("p2", "Panchayat 2.mp4")

        val entries = SeriesGrouping.groupCatalog(listOf(v3, v1, v2))

        assertEquals(1, entries.size)
        val series = (entries.single() as CatalogEntry.Series).group
        assertEquals("Panchayat", series.title)
        assertEquals(listOf(1, 2, 3), series.episodes.map { it.episodeNumber })
        assertEquals(listOf("p1", "p2", "p3"), series.episodes.map { it.video.id })
    }

    @Test
    fun `sortVideosForFolderDisplay orders episodes numerically 1 2 10`() {
        val ep10 = makeVideo("e10", "Panchayat Ep 10.mkv", folderName = "Panchayat")
        val ep2 = makeVideo("e2", "Panchayat Ep 2.mkv", folderName = "Panchayat")
        val ep1 = makeVideo("e1", "Panchayat Ep 1.mkv", folderName = "Panchayat")

        val sorted = SeriesGrouping.sortVideosForFolderDisplay(listOf(ep10, ep2, ep1))

        assertTrue(sorted.size == 3)
        assertEquals(listOf("e1", "e2", "e10"), sorted.map { it.id })
    }
}
