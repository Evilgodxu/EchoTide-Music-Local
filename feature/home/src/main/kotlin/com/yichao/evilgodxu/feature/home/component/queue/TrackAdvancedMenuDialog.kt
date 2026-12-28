package com.yichao.evilgodxu.feature.home.component.queue

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yichao.evilgodxu.core.ui.AppDialog
import com.yichao.evilgodxu.core.ui.AppIcons
import com.yichao.evilgodxu.core.ui.DialogOption
import com.yichao.evilgodxu.feature.home.R

/** 高级菜单：五项操作随曲目可用性整体置灰，点遮罩收起 */
@Composable
internal fun TrackAdvancedMenuDialog(
    visible: Boolean,
    actionsEnabled: Boolean,
    onShare: () -> Unit,
    onSetRingtone: () -> Unit,
    onSetAlarm: () -> Unit,
    onViewSpectrum: () -> Unit,
    onEditMetadata: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    AppDialog(
        onDismiss = onDismiss,
        title = stringResource(R.string.playlist_advanced_menu_title),
    ) {
        DialogOption(
            icon = AppIcons.Share,
            label = stringResource(R.string.playlist_advanced_menu_share),
            enabled = actionsEnabled,
            onClick = onShare,
        )
        DialogOption(
            icon = AppIcons.Notifications,
            label = stringResource(R.string.playlist_advanced_menu_ringtone),
            enabled = actionsEnabled,
            onClick = onSetRingtone,
        )
        DialogOption(
            icon = AppIcons.Alarm,
            label = stringResource(R.string.playlist_advanced_menu_alarm),
            enabled = actionsEnabled,
            onClick = onSetAlarm,
        )
        DialogOption(
            icon = AppIcons.Equalizer,
            label = stringResource(R.string.playlist_advanced_menu_spectrum),
            enabled = actionsEnabled,
            onClick = onViewSpectrum,
        )
        DialogOption(
            icon = AppIcons.Edit,
            label = stringResource(R.string.playlist_advanced_menu_metadata),
            enabled = actionsEnabled,
            onClick = onEditMetadata,
        )
    }
}
