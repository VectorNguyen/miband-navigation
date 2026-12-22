package com.vector.mibandnav.transport

/**
 * Lifecycle state of the phone-to-Mi Band 9 transport channel.
 */
sealed interface WearConnectionState {
    data object Disconnected : WearConnectionState
    data object Connecting : WearConnectionState
    data class Connected(val transportName: String) : WearConnectionState
    data class Error(val message: String) : WearConnectionState
}
