package com.yichao.evilgodxu.feature.metadata

import com.yichao.evilgodxu.core.audio.analysis.ReplayGainMeasurement
import com.yichao.evilgodxu.core.data.metadata.CoverUpdate
import com.yichao.evilgodxu.core.data.metadata.MusicMetadataCache
import com.yichao.evilgodxu.core.data.metadata.TagField
import com.yichao.evilgodxu.core.data.metadata.TrackTagFields
import com.yichao.evilgodxu.core.data.metadata.formatReplayGainDb
import com.yichao.evilgodxu.core.data.metadata.formatReplayGainPeak
import com.yichao.evilgodxu.core.model.LyricLine
import com.yichao.evilgodxu.core.model.LyricReading
import com.yichao.evilgodxu.core.model.MusicTrack
import com.yichao.evilgodxu.feature.metadata.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 元数据页状态持有者：自动落盘、同专辑封面与增益计算 */
@OptIn(ExperimentalCoroutinesApi::class)
class MetadataViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun localTrack(
        id: Long = 1L,
        title: String = "曲目",
        artist: String = "歌手",
        album: String = "专辑",
    ) = MusicTrack(
        id = id,
        path = "/music/$id.flac",
        audioUri = "file:///music/$id.flac",
        title = title,
        artist = artist,
        duration = 1_000L,
        albumId = 0L,
        albumName = album,
    )

    @Test
    fun `目标曲目缺失时直接结束加载态`() = runTest(dispatcher) {
        val environment = FakeMetadataEnvironment()
        val viewModel = MetadataViewModel(FakeMetadataSource(null), environment)
        runCurrent()

        assertFalse(viewModel.uiState.value.editable)
        assertFalse(viewModel.uiState.value.loading)
        assertEquals(0, environment.loadCalls)
    }

    @Test
    fun `本地曲目载入回填标签歌词与封面`() = runTest(dispatcher) {
        val cover = byteArrayOf(1, 2, 3)
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(
                fields = TrackTagFields.build {
                    put(TagField.ARTIST, "标签歌手")
                    put(TagField.LYRICS, "[00:01.000]第一行")
                },
                lyrics = "[00:01.000]第一行",
                cover = cover,
            )
        }
        val track = localTrack(title = "曲目", artist = "内存歌手", album = "")
        val viewModel = MetadataViewModel(FakeMetadataSource(track), environment)
        assertTrue(viewModel.uiState.value.loading)

        runCurrent()

        val state = viewModel.uiState.value
        assertFalse(state.loading)
        assertTrue(state.editable)
        // 标签缺失时回落到曲目内存态
        assertEquals("曲目", state.value(TagField.TITLE))
        assertEquals("标签歌手", state.value(TagField.ARTIST))
        assertEquals("", state.value(TagField.ALBUM))
        assertEquals(1, state.lyricLines.size)
        assertEquals("第一行", state.lyricLines.single().text)
        assertArrayEquals(cover, state.coverBytes!!)
    }

    @Test
    fun `载入中拒绝进入编辑与切换全文`() = runTest(dispatcher) {
        val viewModel = MetadataViewModel(FakeMetadataSource(localTrack()), FakeMetadataEnvironment())

        viewModel.onEditStart(MetadataEditTarget.Field(TagField.TITLE))
        viewModel.onLyricsWholeModeToggle()

        assertNull(viewModel.uiState.value.editing)
        assertFalse(viewModel.uiState.value.lyricsWholeMode)
    }

    @Test
    fun `歌词行进入编辑预填原文草稿，结束编辑收起草稿`() = runTest(dispatcher) {
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(lyrics = "[00:01.000]第一行")
        }
        val viewModel = MetadataViewModel(FakeMetadataSource(localTrack()), environment)
        runCurrent()

        viewModel.onEditStart(MetadataEditTarget.LyricLineAt(0))

        assertEquals(MetadataEditTarget.LyricLineAt(0), viewModel.uiState.value.editing)
        assertEquals("[00:01.000]第一行", viewModel.uiState.value.lyricLineDraft)

        viewModel.onEditEnd()

        assertNull(viewModel.uiState.value.editing)
        assertNull(viewModel.uiState.value.lyricLineDraft)
    }

    @Test
    fun `无效歌词草稿不写回并提示错误`() = runTest(dispatcher) {
        val viewModel = MetadataViewModel(FakeMetadataSource(localTrack()), FakeMetadataEnvironment())
        runCurrent()

        viewModel.onEditStart(MetadataEditTarget.LyricsWhole)
        viewModel.onLyricRawChange("   ")
        viewModel.onEditEnd()

        assertTrue(viewModel.uiState.value.messageIsError)
        assertEquals("str-${R.string.metadata_lyrics_invalid}", viewModel.uiState.value.message)
        assertTrue(viewModel.uiState.value.lyricLines.isEmpty())
        assertNull(viewModel.uiState.value.editing)
    }

    @Test
    fun `翻译行改写立即更新并越界忽略`() = runTest(dispatcher) {
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(lyrics = "[00:01.000]词")
        }
        val viewModel = MetadataViewModel(FakeMetadataSource(localTrack()), environment)
        runCurrent()

        viewModel.onLyricTranslationChange(5, "越界")
        viewModel.onLyricTranslationChange(0, "译文")

        assertEquals("译文", viewModel.uiState.value.lyricLines.single().translation)
    }

    private fun lyricLinesWithExtras(): List<LyricLine> = listOf(
        LyricLine(
            timeMs = 1000L,
            text = "第一句",
            translation = "译文一",
            readings = listOf(LyricReading(text = "第一句", reading = "dì yī jù")),
        ),
        LyricLine(timeMs = 2000L, text = "第二句", translation = "译文二", reading = "dì èr jù"),
    )

    @Test
    fun `删除全部歌词清空歌词行并以空串落盘`() = runTest(dispatcher) {
        val original = lyricLinesWithExtras()
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(lyrics = MusicMetadataCache.encodeLyrics(original))
        }
        val source = FakeMetadataSource(localTrack())
        val viewModel = MetadataViewModel(source, environment)
        runCurrent()
        assertEquals(2, viewModel.uiState.value.lyricLines.size)

        viewModel.onLyricsDelete()

        assertTrue(viewModel.uiState.value.lyricLines.isEmpty())
        assertFalse(viewModel.uiState.value.lyricsUnparsable)
        assertNull(viewModel.uiState.value.editing)
        assertNull(viewModel.uiState.value.lyricLineDraft)
        advanceTimeBy(600)
        runCurrent()

        assertEquals("", environment.saves.single().fields[TagField.LYRICS])
        val written = source.written.single().first
        assertTrue(written.lyricLines.isEmpty())
        assertTrue(written.lyricFailed)
        assertEquals("", written.lyricCachePath)
        assertTrue(environment.savedLyrics.single().second.isEmpty())
    }

    @Test
    fun `删除单行同时移除该行注音与译文并保留其余行`() = runTest(dispatcher) {
        val original = lyricLinesWithExtras()
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(lyrics = MusicMetadataCache.encodeLyrics(original))
        }
        val viewModel = MetadataViewModel(FakeMetadataSource(localTrack()), environment)
        runCurrent()

        viewModel.onLyricLineDelete(5)
        assertEquals(2, viewModel.uiState.value.lyricLines.size)

        viewModel.onLyricLineDelete(0)
        assertEquals(listOf(original[1]), viewModel.uiState.value.lyricLines)
        advanceTimeBy(600)
        runCurrent()

        assertEquals(
            MusicMetadataCache.encodeLyrics(listOf(original[1])),
            environment.saves.single().fields[TagField.LYRICS],
        )

        viewModel.onLyricLineDelete(0)
        assertTrue(viewModel.uiState.value.lyricLines.isEmpty())
        advanceTimeBy(600)
        runCurrent()
        assertEquals("", environment.saves.last().fields[TagField.LYRICS])
    }

    @Test
    fun `清空注音只移除读音并保留原文与译文`() = runTest(dispatcher) {
        val original = lyricLinesWithExtras()
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(lyrics = MusicMetadataCache.encodeLyrics(original))
        }
        val viewModel = MetadataViewModel(FakeMetadataSource(localTrack()), environment)
        runCurrent()

        viewModel.onLyricReadingClear(0)
        viewModel.onLyricReadingClear(0)
        viewModel.onLyricReadingClear(99)

        val line = viewModel.uiState.value.lyricLines.first()
        assertEquals("第一句", line.text)
        assertEquals("译文一", line.translation)
        assertNull(line.reading)
        assertTrue(line.readings.isEmpty())
        advanceTimeBy(600)
        runCurrent()
        val savedLines = MusicMetadataCache.parseLyricsText(environment.saves.single().fields[TagField.LYRICS].orEmpty())
        assertTrue(savedLines.first().readings.isEmpty())
        assertNull(savedLines.first().reading)
        assertEquals("译文一", savedLines.first().translation)
    }

    @Test
    fun `清空译文只移除译文并保留注音`() = runTest(dispatcher) {
        val original = lyricLinesWithExtras()
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(lyrics = MusicMetadataCache.encodeLyrics(original))
        }
        val viewModel = MetadataViewModel(FakeMetadataSource(localTrack()), environment)
        runCurrent()

        viewModel.onLyricTranslationClear(1)
        viewModel.onLyricTranslationClear(99)

        val line = viewModel.uiState.value.lyricLines.last()
        assertEquals("第二句", line.text)
        assertNull(line.translation)
        assertEquals("dì èr jù", line.reading)
        advanceTimeBy(600)
        runCurrent()
        val savedLines = MusicMetadataCache.parseLyricsText(environment.saves.single().fields[TagField.LYRICS].orEmpty())
        assertNull(savedLines.last().translation)
        assertEquals("dì èr jù", savedLines.last().reading)
    }

    @Test
    fun `其它字段清空写空串并落盘`() = runTest(dispatcher) {
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(fields = TrackTagFields.build { put(TagField.COMMENT, "原备注") })
        }
        val viewModel = MetadataViewModel(FakeMetadataSource(localTrack()), environment)
        runCurrent()

        viewModel.onFieldChange(TagField.COMMENT, "")
        assertEquals("", viewModel.uiState.value.value(TagField.COMMENT))
        advanceTimeBy(600)
        runCurrent()

        assertEquals("", environment.saves.single().fields[TagField.COMMENT])
    }


    @Test
    fun `离开页面先提交歌词草稿并立即落盘`() = runTest(dispatcher) {
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(lyrics = "[00:01.000]旧词")
        }
        val source = FakeMetadataSource(localTrack())
        val viewModel = MetadataViewModel(source, environment)
        runCurrent()

        viewModel.onEditStart(MetadataEditTarget.LyricsWhole)
        viewModel.onLyricRawChange("[00:02.000]新词")
        viewModel.flushPending()
        assertEquals(1, source.playbackBlocks.size)
        source.playbackBlocks.single()()

        assertEquals("新词", viewModel.uiState.value.lyricLines.single().text)
        assertEquals("[00:02.000]新词", environment.saves.single().fields[TagField.LYRICS])
    }

    @Test
    fun `无待写改动时离开不提交落盘`() = runTest(dispatcher) {
        val source = FakeMetadataSource(localTrack())
        val environment = FakeMetadataEnvironment()
        val viewModel = MetadataViewModel(source, environment)
        runCurrent()

        viewModel.flushPending()

        assertTrue(source.playbackBlocks.isEmpty())
        assertTrue(environment.saves.isEmpty())
    }

    @Test
    fun `字段改动防抖后落盘并同步曲目内存态`() = runTest(dispatcher) {
        val track = localTrack()
        val source = FakeMetadataSource(track)
        val environment = FakeMetadataEnvironment()
        val viewModel = MetadataViewModel(source, environment)
        runCurrent()

        viewModel.onFieldChange(TagField.TITLE, "新标题")
        runCurrent()
        assertTrue(environment.saves.isEmpty())

        advanceTimeBy(600)
        runCurrent()

        val saved = environment.saves.single()
        assertEquals("新标题", saved.fields[TagField.TITLE])
        assertTrue(saved.cover is CoverUpdate.Keep)
        val (writtenTrack, coverChanged) = source.written.single()
        assertEquals("新标题", writtenTrack.title)
        assertFalse(coverChanged)
        assertEquals("新标题", viewModel.uiState.value.value(TagField.TITLE))
        assertFalse(viewModel.uiState.value.saving)
        assertFalse(viewModel.uiState.value.messageIsError)
        assertEquals("str-${R.string.metadata_save_done}", viewModel.uiState.value.message)
    }

    @Test
    fun `写入歌词后重建歌词缓存并回填路径`() = runTest(dispatcher) {
        val track = localTrack()
        val source = FakeMetadataSource(track)
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(lyrics = "[00:01.000]词")
            savedLyricsPath = "/cache/lyrics.lrc"
        }
        val viewModel = MetadataViewModel(source, environment)
        runCurrent()

        viewModel.onLyricTranslationChange(0, "译文")
        advanceTimeBy(600)
        runCurrent()

        val (title, lines) = environment.savedLyrics.single()
        assertEquals("曲目", title)
        assertEquals("译文", lines.single().translation)
        val written = source.written.single().first
        assertEquals("/cache/lyrics.lrc", written.lyricCachePath)
        assertEquals("译文", written.lyricLines.single().translation)
    }

    @Test
    fun `写入失败保留待写并在下次改动时重试`() = runTest(dispatcher) {
        val environment = FakeMetadataEnvironment().apply { saveResult = false }
        val source = FakeMetadataSource(localTrack())
        val viewModel = MetadataViewModel(source, environment)
        runCurrent()

        viewModel.onFieldChange(TagField.TITLE, "新标题")
        advanceTimeBy(600)
        runCurrent()

        assertTrue(viewModel.uiState.value.messageIsError)
        assertEquals("str-${R.string.metadata_save_failed}", viewModel.uiState.value.message)
        assertTrue(source.written.isEmpty())
        assertEquals("新标题", viewModel.uiState.value.value(TagField.TITLE))

        environment.saveResult = true
        viewModel.onFieldChange(TagField.ARTIST, "新歌手")
        advanceTimeBy(600)
        runCurrent()

        val retried = environment.saves.last()
        assertEquals("新标题", retried.fields[TagField.TITLE])
        assertEquals("新歌手", retried.fields[TagField.ARTIST])
    }

    @Test
    fun `选中封面立即落盘并回填预览`() = runTest(dispatcher) {
        val source = FakeMetadataSource(localTrack())
        val environment = FakeMetadataEnvironment()
        val viewModel = MetadataViewModel(source, environment)
        runCurrent()
        val cover = byteArrayOf(7, 8)

        viewModel.onCoverSelected(cover)
        advanceTimeBy(600)
        runCurrent()

        assertArrayEquals(cover, viewModel.uiState.value.coverBytes!!)
        val batch = environment.saves.single()
        val writtenCover = batch.cover as CoverUpdate.Set
        assertArrayEquals(cover, writtenCover.bytes)
        assertTrue(source.written.single().second)
    }

    @Test
    fun `删除封面立即落盘且曲目无封面字节`() = runTest(dispatcher) {
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(cover = byteArrayOf(1))
        }
        val source = FakeMetadataSource(localTrack())
        val viewModel = MetadataViewModel(source, environment)
        runCurrent()

        viewModel.onCoverRemoved()
        advanceTimeBy(600)
        runCurrent()

        assertNull(viewModel.uiState.value.coverBytes)
        assertTrue(environment.saves.single().cover is CoverUpdate.Remove)
        assertTrue(source.written.single().second)
    }

    @Test
    fun `无封面导出直接提示`() = runTest(dispatcher) {
        val environment = FakeMetadataEnvironment()
        val viewModel = MetadataViewModel(FakeMetadataSource(localTrack()), environment)
        runCurrent()

        viewModel.onCoverExport()
        runCurrent()

        assertTrue(environment.exported.isEmpty())
        assertTrue(viewModel.uiState.value.messageIsError)
        assertEquals("str-${R.string.metadata_cover_none_to_save}", viewModel.uiState.value.message)
    }

    @Test
    fun `封面导出成功与失败分别提示`() = runTest(dispatcher) {
        val track = localTrack()
        val environment = FakeMetadataEnvironment().apply {
            loaded = MetadataLoadedTags(cover = byteArrayOf(1, 2))
        }
        val viewModel = MetadataViewModel(FakeMetadataSource(track), environment)
        runCurrent()

        viewModel.onCoverExport()
        runCurrent()

        assertEquals(track, environment.exported.single())
        assertFalse(viewModel.uiState.value.exportingCover)
        assertFalse(viewModel.uiState.value.messageIsError)
        assertEquals("str-${R.string.metadata_cover_saved}", viewModel.uiState.value.message)

        environment.exportResult = false
        viewModel.onCoverExport()
        runCurrent()

        assertTrue(viewModel.uiState.value.messageIsError)
        assertEquals("str-${R.string.metadata_cover_save_failed}", viewModel.uiState.value.message)
    }

    @Test
    fun `同专辑封面按内容去重且不含自身`() = runTest(dispatcher) {
        val target = localTrack(id = 1L, album = "专辑")
        val duplicateA = localTrack(id = 2L, album = "专辑")
        val duplicateB = localTrack(id = 3L, album = "专辑")
        val otherAlbum = localTrack(id = 4L, album = "别的")
        val unique = localTrack(id = 5L, album = "专辑")
        val environment = FakeMetadataEnvironment().apply {
            coversByTrack[target.id] = byteArrayOf(9)
            coversByTrack[duplicateA.id] = byteArrayOf(1, 2)
            coversByTrack[duplicateB.id] = byteArrayOf(1, 2)
            coversByTrack[otherAlbum.id] = byteArrayOf(3)
            coversByTrack[unique.id] = byteArrayOf(4, 5)
        }
        val source = FakeMetadataSource(target).apply {
            allTracksList = listOf(target, duplicateA, duplicateB, otherAlbum, unique)
        }
        val viewModel = MetadataViewModel(source, environment)
        runCurrent()

        viewModel.onSameAlbumCoversRequest()
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(state.sameAlbumVisible)
        assertFalse(state.sameAlbumLoading)
        assertEquals(2, state.sameAlbumCovers.size)
        assertArrayEquals(byteArrayOf(1, 2), state.sameAlbumCovers[0])
        assertArrayEquals(byteArrayOf(4, 5), state.sameAlbumCovers[1])
    }

    @Test
    fun `同专辑封面关闭后清空列表`() = runTest(dispatcher) {
        val target = localTrack(id = 1L, album = "专辑")
        val other = localTrack(id = 2L, album = "专辑")
        val environment = FakeMetadataEnvironment().apply { coversByTrack[other.id] = byteArrayOf(1) }
        val viewModel = MetadataViewModel(
            FakeMetadataSource(target).apply { allTracksList = listOf(target, other) },
            environment,
        )
        runCurrent()
        viewModel.onSameAlbumCoversRequest()
        runCurrent()

        viewModel.onSameAlbumCoversDismiss()

        assertFalse(viewModel.uiState.value.sameAlbumVisible)
        assertTrue(viewModel.uiState.value.sameAlbumCovers.isEmpty())
    }

    @Test
    fun `增益计算成功回填三项并标记已算`() = runTest(dispatcher) {
        val measurement = ReplayGainMeasurement(loudnessLufs = -14.0, gainDb = -3.5, peak = 0.98)
        val environment = FakeMetadataEnvironment().apply { replayGain = measurement }
        val viewModel = MetadataViewModel(FakeMetadataSource(localTrack()), environment)
        runCurrent()

        viewModel.onReplayGainCompute()
        runCurrent()

        val state = viewModel.uiState.value
        assertFalse(state.replayGainComputing)
        assertTrue(state.replayGainCalculated)
        assertFalse(state.messageIsError)
        assertEquals("str-${R.string.metadata_replay_gain_done}", state.message)
        assertEquals(formatReplayGainDb(measurement.gainDb), state.value(TagField.REPLAY_GAIN_TRACK_GAIN))
        assertEquals(formatReplayGainPeak(measurement.peak), state.value(TagField.REPLAY_GAIN_TRACK_PEAK))
        assertTrue(state.value(TagField.REPLAY_GAIN_REFERENCE_LOUDNESS).isNotBlank())
        advanceUntilIdle()
    }

    @Test
    fun `增益计算无结果提示失败且不标记已算`() = runTest(dispatcher) {
        val environment = FakeMetadataEnvironment().apply { replayGain = null }
        val viewModel = MetadataViewModel(FakeMetadataSource(localTrack()), environment)
        runCurrent()

        viewModel.onReplayGainCompute()
        runCurrent()

        val state = viewModel.uiState.value
        assertFalse(state.replayGainComputing)
        assertFalse(state.replayGainCalculated)
        assertTrue(state.messageIsError)
        assertEquals("str-${R.string.metadata_replay_gain_failed}", state.message)
    }
}

private class FakeMetadataSource(track: MusicTrack?) : MetadataSource {
    var currentTrack: MusicTrack? = track
    var allTracksList: List<MusicTrack> = listOfNotNull(track)
    val written = mutableListOf<Pair<MusicTrack, Boolean>>()
    val playbackBlocks = mutableListOf<suspend () -> Unit>()

    override fun track(): MusicTrack? = currentTrack

    override fun allTracks(): List<MusicTrack> = allTracksList

    override suspend fun onTrackWritten(track: MusicTrack, coverChanged: Boolean) {
        written += track to coverChanged
    }

    override fun launchInPlaybackScope(block: suspend () -> Unit) {
        playbackBlocks += block
    }
}

private class FakeMetadataEnvironment : MetadataEnvironment {
    var loaded = MetadataLoadedTags()
    var coversByTrack = mutableMapOf<Long, ByteArray>()
    var exportResult = true
    var saveResult = true
    var savedLyricsPath: String? = null
    var replayGain: ReplayGainMeasurement? = null
    var loadCalls = 0
    val exported = mutableListOf<MusicTrack>()
    val saves = mutableListOf<SavedBatch>()
    val savedLyrics = mutableListOf<Pair<String, List<LyricLine>>>()

    override suspend fun load(track: MusicTrack): MetadataLoadedTags {
        loadCalls++
        return loaded
    }

    override suspend fun readCover(track: MusicTrack): ByteArray? = coversByTrack[track.id]

    override suspend fun exportCover(track: MusicTrack, bytes: ByteArray): Boolean {
        exported += track
        return exportResult
    }

    override suspend fun save(track: MusicTrack, fields: TrackTagFields, cover: CoverUpdate): Boolean {
        saves += SavedBatch(track, fields, cover)
        return saveResult
    }

    override suspend fun saveLyrics(title: String, artist: String, lines: List<LyricLine>): String? {
        savedLyrics += title to lines
        return savedLyricsPath
    }

    override suspend fun analyzeReplayGain(track: MusicTrack): ReplayGainMeasurement? = replayGain

    override fun text(resId: Int): String = "str-$resId"
}

private class SavedBatch(
    val track: MusicTrack,
    val fields: TrackTagFields,
    val cover: CoverUpdate,
)
