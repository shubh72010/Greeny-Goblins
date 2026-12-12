package moe.rukamori.archivetune.ui

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.auth.CapturedSession
import moe.rukamori.archivetune.auth.CompleteYouTubeLoginUseCase
import moe.rukamori.archivetune.auth.GoogleAccountSession
import moe.rukamori.archivetune.auth.SwitchSavedYouTubeAccountUseCase
import moe.rukamori.archivetune.auth.WebSessionMode
import moe.rukamori.archivetune.auth.YouTubeProfile
import moe.rukamori.archivetune.constants.InnerTubeCookieKey
import moe.rukamori.archivetune.constants.SelectedYtmPlaylistsKey
import moe.rukamori.archivetune.constants.VisitorDataKey
import moe.rukamori.archivetune.constants.YtmSyncKey
import moe.rukamori.archivetune.constants.PlaylistSortType
import moe.rukamori.archivetune.constants.SavedAccountsKey
import moe.rukamori.archivetune.data.AppUpdateChecker
import moe.rukamori.archivetune.data.WearUsbMusic
import moe.rukamori.archivetune.data.lyrics.LyricLine
import moe.rukamori.archivetune.data.model.BrowseType
import moe.rukamori.archivetune.data.model.DetailPage
import moe.rukamori.archivetune.data.model.EntityType
import moe.rukamori.archivetune.data.model.HomeShelf
import moe.rukamori.archivetune.data.model.LibraryPayload
import moe.rukamori.archivetune.data.model.LikeState
import moe.rukamori.archivetune.data.model.LikeStatus
import moe.rukamori.archivetune.data.model.MoodGenre
import moe.rukamori.archivetune.data.model.MoodGenreSection
import moe.rukamori.archivetune.data.model.PlaylistPrivacy
import moe.rukamori.archivetune.data.model.SearchFilter
import moe.rukamori.archivetune.data.model.SearchHistoryEntity
import moe.rukamori.archivetune.data.model.SearchResult
import moe.rukamori.archivetune.data.model.Song
import moe.rukamori.archivetune.data.model.TvPlaylistEntry
import moe.rukamori.archivetune.data.model.UiState
import moe.rukamori.archivetune.data.model.formatDurationSeconds
import moe.rukamori.archivetune.data.model.toTvSearchResult
import moe.rukamori.archivetune.data.model.toTvShelfItem
import moe.rukamori.archivetune.data.model.toTvSong
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.PlaylistSongMap
import moe.rukamori.archivetune.db.entities.SearchHistory
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.pages.HomePage
import moe.rukamori.archivetune.lyrics.LyricsHelper
import moe.rukamori.archivetune.lyrics.LyricsUtils
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.utils.SavedAccount
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.decodeSavedAccounts
import moe.rukamori.archivetune.utils.encodeSavedAccounts
import javax.inject.Inject

/**
 * Real TV view model: home/explore/search/detail/library/accounts over the
 * same innertube + Room + DataStore sources the phone app uses.
 */
@HiltViewModel
class MainViewModel
    @Inject
    constructor(
        val database: MusicDatabase,
        @ApplicationContext private val context: Context,
        private val completeLogin: CompleteYouTubeLoginUseCase,
        private val switchAccount: SwitchSavedYouTubeAccountUseCase,
        private val lyricsHelper: LyricsHelper,
    ) : ViewModel() {
        // Home
        val home = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
        val homeLoadingMore = MutableStateFlow(false)
        private var homeContinuation: String? = null
        private var homeJob: Job? = null

        // Explore
        val explore = MutableStateFlow<UiState<List<MoodGenreSection>>>(UiState.Loading)
        val selectedMoodGenre = MutableStateFlow<MoodGenre?>(null)
        val moodGenreShelves = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)

        // Quick picks (home hero + pill row), from local play history
        val quickPicks = MutableStateFlow<List<Song>>(emptyList())

        // Library
        val library = MutableStateFlow<UiState<LibraryPayload>>(UiState.Loading)
        val history = MutableStateFlow<UiState<List<Song>>>(UiState.Loading)

        // Search
        val query = MutableStateFlow("")
        val results = MutableStateFlow<UiState<List<SearchResult>>?>(null)
        val filter = MutableStateFlow(SearchFilter.ALL)
        val searchHistory = MutableStateFlow<List<SearchHistoryEntity>>(emptyList())
        val suggestions = MutableStateFlow<List<String>>(emptyList())
        val searchLoadingMore = MutableStateFlow(false)
        private var searchContinuation: String? = null
        private var searchJob: Job? = null
        private var searchMoreJob: Job? = null
        private var suggestionsJob: Job? = null
        private val recordedEntities = MutableStateFlow<List<SearchHistoryEntity>>(emptyList())

        // Detail
        val detailStack = MutableStateFlow<List<DetailPage>>(emptyList())
        private val artistChannels = mutableMapOf<String, String>()

        // Lyrics (now playing)
        val lyrics = MutableStateFlow<List<LyricLine>?>(null)
        val lyricsChecked = MutableStateFlow(false)
        private var lyricsJob: Job? = null

        // Playlists picker
        val playlists = MutableStateFlow<List<TvPlaylistEntry>>(emptyList())
        val playlistsLoading = MutableStateFlow(false)
        private var playlistsJob: Job? = null

        // Accounts
        val signedIn = MutableStateFlow(false)
        val googleAccounts = MutableStateFlow<List<GoogleAccountSession>>(emptyList())
        val activeAccountId = MutableStateFlow<String?>(null)
        val activeProfileId = MutableStateFlow<String?>(null)
        val account = MutableStateFlow<GoogleAccountSession?>(null)
        private var savedAccounts: List<SavedAccount> = emptyList()

        val updateAvailable = MutableStateFlow<AppUpdateChecker.UpdateInfo?>(null)

        init {
            refresh(Feed.HOME)
            loadAccounts()
            viewModelScope.launch {
                combine(database.quickPicks(), database.recentSongs(15)) { picks, recent ->
                    // The picks query joins related_song_map, which only the
                    // phone player populates; fall back to recent plays on TV.
                    (picks.ifEmpty { recent }).map { it.toTvSong() }
                }.collect { quickPicks.value = it }
            }
            viewModelScope.launch {
                context.dataStore.data.collect { prefs ->
                    val cookie = prefs[InnerTubeCookieKey].orEmpty()
                    signedIn.value = cookie.isNotBlank()
                    savedAccounts = decodeSavedAccounts(prefs[SavedAccountsKey].orEmpty())
                    refreshAccounts(cookie)
                    if (cookie.isNotBlank() && account.value?.thumbnailUrl == null) fetchAccountAvatar()
                }
            }
            viewModelScope.launch {
                database.searchHistory().collect { rows ->
                    val dbEntities = rows.map { row ->
                        SearchHistoryEntity(id = "q:${row.query}", title = row.query, entityType = EntityType.OTHER)
                    }
                    searchHistory.value = (recordedEntities.value + dbEntities).distinctBy { it.id }
                }
            }
            viewModelScope.launch {
                runCatching { AppUpdateChecker.checkForUpdate() }
                updateAvailable.value = AppUpdateChecker.available.value
            }
            activeProfileId.value = context.getSharedPreferences("bitchord_settings", Context.MODE_PRIVATE)
                .getString("tv_active_profile", null)
        }

        // ---------- accounts ----------

        private var cachedAvatarUrl: String? = null

        private fun SavedAccount.toSession(currentCookie: String): GoogleAccountSession {
            val profile = YouTubeProfile(
                profileId = "default:$id",
                name = name.ifBlank { "Personal" },
                handle = channelHandle.ifBlank { email },
                avatar = null,
                isBrandAccount = false,
            )
            val isCurrent = innerTubeCookie == currentCookie && currentCookie.isNotBlank()
            return GoogleAccountSession(
                accountId = id,
                email = email,
                name = name,
                thumbnailUrl = if (isCurrent) cachedAvatarUrl else null,
                signedIn = isCurrent,
                profiles = listOf(profile),
            )
        }

        private fun refreshAccounts(cookie: String) {
            val sessions = savedAccounts.map { it.toSession(cookie) }
            googleAccounts.value = sessions
            val active = sessions.firstOrNull { it.signedIn } ?: sessions.firstOrNull()
            activeAccountId.value = active?.accountId
            account.value = active
            if (activeProfileId.value == null) {
                activeProfileId.value = active?.profiles?.firstOrNull()?.profileId
            }
        }

        private fun loadAccounts() {
            viewModelScope.launch {
                val prefs = context.dataStore.data.first()
                savedAccounts = decodeSavedAccounts(prefs[SavedAccountsKey].orEmpty())
                refreshAccounts(prefs[InnerTubeCookieKey].orEmpty())
            }
        }

        fun selectProfile(accountId: String, profileId: String, profile: YouTubeProfile) {
            activeProfileId.value = profileId
            context.getSharedPreferences("bitchord_settings", Context.MODE_PRIVATE)
                .edit().putString("tv_active_profile", profileId).apply()
            val saved = savedAccounts.firstOrNull { it.id == accountId } ?: return
            if (saved.id != activeAccountId.value) {
                viewModelScope.launch { runCatching { switchAccount(saved) } }
            }
        }

        fun removeAccount(accountId: String) {
            viewModelScope.launch {
                val remaining = savedAccounts.filterNot { it.id == accountId }
                context.dataStore.edit { prefs ->
                    prefs[SavedAccountsKey] = encodeSavedAccounts(remaining)
                    if (savedAccounts.firstOrNull { it.id == accountId }?.innerTubeCookie == prefs[InnerTubeCookieKey]) {
                        prefs.remove(InnerTubeCookieKey)
                    }
                }
                savedAccounts = remaining
                refreshAccounts("")
            }
        }

        private var avatarJob: Job? = null

        private fun fetchAccountAvatar() {
            avatarJob?.cancel()
            avatarJob = viewModelScope.launch(Dispatchers.IO) {
                val thumb = YouTube.accountInfo().getOrNull()?.thumbnailUrl
                    ?: YouTube.accountChannels().getOrNull()?.firstOrNull { it.isSelected }?.thumbnailUrl
                    ?: YouTube.accountChannels().getOrNull()?.firstOrNull()?.thumbnailUrl
                if (thumb.isNullOrBlank()) {
                    android.util.Log.w("TvSignIn", "account avatar thumbnail missing")
                    return@launch
                }
                cachedAvatarUrl = thumb
                account.value = account.value?.copy(thumbnailUrl = thumb)
                googleAccounts.value = googleAccounts.value.map { existing ->
                    if (existing.accountId == activeAccountId.value) existing.copy(thumbnailUrl = thumb) else existing
                }
            }
        }

        /** Mirrors the phone's "save current account": completeLogin alone never writes SavedAccounts. */
        private suspend fun persistCurrentAsSavedAccount(session: moe.rukamori.archivetune.auth.YouTubeLoginSession) {
            val prefs = context.dataStore.data.first()
            val cookie = prefs[InnerTubeCookieKey].orEmpty()
            if (cookie.isBlank()) return
            val existing = decodeSavedAccounts(prefs[SavedAccountsKey].orEmpty())
            if (existing.any { it.innerTubeCookie == cookie }) return
            val saved = SavedAccount(
                id = java.util.UUID.randomUUID().toString(),
                name = session.accountName,
                email = session.accountEmail,
                channelHandle = session.accountChannelHandle,
                innerTubeCookie = cookie,
                visitorData = prefs[VisitorDataKey].orEmpty(),
                dataSyncId = session.authState.dataSyncId.orEmpty(),
                ytmSync = prefs[YtmSyncKey] ?: false,
                selectedYtmPlaylists = prefs[SelectedYtmPlaylistsKey].orEmpty(),
            )
            context.dataStore.edit { it[SavedAccountsKey] = encodeSavedAccounts(existing + saved) }
        }

        fun onWebSession(session: CapturedSession, mode: WebSessionMode, cb: (Boolean) -> Unit) {
            viewModelScope.launch {
                // completeLogin installs the candidate cookie globally before
                // validating it; restore the previous state on failure so a
                // bad capture can't poison every later request with 401s.
                val previousAuthState = YouTube.authState
                val result = completeLogin(session.cookie, session.visitorData, session.dataSyncId)
                if (result.isFailure) {
                    YouTube.authState = previousAuthState
                    android.util.Log.e("TvSignIn", "completeLogin failed", result.exceptionOrNull())
                } else {
                    val loginSession = result.getOrThrow()
                    persistCurrentAsSavedAccount(loginSession)
                    // Personalize immediately: reload feeds with the new auth.
                    refresh(Feed.HOME)
                    loadLibrary()
                    loadExplore()
                    fetchAccountAvatar()
                }
                cb(result.isSuccess)
            }
        }

        // ---------- home ----------

        fun refresh(@Suppress("UNUSED_PARAMETER") feed: Feed) {
            homeJob?.cancel()
            home.value = UiState.Loading
            homeJob = viewModelScope.launch(Dispatchers.IO) {
                YouTube.home().fold(
                    onSuccess = { page ->
                        homeContinuation = page.continuation
                        home.value = UiState.Success(page.sections.toTvShelves())
                    },
                    onFailure = { home.value = UiState.Error(it.message ?: "Couldn't load home") },
                )
            }
        }

        fun loadMoreHome() {
            val continuation = homeContinuation ?: return
            if (homeLoadingMore.value) return
            homeLoadingMore.value = true
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    YouTube.home(continuation).onSuccess { page ->
                        homeContinuation = page.continuation
                        val current = (home.value as? UiState.Success)?.data.orEmpty()
                        home.value = UiState.Success(current + page.sections.toTvShelves())
                    }
                } finally {
                    homeLoadingMore.value = false
                }
            }
        }

        private fun List<HomePage.Section>.toTvShelves() = mapNotNull { section ->
            val items = section.items.mapNotNull { it.toTvShelfItem() }
            if (items.isEmpty()) null else HomeShelf(
                title = section.title.orEmpty(),
                subtitle = section.label.orEmpty(),
                items = items,
                browseId = section.endpoint?.browseId,
            )
        }

        // ---------- explore ----------

        fun loadExplore() {
            viewModelScope.launch(Dispatchers.IO) {
                YouTube.moodAndGenres().fold(
                    onSuccess = { sections ->
                        explore.value = UiState.Success(
                            sections.map { section ->
                                MoodGenreSection(
                                    title = section.title,
                                    items = section.items.map { item ->
                                        MoodGenre(
                                            title = item.title,
                                            browseId = item.endpoint.browseId,
                                            params = item.endpoint.params ?: "",
                                            color = item.stripeColor.toInt(),
                                        )
                                    },
                                )
                            },
                        )
                    },
                    onFailure = { explore.value = UiState.Error(it.message ?: "Couldn't load explore") },
                )
            }
        }

        fun openMoodGenre(mood: MoodGenre) {
            selectedMoodGenre.value = mood
            moodGenreShelves.value = UiState.Loading
            viewModelScope.launch(Dispatchers.IO) {
                val browseId = mood.browseId
                if (browseId.isNullOrBlank()) {
                    moodGenreShelves.value = UiState.Error("No browse id for this mood")
                    return@launch
                }
                YouTube.browse(browseId, mood.params.ifBlank { null }).fold(
                    onSuccess = { result ->
                        moodGenreShelves.value = UiState.Success(result.items.mapNotNull { item -> val songs = item.items.mapNotNull { it.toTvShelfItem() }; if (songs.isEmpty()) null else HomeShelf(title = item.title.orEmpty(), items = songs) })
                    },
                    onFailure = { moodGenreShelves.value = UiState.Error(it.message ?: "Couldn't load this mood") },
                )
            }
        }

        fun closeMoodGenre() {
            selectedMoodGenre.value = null
        }

        // ---------- library ----------

        fun loadLibrary() {
            viewModelScope.launch {
                val liked = database.likedSongsByCreateDateAsc().first().map { it.toTvSong() }
                val all = database.allSongs().first().map { it.toTvSong() }
                val local = withContext(Dispatchers.IO) {
                    WearUsbMusic.scanAdditional(context, all)
                }
                val playlistRows = database.playlists(PlaylistSortType.NAME, false).first()
                val shelves = buildList {
                    if (playlistRows.isNotEmpty()) {
                        add(
                            HomeShelf(
                                title = "Your Playlists",
                                items = playlistRows.map { playlist ->
                                    moe.rukamori.archivetune.data.model.ShelfItem(
                                        title = playlist.playlist.name,
                                        subtitle = "${playlist.songCount} songs",
                                        browseId = playlist.playlist.id,
                                        type = BrowseType.PLAYLIST,
                                    )
                                },
                            ),
                        )
                    }
                }
                val likedIds = liked.map { it.videoId }.toSet()
                library.value = UiState.Success(
                    LibraryPayload(
                        likedSongs = liked,
                        librarySongs = (all + local).distinctBy { it.videoId }.filterNot { it.videoId in likedIds },
                        shelves = shelves,
                    ),
                )
            }
        }

        fun loadHistory() {
            viewModelScope.launch {
                history.value = UiState.Success(database.recentSongs(100).first().map { it.toTvSong() })
            }
        }

        // ---------- search ----------

        fun onQueryChange(value: String) {
            query.value = value
            if (results.value != null) results.value = null
            suggestionsJob?.cancel()
            if (value.isBlank()) {
                suggestions.value = emptyList()
                return
            }
            suggestionsJob = viewModelScope.launch {
                kotlinx.coroutines.delay(250)
                suggestions.value = YouTube.searchSuggestions(value).getOrNull()?.queries.orEmpty()
            }
        }

        fun searchFor(q: String) {
            query.value = q
            submitSearch()
        }

        fun onFilterChange(newFilter: SearchFilter) {
            filter.value = newFilter
            if (query.value.isNotBlank()) submitSearch()
        }

        fun submitSearch() {
            val q = query.value.trim()
            if (q.isBlank()) {
                results.value = null
                return
            }
            searchJob?.cancel()
            results.value = UiState.Loading
            searchJob = viewModelScope.launch(Dispatchers.IO) {
                runCatching { database.insert(SearchHistory(query = q)) }
                val coreFilter = filter.value.toCoreFilter()
                if (coreFilter == null) {
                    YouTube.searchSummary(q).fold(
                        onSuccess = { page ->
                            searchContinuation = null
                            val items = page.summaries.flatMap { section -> section.items }.mapNotNull { it.toTvSearchResult() }
                            results.value = UiState.Success(items.topFirst())
                        },
                        onFailure = { results.value = UiState.Error(it.message ?: "Search failed") },
                    )
                } else {
                    YouTube.search(q, coreFilter).fold(
                        onSuccess = { result ->
                            searchContinuation = result.continuation
                            results.value = UiState.Success(result.items.mapNotNull { it.toTvSearchResult() })
                        },
                        onFailure = { results.value = UiState.Error(it.message ?: "Search failed") },
                    )
                }
            }
        }

        private fun List<SearchResult>.topFirst(): List<SearchResult> {
            val top = firstOrNull { it is SearchResult.TopTrack } ?: return this
            return listOf(top) + filterNot { it === top }
        }

        fun loadMoreSearchResults() {
            val continuation = searchContinuation ?: return
            if (searchLoadingMore.value) return
            searchMoreJob?.cancel()
            searchLoadingMore.value = true
            searchMoreJob = viewModelScope.launch(Dispatchers.IO) {
                try {
                    YouTube.searchContinuation(continuation).onSuccess { result ->
                        searchContinuation = result.continuation
                        val current = (results.value as? UiState.Success)?.data.orEmpty()
                        results.value = UiState.Success(current + result.items.mapNotNull { it.toTvSearchResult() })
                    }
                } finally {
                    searchLoadingMore.value = false
                }
            }
        }

        fun recordEntity(entity: SearchHistoryEntity) {
            val updated = (listOf(entity) + recordedEntities.value).distinctBy { it.id }.take(20)
            recordedEntities.value = updated
            searchHistory.value = (updated + searchHistory.value).distinctBy { it.id }
        }

        fun clearSearchHistory() {
            recordedEntities.value = emptyList()
            viewModelScope.launch { database.clearSearchHistory() }
        }

        private fun SearchFilter.toCoreFilter(): YouTube.SearchFilter? = when (this) {
            SearchFilter.ALL -> null
            SearchFilter.SONGS -> YouTube.SearchFilter.FILTER_SONG
            SearchFilter.VIDEOS -> YouTube.SearchFilter.FILTER_VIDEO
            SearchFilter.ALBUMS -> YouTube.SearchFilter.FILTER_ALBUM
            SearchFilter.ARTISTS -> YouTube.SearchFilter.FILTER_ARTIST
            SearchFilter.PLAYLISTS -> YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST
        }

        // ---------- detail ----------

        fun openDetail(browseId: String, title: String, subtitle: String, thumbnailUrl: String?, type: BrowseType) {
            detailStack.value = detailStack.value.filterNot { it.browseId == browseId } + DetailPage(
                browseId = browseId,
                title = title,
                subtitle = subtitle,
                thumbnailUrl = thumbnailUrl,
                type = type,
            )
            viewModelScope.launch(Dispatchers.IO) { loadDetail(browseId, type) }
        }

        private suspend fun loadDetail(browseId: String, type: BrowseType) {
            fun update(transform: (DetailPage) -> DetailPage) {
                detailStack.value = detailStack.value.map { page ->
                    if (page.browseId == browseId) transform(page) else page
                }
            }
            when (type) {
                BrowseType.ALBUM -> YouTube.album(browseId).fold(
                    onSuccess = { page ->
                        update { current ->
                            current.copy(
                                title = page.album.title,
                                subtitle = page.album.artists.orEmpty().joinToString { it.name },
                                thumbnailUrl = page.album.thumbnail,
                                songs = UiState.Success(page.songs.map { it.toTvSong() }),
                                sections = if (page.otherVersions.isNotEmpty()) {
                                    listOf(HomeShelf(title = "Other versions", items = page.otherVersions.map { it.toTvShelfItem() }))
                                } else {
                                    emptyList()
                                },
                            )
                        }
                    },
                    onFailure = { error -> update { it.copy(songs = UiState.Error(error.messageSafe())) } },
                )
                BrowseType.PLAYLIST -> YouTube.playlist(browseId).fold(
                    onSuccess = { page ->
                        update { current ->
                            current.copy(
                                title = page.playlist.title,
                                subtitle = listOfNotNull(page.playlist.author?.name, page.playlist.songCountText).joinToString(" • "),
                                thumbnailUrl = page.playlist.thumbnail,
                                songs = UiState.Success(page.songs.map { it.toTvSong() }),
                            )
                        }
                    },
                    onFailure = { error -> update { it.copy(songs = UiState.Error(error.messageSafe())) } },
                )
                BrowseType.ARTIST -> YouTube.artist(browseId).fold(
                    onSuccess = { page ->
                        page.artist.channelId?.let { artistChannels[browseId] = it }
                        val topSongs = page.sections.firstOrNull { section ->
                            section.items.any { it is SongItem }
                        }?.items?.filterIsInstance<SongItem>()?.map { it.toTvSong() }.orEmpty()
                        update { current ->
                            current.copy(
                                title = page.artist.title,
                                thumbnailUrl = page.artist.thumbnail,
                                songs = UiState.Success(topSongs),
                                sections = page.sections.mapNotNull { section ->
                                    val items = section.items.mapNotNull { it.toTvShelfItem() }
                                    if (items.isEmpty()) null else HomeShelf(title = section.title, items = items)
                                },
                                description = page.description,
                                subscriberCountText = page.artist.subscriberCountText,
                                subscription = DetailPage.Subscription(subscribed = null),
                            )
                        }
                    },
                    onFailure = { error -> update { it.copy(songs = UiState.Error(error.messageSafe())) } },
                )
                BrowseType.OTHER -> YouTube.album(browseId).fold(
                    onSuccess = { page ->
                        update { current ->
                            current.copy(
                                title = page.album.title,
                                songs = UiState.Success(page.songs.map { it.toTvSong() }),
                            )
                        }
                    },
                    onFailure = {
                        YouTube.playlist(browseId).fold(
                            onSuccess = { page ->
                                update { current ->
                                    current.copy(
                                        title = page.playlist.title,
                                        songs = UiState.Success(page.songs.map { it.toTvSong() }),
                                    )
                                }
                            },
                            onFailure = { error -> update { it.copy(songs = UiState.Error(error.messageSafe())) } },
                        )
                    },
                )
            }
            Unit
        }

        private fun Throwable.messageSafe(): String = message ?: "Couldn't load this page"

        fun toggleSubscription(browseId: String) {
            val page = detailStack.value.lastOrNull { it.browseId == browseId } ?: return
            val currently = page.subscription.subscribed ?: false
            detailStack.value = detailStack.value.map {
                if (it.browseId == browseId) it.copy(subscription = DetailPage.Subscription(subscribed = !currently)) else it
            }
            viewModelScope.launch(Dispatchers.IO) {
                when (page.type) {
                    BrowseType.ARTIST -> {
                        val channelId = artistChannels[browseId] ?: YouTube.getChannelId(browseId)
                        if (channelId.isNotBlank()) {
                            runCatching { YouTube.subscribeChannel(channelId, !currently) }
                        }
                    }
                    BrowseType.PLAYLIST -> runCatching { YouTube.likePlaylist(browseId, !currently) }
                    else -> Unit
                }
            }
        }

        fun clearDetail() {
            detailStack.value = emptyList()
        }

        fun closeDetail() {
            detailStack.value = detailStack.value.dropLast(1)
        }

        // ---------- likes ----------

        fun toggleLike(videoId: String) {
            if (videoId.isBlank()) return
            val overrides = LikeState.overrides.value.toMutableMap()
            val nowLiked = overrides[videoId] == LikeStatus.LIKE
            val next = if (nowLiked) LikeStatus.INDIFFERENT else LikeStatus.LIKE
            overrides[videoId] = next
            LikeState.overrides.value = overrides
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    val song = database.song(videoId).first()
                    song?.let { database.update(it.song.toggleLike()) }
                        ?: YouTube.likeVideo(videoId, next == LikeStatus.LIKE)
                }
            }
        }

        // ---------- lyrics ----------

        fun loadLyrics(videoId: String, title: String, artist: String, durationMs: Long, album: String?) {
            lyricsJob?.cancel()
            lyricsChecked.value = false
            lyrics.value = null
            lyricsJob = viewModelScope.launch(Dispatchers.IO) {
                val metadata = MediaMetadata(
                    id = videoId,
                    title = title,
                    artists = if (artist.isNotBlank()) listOf(MediaMetadata.Artist(id = null, name = artist)) else emptyList(),
                    duration = (durationMs / 1000).toInt(),
                    album = album?.let { MediaMetadata.Album(id = "", title = it) },
                )
                val cached = runCatching { database.lyrics(videoId).first()?.lyrics }.getOrNull()
                val raw = cached?.takeIf { it.isNotBlank() }
                    ?: runCatching { lyricsHelper.getLyrics(metadata) }.getOrDefault("")
                lyrics.value = parseLyricLines(raw)
                lyricsChecked.value = true
            }
        }

        private fun parseLyricLines(raw: String): List<LyricLine>? {
            if (raw.isBlank()) return null
            // Same parsers mobile uses (LyricsUtils): TTML from BetterLyrics/Apple
            // providers and line-synced LRC both arrive here.
            val synced = when {
                LyricsUtils.isTtml(raw) -> LyricsUtils.parseTtml(raw)
                LyricsUtils.isLineSyncedLrc(raw) -> LyricsUtils.parseLyrics(raw)
                else -> emptyList()
            }
            if (synced.isNotEmpty()) {
                return synced
                    .filter { it.text.isNotBlank() }
                    .map { LyricLine(text = it.text, timeMs = it.time) }
                    .ifEmpty { null }
            }
            val plain = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            return plain.map { LyricLine(text = it, timeMs = 0L) }.ifEmpty { null }
        }

        // ---------- playlists picker ----------

        fun loadPlaylists() {
            playlistsJob?.cancel()
            playlistsLoading.value = true
            playlistsJob = viewModelScope.launch {
                try {
                    val rows = database.playlists(PlaylistSortType.NAME, false).first()
                    playlists.value = rows.map { row ->
                        TvPlaylistEntry(
                            playlistId = row.playlist.id,
                            title = row.playlist.name,
                            subtitle = "${row.songCount} songs",
                        )
                    }
                } finally {
                    playlistsLoading.value = false
                }
            }
        }

        fun createPlaylist(name: String, privacy: PlaylistPrivacy, song: Song) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { YouTube.createPlaylist(name, listOf(song.videoId)) }
                loadPlaylists()
            }
        }

        fun addToPlaylists(
            entries: List<TvPlaylistEntry>,
            song: Song,
            cb: (added: Int, already: Int, ignored: Int) -> Unit,
        ) {
            viewModelScope.launch(Dispatchers.IO) {
                var added = 0
                var already = 0
                for (entry in entries) {
                    val remoteId = entry.playlistId
                    val existing = runCatching { database.playlistSongs(remoteId).first() }.getOrNull().orEmpty()
                    if (existing.any { it.map.songId == song.videoId }) {
                        already++
                        continue
                    }
                    val success = if (remoteId.startsWith("VL") || remoteId.startsWith("PL") || remoteId.startsWith("OLAK")) {
                        runCatching {
                            YouTube.addToPlaylist(remoteId, song.videoId).getOrThrow()
                        }.isSuccess
                    } else {
                        runCatching {
                            database.insert(
                                PlaylistSongMap(songId = song.videoId, playlistId = remoteId, position = existing.size),
                            )
                        }.isSuccess
                    }
                    if (success) added++
                }
                withContext(Dispatchers.Main) { cb(added, already, 0) }
            }
        }

        enum class Feed { HOME }
    }
