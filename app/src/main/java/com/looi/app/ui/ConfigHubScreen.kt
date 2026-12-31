package com.looi.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.looi.app.R
import com.looi.app.viewmodel.LooiViewModel

@Composable
fun ConfigHubScreen(
    vm: LooiViewModel,
    initialTab: Int,
    modifier: Modifier = Modifier
) {
    val safeInitialTab = if (initialTab == CONFIG_TAB_PC) CONFIG_TAB_PC else CONFIG_TAB_SETTINGS
    var tab by rememberSaveable(safeInitialTab) { mutableIntStateOf(safeInitialTab) }

    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            V3Chip(
                label = stringResource(R.string.config_tab_settings),
                selected = tab == CONFIG_TAB_SETTINGS,
                accent = LooiColors.Cyan
            ) { tab = CONFIG_TAB_SETTINGS }
            V3Chip(
                label = stringResource(R.string.config_tab_pc),
                selected = tab == CONFIG_TAB_PC,
                accent = LooiColors.Cyan
            ) { tab = CONFIG_TAB_PC }
        }
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (tab == CONFIG_TAB_PC) {
                PcV3Screen(vm, Modifier.fillMaxSize())
            } else {
                CompanionSettingsScreen(vm, Modifier.fillMaxSize())
            }
        }
    }
}
