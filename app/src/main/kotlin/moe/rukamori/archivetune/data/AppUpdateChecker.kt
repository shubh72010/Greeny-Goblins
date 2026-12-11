package moe.rukamori.archivetune.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.BuildConfig
import moe.rukamori.archivetune.utils.AppUpdateInstaller
import moe.rukamori.archivetune.utils.Updater
import java.io.File

/** Update check + download for the TV update dialog, backed by the real `Updater`/`AppUpdateInstaller`. */
object AppUpdateChecker {
    data class UpdateInfo(
        val version: String = "",
        val notes: String? = null,
        val apkUrl: String? = null,
        val releaseUrl: String = "",
    )

    sealed class DownloadState {
        data object Idle : DownloadState()
        data class Downloading(val fraction: Float = 0f) : DownloadState()
        data class Ready(val file: File) : DownloadState()
        data class Failed(val message: String = "") : DownloadState()
    }

    val available = MutableStateFlow<UpdateInfo?>(null)
    val download = MutableStateFlow<DownloadState>(DownloadState.Idle)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null

    suspend fun checkForUpdate() {
        if (available.value != null) return
        val release = Updater.getLatestReleaseInfo().getOrNull() ?: return
        val latest = release.tagName.removePrefix("v").trim()
        if (latest.isBlank() || !Updater.isUpdateAvailable(latest, BuildConfig.VERSION_NAME)) return
        val apkUrl = Updater.getLatestDownloadUrl().takeIf { it.isNotBlank() }
        available.value = UpdateInfo(
            version = latest,
            notes = release.body,
            apkUrl = apkUrl,
            releaseUrl = release.htmlUrl,
        )
    }

    suspend fun downloadApk(context: Context) {
        if (available.value == null) checkForUpdate()
        val url = available.value?.apkUrl
        if (url.isNullOrBlank()) {
            download.value = DownloadState.Failed("No update package is available for this device.")
            return
        }
        download.value = DownloadState.Downloading(0f)
        // Reuse the installer's download (zip asset extraction included); it
        // launches the system installer itself when finished.
        val result = AppUpdateInstaller.downloadAndInstall(context.applicationContext, url) { progress ->
            val fraction = if (progress.totalBytes > 0) {
                (progress.downloadedBytes.toFloat() / progress.totalBytes).coerceIn(0f, 1f)
            } else {
                0f
            }
            download.value = DownloadState.Downloading(fraction)
        }
        result.fold(
            onSuccess = { download.value = DownloadState.Idle },
            onFailure = { error ->
                if (error is CancellationException) throw error
                download.value = DownloadState.Failed(error.message ?: "Download failed.")
            },
        )
    }

    fun downloadApkAsync(context: Context) {
        downloadJob?.cancel()
        downloadJob = scope.launch { runCatching { downloadApk(context) } }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        download.value = DownloadState.Idle
    }

    fun resetDownload() {
        downloadJob?.cancel()
        downloadJob = null
        download.value = DownloadState.Idle
    }

    fun installApk(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
