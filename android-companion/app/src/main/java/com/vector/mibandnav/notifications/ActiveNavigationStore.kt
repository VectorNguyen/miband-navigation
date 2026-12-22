package com.vector.mibandnav.notifications

import com.vector.mibandnav.protocol.NavigationInstruction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared in-process state store bridging [NavigationNotificationListenerService]
 * and [com.vector.mibandnav.service.NavigationForegroundService].
 */
object ActiveNavigationStore {
    private val mutableInstruction = MutableStateFlow<NavigationInstruction?>(null)
    val currentInstruction: StateFlow<NavigationInstruction?> = mutableInstruction.asStateFlow()

    @Volatile
    var asciiRoadNameFallback: Boolean = false

    fun updateInstruction(instruction: NavigationInstruction?) {
        mutableInstruction.value = instruction
    }

    fun clear() {
        mutableInstruction.value = null
    }
}
