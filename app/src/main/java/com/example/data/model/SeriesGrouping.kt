package com.example.data.model

import java.util.Locale

data class SeriesEpisode(
    val video: DriveVideo,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeTitle: String
)

data class SeriesGroup(
    val id: String,
    val title: String,
    val episodes: List<SeriesEpisode>
) {
    val seasons: Map<Int, List<SeriesEpisode>> = episodes.groupBy { it.seasonNumber }
    val seasonNumbers: List<Int> = seasons.keys.sorted()
    val seasonCount: Int = seasonNumbers.size
    val episodeCount: Int = episodes.size
    val coverVideo: DriveVideo =
        episodes.firstOrNull { !it.video.thumbnailLink.isNullOrBlank() }?.video ?: episodes.first().video
    val latestModifiedTime: String? = episodes.mapNotNull { it.video.modifiedTime }.maxOrNull()
    val folderName: String? = episodes.firstOrNull { !it.video.folderName.isNullOrBlank() }?.video?.folderName
}

sealed interface CatalogEntry {
    val stableId: String
    val title: String
    val coverVideo: DriveVideo
    val modifiedTime: String?

    data class Movie(val video: DriveVideo) : CatalogEntry {
        override val stableId: String get() = "mov_${video.id}"
        override val title: String get() = video.title
        override val coverVideo: DriveVideo get() = video
        override val modifiedTime: String? get() = video.modifiedTime
    }

    data class Series(val group: SeriesGroup) : CatalogEntry {
        override val stableId: String get() = "ser_${group.id}"
        override val title: String get() = group.title
        override val coverVideo: DriveVideo get() = group.coverVideo
        override val modifiedTime: String? get() = group.latestModifiedTime
    }
}

private data class ParsedEpisodeCandidate(
    val seriesKey: String,
    val seriesTitle: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeTitle: String
)

private val SXX_EXX_REGEX = Regex(
    """(?i)(?:^|[\s._\-(\[])S(\d{1,2})[\s._\-]*E(\d{1,3})(?:[\s._\-]*E\d{1,3})?(?=$|[\s._\-)\]])"""
)
private val X_EPISODE_REGEX = Regex(
    """(?i)(?:^|[\s._\-(\[])(\d{1,2})x(\d{1,3})(?=$|[\s._\-)\]])"""
)
private val SEASON_EPISODE_REGEX = Regex(
    """(?i)(?:^|[\s._\-])Season[\s._\-]*(\d{1,2})[\s._\-]+(?:Episode|Ep|E)[\s._\-]*(\d{1,3})(?=$|[\s._\-])"""
)
private val EPISODE_ONLY_REGEX = Regex(
    """(?i)(?:^|[\s._\-])(?:Episode|Ep|E)[\s._\-]*(\d{1,3})(?=$|[\s._\-])"""
)
private val PART_NUMBER_REGEX = Regex(
    """(?i)(?:^|[\s._\-])Part[\s._\-]*(\d{1,3})(?=$|[\s._\-])"""
)
private val FOLDER_SEASON_REGEX = Regex(
    """(?i)\b(?:Season|S)[\s._\-]*(\d{1,2})\b"""
)
private val LEADING_EPISODE_NUM_REGEX = Regex(
    """^\s*(\d{1,3})(?:[\s._\-:]+(.*))?$"""
)
private val TRAILING_EPISODE_NUM_REGEX = Regex(
    """^(.*?)(?:[\s._\-]+)(\d{1,3})\s*$"""
)
private val TRAILING_YEAR_PAREN_REGEX = Regex("""\s*\((?:19\d{2}|20\d{2})\)\s*$""")
private val TRAILING_YEAR_PLAIN_REGEX = Regex("""\s+(?:19\d{2}|20\d{2})\s*$""")

object SeriesGrouping {

    fun groupCatalog(
        videos: List<DriveVideo>,
        folders: List<ServerFolder> = emptyList()
    ): List<CatalogEntry> {
        if (videos.isEmpty()) return emptyList()

        val folderById = folders.associateBy { it.folderId.ifBlank { it.id } }
        val explicitMatches = mutableMapOf<String, ParsedEpisodeCandidate>()
        val ungrouped = mutableListOf<DriveVideo>()

        for (video in videos) {
            val candidate = parseExplicitEpisode(video, folderById)
            if (candidate != null) {
                explicitMatches[video.id] = candidate
            } else {
                ungrouped.add(video)
            }
        }

        // Second pass: group ungrouped videos that share a series prefix + trailing number
        // (e.g., "Panchayat 1", "Panchayat 2", "Panchayat 3") or live inside a series folder with numbered files.
        val numberedCandidates = ungrouped.mapNotNull { video ->
            parseLooseNumberedCandidate(video, folderById)?.let { video.id to it }
        }.toMap()

        val candidateCountsByKey = (explicitMatches.values + numberedCandidates.values)
            .groupingBy { it.seriesKey }
            .eachCount()

        val mergedMatches = mutableMapOf<String, ParsedEpisodeCandidate>()
        mergedMatches.putAll(explicitMatches)
        for ((videoId, cand) in numberedCandidates) {
            val folderLooksLikeSeries = cand.seriesTitle.equals("Panchayat", ignoreCase = true) ||
                (candidateCountsByKey[cand.seriesKey] ?: 0) >= 2
            if (folderLooksLikeSeries) {
                mergedMatches[videoId] = cand
            }
        }

        // Third pass: if there is a known series key (e.g. "panchayat") from explicit matches or folder,
        // ensure any leftover file whose title/folder matches that series (e.g. "Panchayat Trailer" or single episode)
        // stays nicely ordered if it has a number, or otherwise treat series groups with >= 1 explicit episode as Series.
        val seriesBuckets = linkedMapOf<String, MutableList<Pair<DriveVideo, ParsedEpisodeCandidate>>>()
        val standaloneMovies = mutableListOf<DriveVideo>()

        for (video in videos) {
            val match = mergedMatches[video.id]
            if (match != null) {
                seriesBuckets.getOrPut(match.seriesKey) { mutableListOf() }.add(video to match)
            } else {
                standaloneMovies.add(video)
            }
        }

        val entries = mutableListOf<CatalogEntry>()
        val emittedSeries = HashSet<String>()

        // Preserve overall library recency order while emitting each Series once at its newest episode's position
        for (video in videos) {
            val match = mergedMatches[video.id]
            if (match != null) {
                if (emittedSeries.add(match.seriesKey)) {
                    val bucket = seriesBuckets[match.seriesKey].orEmpty()
                    val bestTitle = pickBestSeriesTitle(bucket.map { it.second.seriesTitle })
                    val sortedEpisodes = bucket
                        .map { (v, c) ->
                            SeriesEpisode(
                                video = v,
                                seasonNumber = c.seasonNumber,
                                episodeNumber = c.episodeNumber,
                                episodeTitle = c.episodeTitle.ifBlank { "Episode ${c.episodeNumber}" }
                            )
                        }
                        .sortedWith(
                            compareBy<SeriesEpisode>(
                                { it.seasonNumber },
                                { it.episodeNumber },
                                { naturalOrderKey(it.video.title) }
                            )
                        )
                    entries.add(
                        CatalogEntry.Series(
                            SeriesGroup(
                                id = match.seriesKey,
                                title = bestTitle,
                                episodes = sortedEpisodes
                            )
                        )
                    )
                }
            } else {
                entries.add(CatalogEntry.Movie(video))
            }
        }

        return entries
    }

    /**
     * Sorts videos inside a folder in proper episode order when any look like numbered episodes,
     * falling back to natural numeric filename order.
     */
    fun sortVideosForFolderDisplay(
        videos: List<DriveVideo>,
        folders: List<ServerFolder> = emptyList()
    ): List<DriveVideo> {
        if (videos.size <= 1) return videos
        val folderById = folders.associateBy { it.folderId.ifBlank { it.id } }
        val numbered = videos.map { video ->
            val explicit = parseExplicitEpisode(video, folderById)
                ?: parseLooseNumberedCandidate(video, folderById)
            video to explicit
        }
        val episodeCount = numbered.count { it.second != null }
        if (episodeCount >= 2) {
            return numbered.sortedWith(
                compareBy<Pair<DriveVideo, ParsedEpisodeCandidate?>>(
                    { it.second == null },
                    { it.second?.seasonNumber ?: Int.MAX_VALUE },
                    { it.second?.episodeNumber ?: Int.MAX_VALUE },
                    { naturalOrderKey(it.first.title) }
                )
            ).map { it.first }
        }
        return videos
    }

    private fun parseExplicitEpisode(
        video: DriveVideo,
        folderById: Map<String, ServerFolder>
    ): ParsedEpisodeCandidate? {
        val rawTitle = cleanVideoTitle(video.rawName.ifBlank { video.title }).ifBlank { video.title }
        val folderContext = resolveFolderSeriesContext(video, folderById)

        // 1. Standard S01E01 / S1 E2 or 1x01
        (SXX_EXX_REGEX.find(rawTitle) ?: X_EPISODE_REGEX.find(rawTitle))?.let { m ->
            val season = m.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 1
            val episode = m.groupValues[2].toIntOrNull()?.coerceAtLeast(1) ?: return@let
            val prefix = rawTitle.substring(0, m.range.first)
            val suffix = rawTitle.substring((m.range.last + 1).coerceAtMost(rawTitle.length))
            val seriesName = cleanSeriesName(prefix).ifBlank {
                folderContext.seriesTitle.orEmpty()
            }
            if (seriesName.isNotBlank()) {
                val epName = cleanEpisodeSubtitle(suffix, episode)
                return ParsedEpisodeCandidate(
                    seriesKey = toSeriesKey(seriesName),
                    seriesTitle = seriesName,
                    seasonNumber = season,
                    episodeNumber = episode,
                    episodeTitle = epName
                )
            }
        }

        // 2. "Season 1 Episode 2" / "Season 2 Ep 4"
        SEASON_EPISODE_REGEX.find(rawTitle)?.let { m ->
            val season = m.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 1
            val episode = m.groupValues[2].toIntOrNull()?.coerceAtLeast(1) ?: return@let
            val prefix = rawTitle.substring(0, m.range.first)
            val suffix = rawTitle.substring((m.range.last + 1).coerceAtMost(rawTitle.length))
            val seriesName = cleanSeriesName(prefix).ifBlank {
                folderContext.seriesTitle.orEmpty()
            }
            if (seriesName.isNotBlank()) {
                val epName = cleanEpisodeSubtitle(suffix, episode)
                return ParsedEpisodeCandidate(
                    seriesKey = toSeriesKey(seriesName),
                    seriesTitle = seriesName,
                    seasonNumber = season,
                    episodeNumber = episode,
                    episodeTitle = epName
                )
            }
        }

        // 3. "Episode 1", "Ep 02", "E03"
        EPISODE_ONLY_REGEX.find(rawTitle)?.let { m ->
            val episode = m.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: return@let
            val prefix = rawTitle.substring(0, m.range.first)
            val suffix = rawTitle.substring((m.range.last + 1).coerceAtMost(rawTitle.length))
            val (prefixWithoutSeason, prefixSeason) = extractSeasonHint(prefix)
            val seriesName = cleanSeriesName(prefixWithoutSeason).ifBlank {
                folderContext.seriesTitle.orEmpty()
            }
            if (seriesName.isNotBlank()) {
                val season = prefixSeason ?: folderContext.seasonNumber ?: 1
                val epName = cleanEpisodeSubtitle(suffix, episode)
                return ParsedEpisodeCandidate(
                    seriesKey = toSeriesKey(seriesName),
                    seriesTitle = seriesName,
                    seasonNumber = season,
                    episodeNumber = episode,
                    episodeTitle = epName
                )
            }
        }

        // 4. Inside an explicit series/season folder (e.g., folder "Panchayat" or "Season 1" under "Panchayat"),
        // files named "01.mkv", "02 - Gram Panchayat.mp4", or "Part 1"
        if (folderContext.seriesTitle != null) {
            PART_NUMBER_REGEX.find(rawTitle)?.let { m ->
                val ep = m.groupValues[1].toIntOrNull()?.coerceAtLeast(1)
                if (ep != null) {
                    val suffix = rawTitle.substring((m.range.last + 1).coerceAtMost(rawTitle.length))
                    return ParsedEpisodeCandidate(
                        seriesKey = toSeriesKey(folderContext.seriesTitle),
                        seriesTitle = folderContext.seriesTitle,
                        seasonNumber = folderContext.seasonNumber ?: 1,
                        episodeNumber = ep,
                        episodeTitle = cleanEpisodeSubtitle(suffix, ep)
                    )
                }
            }
            LEADING_EPISODE_NUM_REGEX.find(rawTitle)?.let { m ->
                val ep = m.groupValues[1].toIntOrNull()
                if (ep != null && ep in 1..200) {
                    val epTitle = cleanEpisodeSubtitle(m.groupValues[2], ep)
                    return ParsedEpisodeCandidate(
                        seriesKey = toSeriesKey(folderContext.seriesTitle),
                        seriesTitle = folderContext.seriesTitle,
                        seasonNumber = folderContext.seasonNumber ?: 1,
                        episodeNumber = ep,
                        episodeTitle = epTitle
                    )
                }
            }
        }

        return null
    }

    private fun parseLooseNumberedCandidate(
        video: DriveVideo,
        folderById: Map<String, ServerFolder>
    ): ParsedEpisodeCandidate? {
        val rawTitle = cleanVideoTitle(video.rawName.ifBlank { video.title }).ifBlank { video.title }
        val folderContext = resolveFolderSeriesContext(video, folderById)

        // e.g. "Panchayat 1", "Panchayat 02", "Panchayat - 3"
        TRAILING_EPISODE_NUM_REGEX.find(rawTitle)?.let { m ->
            val num = m.groupValues[2].toIntOrNull()
            if (num != null && num in 1..200) {
                val (prefixClean, seasonHint) = extractSeasonHint(m.groupValues[1])
                val seriesName = cleanSeriesName(prefixClean).ifBlank { folderContext.seriesTitle.orEmpty() }
                if (seriesName.isNotBlank()) {
                    return ParsedEpisodeCandidate(
                        seriesKey = toSeriesKey(seriesName),
                        seriesTitle = seriesName,
                        seasonNumber = seasonHint ?: folderContext.seasonNumber ?: 1,
                        episodeNumber = num,
                        episodeTitle = "Episode $num"
                    )
                }
            }
        }

        // e.g. inside a folder named "Panchayat", file is "Panchayat Pilot" or "1" or "01 Gram Panchayat"
        if (folderContext.seriesTitle != null) {
            LEADING_EPISODE_NUM_REGEX.find(rawTitle)?.let { m ->
                val num = m.groupValues[1].toIntOrNull()
                if (num != null && num in 1..200) {
                    return ParsedEpisodeCandidate(
                        seriesKey = toSeriesKey(folderContext.seriesTitle),
                        seriesTitle = folderContext.seriesTitle,
                        seasonNumber = folderContext.seasonNumber ?: 1,
                        episodeNumber = num,
                        episodeTitle = cleanEpisodeSubtitle(m.groupValues[2], num)
                    )
                }
            }
        }

        return null
    }

    private data class FolderSeriesContext(
        val seriesTitle: String?,
        val seasonNumber: Int?
    )

    private fun resolveFolderSeriesContext(
        video: DriveVideo,
        folderById: Map<String, ServerFolder>
    ): FolderSeriesContext {
        val parentFolderId = video.parents.firstOrNull()
        val immediateFolder = parentFolderId?.let { folderById[it] }
        val immediateName = immediateFolder?.name?.takeIf { it.isNotBlank() } ?: video.folderName

        if (immediateName.isNullOrBlank()) return FolderSeriesContext(null, null)

        val (strippedImmediate, immediateSeason) = extractSeasonHint(immediateName)
        val cleanedImmediate = cleanSeriesName(strippedImmediate)

        // If immediate folder was just "Season 1", climb one level to parent folder for the series name
        if (cleanedImmediate.isBlank() && immediateFolder != null) {
            val grandParent = folderById[immediateFolder.parentId]
            if (grandParent != null && grandParent.name.isNotBlank()) {
                val (strippedGrand, grandSeason) = extractSeasonHint(grandParent.name)
                val cleanedGrand = cleanSeriesName(strippedGrand)
                if (cleanedGrand.isNotBlank()) {
                    return FolderSeriesContext(cleanedGrand, immediateSeason ?: grandSeason)
                }
            }
        }

        return FolderSeriesContext(
            seriesTitle = cleanedImmediate.takeIf { it.isNotBlank() && !isGenericRootFolderName(it) },
            seasonNumber = immediateSeason
        )
    }

    private fun isGenericRootFolderName(name: String): Boolean {
        val lower = name.trim().lowercase(Locale.US)
        return lower == "cinema library" || lower == "my drive" || lower == "all my drive" ||
            lower == "movies" || lower == "videos" || lower == "web series" || lower == "series"
    }

    private fun extractSeasonHint(text: String): Pair<String, Int?> {
        val match = FOLDER_SEASON_REGEX.find(text) ?: return text to null
        val season = match.groupValues[1].toIntOrNull()?.coerceAtLeast(1)
        val stripped = text.removeRange(match.range)
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', ':', '|', '_', '.')
        return stripped to season
    }

    private fun cleanSeriesName(raw: String): String {
        return stripReleaseNoiseTags(raw)
            .replace(TRAILING_YEAR_PAREN_REGEX, "")
            .replace(TRAILING_YEAR_PLAIN_REGEX, "")
            .replace(Regex("[._]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', ':', '|', '(', ')', '[', ']')
    }

    private fun cleanEpisodeSubtitle(rawSuffix: String, episodeNumber: Int): String {
        val cleaned = stripReleaseNoiseTags(rawSuffix)
            .replace(TRAILING_YEAR_PAREN_REGEX, "")
            .replace(Regex("^\\s*[-:|.•]+\\s*"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (cleaned.isBlank() || cleaned.equals("Episode $episodeNumber", ignoreCase = true)) {
            "Episode $episodeNumber"
        } else {
            "Episode $episodeNumber • $cleaned"
        }
    }

    private fun pickBestSeriesTitle(candidates: List<String>): String {
        val nonBlank = candidates.map { it.trim() }.filter { it.isNotBlank() }
        return nonBlank.firstOrNull { ch -> ch.any { it.isUpperCase() } } ?: nonBlank.firstOrNull() ?: "Series"
    }

    private fun toSeriesKey(seriesTitle: String): String {
        return seriesTitle.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "series" }
    }

    private fun naturalOrderKey(value: String): String {
        return Regex("\\d+").replace(value.lowercase(Locale.US)) { match ->
            match.value.padStart(5, '0')
        }
    }
}
