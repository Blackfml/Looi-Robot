package com.looi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looi.app.R

private val MenuBackground = Color(0xFF111216)
private val MenuCard = Color(0xFF191D24)

@Composable
private fun sectionLabel(section: LooiSectionV3): String = when (section) {
    LooiSectionV3.CONFIG -> stringResource(R.string.menu_label_config)
    LooiSectionV3.CAMERA -> stringResource(R.string.menu_label_camera)
    LooiSectionV3.GAMES -> stringResource(R.string.menu_label_games)
    LooiSectionV3.CLOCK -> stringResource(R.string.menu_label_clock)
    LooiSectionV3.BOX -> stringResource(R.string.menu_label_box)
    LooiSectionV3.PERSONALIZATION -> stringResource(R.string.menu_label_personalization)
}

@Composable
private fun sectionDescription(section: LooiSectionV3): String = when (section) {
    LooiSectionV3.CONFIG -> stringResource(R.string.menu_desc_config)
    LooiSectionV3.CAMERA -> stringResource(R.string.menu_desc_camera)
    LooiSectionV3.GAMES -> stringResource(R.string.menu_desc_games)
    LooiSectionV3.CLOCK -> stringResource(R.string.menu_desc_clock)
    LooiSectionV3.BOX -> stringResource(R.string.menu_desc_box)
    LooiSectionV3.PERSONALIZATION -> stringResource(R.string.menu_desc_personalization)
}

private fun sectionIcon(section: LooiSectionV3): ImageVector = when (section) {
    LooiSectionV3.CONFIG -> Icons.Rounded.Settings
    LooiSectionV3.CAMERA -> Icons.Rounded.PhotoCamera
    LooiSectionV3.GAMES -> Icons.Rounded.SportsEsports
    LooiSectionV3.CLOCK -> Icons.Rounded.AccessTime
    LooiSectionV3.BOX -> Icons.Rounded.Favorite
    LooiSectionV3.PERSONALIZATION -> Icons.Rounded.Palette
}

private fun sectionAccent(section: LooiSectionV3): Color = when (section) {
    LooiSectionV3.CONFIG -> LooiColors.Cyan
    LooiSectionV3.CAMERA -> LooiColors.Pink
    LooiSectionV3.GAMES -> LooiColors.Amber
    LooiSectionV3.CLOCK -> LooiColors.Amber
    LooiSectionV3.BOX -> LooiColors.Pink
    LooiSectionV3.PERSONALIZATION -> LooiColors.Cyan
}

@Composable
internal fun V3ScreenHeader(title: String, subtitle: String, accent: Color = LooiColors.Cyan) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = LooiColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = LooiColors.TextMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier
                .size(width = 4.dp, height = 26.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent.copy(alpha = 0.85f))
        )
    }
}

@Composable
private fun MenuQuickAction(
    label: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val fg = if (enabled) accent else LooiColors.TextMuted
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(fg.copy(alpha = if (enabled) 0.13f else 0.06f))
            .border(1.dp, fg.copy(alpha = if (enabled) 0.42f else 0.18f), shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun LooiHomeMenu(
    looiName: String,
    statusLine: String,
    liveEnabled: Boolean,
    onClose: () -> Unit,
    onChat: () -> Unit,
    onLive: () -> Unit,
    onSelect: (LooiSectionV3) -> Unit
) {
    val density = LocalDensity.current
    val closeThreshold = with(density) { 64.dp.toPx() }
    val currentOnClose by rememberUpdatedState(onClose)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MenuBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .pointerInput(closeThreshold) {
                var totalDx = 0f
                var totalDy = 0f
                detectVerticalDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        totalDy = 0f
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        totalDx = 0f
                        totalDy += dragAmount
                    },
                    onDragEnd = {
                        if (isDownwardSwipe(totalDx, totalDy, closeThreshold)) currentOnClose()
                        totalDx = 0f
                        totalDy = 0f
                    },
                    onDragCancel = {
                        totalDx = 0f
                        totalDy = 0f
                    }
                )
            }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    looiName.ifBlank { "LOOI" },
                    color = LooiColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    statusLine,
                    color = LooiColors.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            MenuQuickAction(
                label = stringResource(R.string.menu_action_chat),
                icon = Icons.Rounded.Chat,
                accent = LooiColors.Cyan,
                onClick = onChat
            )
            Spacer(Modifier.width(6.dp))
            MenuQuickAction(
                label = stringResource(R.string.menu_action_live),
                icon = Icons.Rounded.Mic,
                accent = LooiColors.Pink,
                enabled = liveEnabled,
                onClick = onLive
            )
            Spacer(Modifier.width(2.dp))
            IconButton(onClick = onClose, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.menu_close),
                    tint = LooiColors.TextSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MENU_SECTIONS.chunked(2).forEach { rowSections ->
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowSections.forEach { section ->
                        val accent = sectionAccent(section)
                        val shape = RoundedCornerShape(24.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(shape)
                                .background(MenuCard)
                                .border(1.dp, accent.copy(alpha = 0.24f), shape)
                                .clickable { onSelect(section) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    sectionIcon(section),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    sectionLabel(section),
                                    color = LooiColors.TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    sectionDescription(section),
                                    color = LooiColors.TextMuted,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LooiSectionChrome(
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070B10))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.section_back),
                    tint = LooiColors.Cyan,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                stringResource(R.string.section_back),
                color = LooiColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f).navigationBarsPadding()) {
            content()
        }
    }
}
