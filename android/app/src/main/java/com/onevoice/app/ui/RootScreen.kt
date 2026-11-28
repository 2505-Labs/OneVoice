package com.onevoice.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel

/** Shows guide setup until it has been completed, then the blind-first assistant. */
@Composable
fun RootScreen(vm: AssistantViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    when (state.screen) {
        Screen.GUIDE_SETUP -> GuideSetupScreen(state, vm)
        Screen.ASSISTANT -> AssistantScreen(state, vm)
    }
}
