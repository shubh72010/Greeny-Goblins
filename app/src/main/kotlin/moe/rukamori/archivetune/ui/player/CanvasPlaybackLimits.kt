package moe.rukamori.archivetune.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage

object CanvasPlaybackLimits {
    const val MAX_WIDTH = 1200
    var maxFrameRate: Int = 60
}

/**
 * Artwork backdrop: loads [mesh] (an artwork URL, see [rememberArtworkMesh]) as a
 * cropped cover image. The phone's mesh-gradient version is not used on TV.
 */
@Composable
fun ArtworkMeshBackdrop(
    mesh: Any? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    val url = mesh as? String
    if (url.isNullOrBlank()) {
        content()
    } else {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    }
}

@Composable
fun rememberArtworkMesh(imageUrl: String? = null): String? = imageUrl
