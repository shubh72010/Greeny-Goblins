package moe.rukamori.archivetune.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.storage.StorageManager
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.ui.tv.data.TvTrack
import timber.log.Timber
import java.io.File

data class UsbDrive(
    val name: String,
    val path: String,
    val songs: List<TvTrack>,
)

object TvUsbMusic {
    private const val TAG = "JusPlayerTV"

    private val audioExtensions = setOf(
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "alac", "aiff", "dsf", "dff",
    )

    suspend fun scanUsbDrives(context: Context): List<UsbDrive> = withContext(Dispatchers.IO) {
        val drives = mutableListOf<UsbDrive>()
        try {
            val externalPaths = mutableListOf<Pair<String, String>>()
            val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && storageManager != null) {
                storageManager.storageVolumes.forEach { volume ->
                    if (!volume.isPrimary && volume.isRemovable) {
                        val dir = volume.directory
                        if (dir != null && dir.exists() && dir.canRead()) {
                            val label = volume.getDescription(context) ?: "USB Drive"
                            externalPaths.add(label to dir.absolutePath)
                        }
                    }
                }
            }

            if (externalPaths.isEmpty()) {
                val storageDir = File("/storage")
                storageDir.listFiles()?.forEach { child ->
                    if (child.isDirectory &&
                        child.name != "emulated" &&
                        child.name != "self" &&
                        child.canRead()
                    ) {
                        externalPaths.add("USB (${child.name})" to child.absolutePath)
                    }
                }
            }

            externalPaths.forEach { (name, rootPath) ->
                val songs = mutableListOf<TvTrack>()
                val root = File(rootPath)
                scanDirectory(root, songs)
                if (songs.isNotEmpty()) {
                    drives.add(UsbDrive(name = name, path = rootPath, songs = songs))
                }
            }

            if (drives.isEmpty()) {
                val usbViaMediaStore = queryNonPrimaryMediaStore(context)
                if (usbViaMediaStore.isNotEmpty()) {
                    drives.add(UsbDrive(name = "External Storage", path = "MediaStore", songs = usbViaMediaStore))
                }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to scan USB drives")
        }
        drives
    }

    private fun scanDirectory(dir: File, out: MutableList<TvTrack>, depth: Int = 0) {
        if (depth > 8 || out.size >= 2000) return
        val files = dir.listFiles() ?: return
        for (file in files) {
            if (file.name.startsWith(".")) continue
            if (file.isDirectory) {
                scanDirectory(file, out, depth + 1)
            } else {
                val ext = file.extension.lowercase()
                if (ext in audioExtensions) {
                    val uriString = Uri.fromFile(file).toString()
                    out.add(
                        TvTrack(
                            id = "usb:${uriString.hashCode()}:${file.name}",
                            title = file.nameWithoutExtension,
                            artist = file.parentFile?.name ?: "USB Audio",
                            artworkUrl = null,
                            albumTitle = "USB Storage",
                        ),
                    )
                }
            }
        }
    }

    private fun queryNonPrimaryMediaStore(context: Context): List<TvTrack> {
        val result = mutableListOf<TvTrack>()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return result
        try {
            val resolver = context.contentResolver
            val volumeNames = MediaStore.getExternalVolumeNames(context)
            for (vol in volumeNames) {
                if (vol == MediaStore.VOLUME_EXTERNAL_PRIMARY) continue
                val collection = MediaStore.Audio.Media.getContentUri(vol)
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION,
                )
                resolver.query(
                    collection,
                    projection,
                    "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                    null,
                    "${MediaStore.Audio.Media.TITLE} ASC",
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val title = cursor.getString(titleCol) ?: "Unknown Track"
                        val artist = cursor.getString(artistCol) ?: "Unknown Artist"
                        val album = cursor.getString(albumCol)
                        val durationSec = (cursor.getLong(durCol) / 1000L).toInt()
                        val uri = Uri.withAppendedPath(collection, id.toString())
                        result.add(
                            TvTrack(
                                id = "usb:$uri",
                                title = title,
                                artist = artist,
                                artworkUrl = null,
                                albumTitle = album,
                                durationSec = durationSec,
                            ),
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "MediaStore USB query error")
        }
        return result
    }
}
