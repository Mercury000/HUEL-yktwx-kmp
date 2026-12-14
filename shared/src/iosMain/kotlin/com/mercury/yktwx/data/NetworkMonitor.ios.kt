package com.mercury.yktwx.data

import com.mercury.yktwx.platform.PlatformContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_cancel
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_monitor_t
import platform.Network.nw_path_status_satisfied
import platform.darwin.dispatch_get_main_queue

private class IosNetworkMonitor : NetworkMonitor {
    private val mutable = MutableStateFlow(NetworkState(online = null, epoch = 0L))
    override val state: StateFlow<NetworkState> = mutable.asStateFlow()
    private var monitor: nw_path_monitor_t = null

    override fun start() {
        if (monitor != null) return
        val created = nw_path_monitor_create()
        monitor = created
        nw_path_monitor_set_update_handler(created) { path ->
            val satisfied = nw_path_get_status(path) == nw_path_status_satisfied
            val previous = mutable.value
            val restored = previous.online == false && satisfied
            val epoch = previous.epoch + if (restored) 1 else 0
            if (previous.online != satisfied || previous.epoch != epoch) {
                mutable.value = NetworkState(online = satisfied, epoch = epoch)
            }
        }
        nw_path_monitor_set_queue(created, dispatch_get_main_queue())
        nw_path_monitor_start(created)
    }

    override fun stop() {
        val active = monitor ?: return
        monitor = null
        nw_path_monitor_cancel(active)
    }

    override fun refresh(): NetworkState = mutable.value
}

internal actual fun createNetworkMonitor(context: PlatformContext): NetworkMonitor = IosNetworkMonitor()
