package com.example.ui.screens

import androidx.compose.runtime.Composable
import com.example.data.model.CallSession
import com.example.viewmodel.ActiveCallUiState
import com.example.viewmodel.CallViewModel

@Composable
fun ActiveCallScreen(
    callState: ActiveCallUiState,
    incomingSession: CallSession?,
    callViewModel: CallViewModel,
    isInPipMode: Boolean
) {
    VideoCallScreen(
        callViewModel = callViewModel,
        incomingSession = incomingSession,
        isInPipMode = isInPipMode
    )
}
