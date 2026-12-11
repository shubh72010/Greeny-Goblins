package moe.rukamori.archivetune.data.lyrics

data class LyricLine(val text: String = "", val timeMs: Long = 0)

/** TV lyrics-source picker entries, mapped to mobile `PreferredLyricsProvider` names. */
enum class LyricsSource(val label: String, val detail: String) {
    BETTER_LYRICS("BetterLyrics", "Synced lyrics, word-by-word where available"),
    LRCLIB("LRCLIB", "Community synced lyrics"),
    KUGOU("KuGou", "Synced lyrics, strong on Asian catalogues"),
    SIMPMUSIC("SimpMusic", "Synced lyrics"),
    UNISON("Unison", "Synced lyrics"),
    YOULY_PLUS("YouLyPlus", "YouTube timed lyrics"),
    PAXSENIX("Paxsenix", "Apple Music, Musixmatch, Spotify and more"),
    YOUTUBE_SUBTITLES("YouTube subtitles", "Fallback timed captions");

    companion object {
        fun ordered(saved: List<LyricsSource>?): List<LyricsSource> {
            if (saved.isNullOrEmpty()) return values().toList()
            return saved.distinct() + values().filterNot { it in saved }
        }
    }
}
