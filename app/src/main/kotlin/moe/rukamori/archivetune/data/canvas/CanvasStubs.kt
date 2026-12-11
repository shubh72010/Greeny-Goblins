package moe.rukamori.archivetune.data.canvas

import moe.rukamori.archivetune.data.model.DetailPage
import moe.rukamori.archivetune.data.model.UiState

data class AppleArtistArt(
    val url: String? = null,
    val heroUrl: String? = null,
    val logoUrl: String? = null,
    val logoAspect: Float = 2.5f,
    val keyColor: Int? = null,
)

/** Legacy canvas model kept for the `CanvasArtworkPlayer` overload in ui/player. */
data class CanvasArtwork(val url: String? = null)

/**
 * Apple Music artist art lookup for the TV artist hero. This app has no Apple
 * catalogue backend wired up, so this always misses and YouTube art is used.
 */
object AppleArtistArtRepository {
    private val cache = mutableMapOf<String, AppleArtistArt>()

    fun cached(browseId: String?): AppleArtistArt? = browseId?.let(cache::get)

    suspend fun artFor(
        browseId: String,
        name: String,
        catalogue: () -> List<String>,
    ): AppleArtistArt? = cache[browseId]
}

/** Song titles on a detail page, used to confirm an external art match. */
fun DetailPage.appleCatalogue(): List<String> {
    val fromSongs = (songs as? UiState.Success)?.data?.map { it.title }.orEmpty()
    val fromSections = sections.flatMap { shelf -> shelf.items.map { it.title } }
    return (fromSongs + fromSections).distinct()
}
