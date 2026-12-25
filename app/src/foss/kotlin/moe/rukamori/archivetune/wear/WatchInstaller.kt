/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** FOSS no-op implementation of [WatchInstaller]. */
object WatchInstaller {
    val watches: StateFlow<List<WatchEntry>> = MutableStateFlow(emptyList())
    val isRefreshing: StateFlow<Boolean> = MutableStateFlow(false)
    val update: StateFlow<WatchUpdateState> = MutableStateFlow(WatchUpdateState.Idle)

    @Suppress("UNUSED_PARAMETER")
    fun available(context: Context): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun refresh(context: Context) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun openOnWatch(context: Context, nodeId: String) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun openPlayStoreOnWatch(context: Context, nodeId: String) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun sendApkToWatch(context: Context, nodeId: String, apkUri: Uri) = Unit

    fun resetUpdateState() = Unit
}
