package dev.mutwakil.androidide.pair.plugin.ui.main

import androidx.compose.runtime.Immutable
import dev.mutwakil.androidide.pair.plugin.data.DiscoveredHost
import dev.mutwakil.androidide.pair.plugin.data.SessionState
import dev.mutwakil.androidide.pair.plugin.data.StoredSession

@Immutable
data class PairUiState(
    val session: SessionState,
    val recentSessions: List<StoredSession> = emptyList(),
    val joinMode: Boolean = false,
    val addressInput: String = "",
    val passcodeInput: String = "",
    val renamingSessionId: String? = null,
    val discoverable: Boolean = true,
    val discoveredHosts: List<DiscoveredHost> = emptyList(),
) {
    val renamingSession: StoredSession?
        get() = renamingSessionId?.let { id -> recentSessions.firstOrNull { it.id == id } }
}