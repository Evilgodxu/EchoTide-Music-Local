package com.yichao.evilgodxu.feature.home.component.playlist.info

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yichao.evilgodxu.core.common.formatSampleRateKHz
import com.yichao.evilgodxu.core.common.formatTime
import com.yichao.evilgodxu.core.data.metadata.TagField
import com.yichao.evilgodxu.core.ui.R as UiR
import com.yichao.evilgodxu.feature.home.R

/**
 * 专辑页「信息」栏：展示调用方指定的那首曲目，与头图同源。
 * 只渲染快照；读取标签都在 ViewModel 侧完成
 */
@Composable
internal fun AlbumInfoContent(
    uiState: AlbumInfoUiState,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = uiState.info?.fields?.get(TagField.TITLE) ?: uiState.fallbackTitle,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(6.dp))
        val loaded = uiState.info ?: return@Column
        val format = loaded.format
        // 先标签字段再文件规格，路径独占末段；曲目号由「歌曲」列表承担
        AlbumInfoRow(stringResource(UiR.string.metadata_field_artist), loaded.fields[TagField.ARTIST])
        AlbumInfoRow(stringResource(UiR.string.metadata_field_album), loaded.fields[TagField.ALBUM])
        AlbumInfoRow(stringResource(UiR.string.metadata_field_language), loaded.fields[TagField.LANGUAGE])
        AlbumInfoRow(stringResource(UiR.string.metadata_field_genre), loaded.fields[TagField.GENRE])
        AlbumInfoRow(stringResource(UiR.string.metadata_field_date), loaded.fields[TagField.DATE])
        AlbumInfoRow(stringResource(R.string.playlist_album_info_track_duration), formatTime(loaded.durationMs))
        // 位深仅无损可读，不推算
        format?.bitDepth?.let {
            AlbumInfoRow(stringResource(R.string.playlist_album_info_bit_depth), stringResource(R.string.audio_info_value_bit, it))
        }
        format?.sampleRate?.let {
            AlbumInfoRow(
                stringResource(R.string.playlist_album_info_sample_rate),
                stringResource(R.string.audio_info_value_khz_list, formatSampleRateKHz(it)),
            )
        }
        format?.bitrate?.let {
            AlbumInfoRow(stringResource(R.string.audio_info_bitrate), stringResource(R.string.audio_info_value_kbps, it))
        }
        loaded.codec?.let {
            AlbumInfoRow(stringResource(R.string.playlist_album_info_codec), it)
        }
        AlbumInfoPathRow(loaded.path)
    }
}

// 信息行：标签左、取值右，单行截断
@Composable
private fun AlbumInfoRow(label: String, value: String?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value ?: stringResource(UiR.string.metadata_field_empty),
            color = Color.White,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// 路径独占两行，尾部文件名与目录都要可见
@Composable
private fun AlbumInfoPathRow(path: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.audio_info_file_path),
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
        )
        Text(
            text = path,
            color = Color.White,
            fontSize = 12.sp,
        )
    }
}