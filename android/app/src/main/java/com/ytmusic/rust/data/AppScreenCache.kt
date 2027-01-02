package com.ytmusic.rust.data

import uniffi.ytmusic_core.BrowseCard
import uniffi.ytmusic_core.LocalPlaylist
import uniffi.ytmusic_core.SearchFilter
import uniffi.ytmusic_core.Shelf
import uniffi.ytmusic_core.Track

/**
 * Session-scoped in-memory cache so switching bottom tabs never drops content or
 * triggers redundant network reloads. Tabs explicitly reload only when re-tapped
 * while active, pulled/refreshed manually, or when account/library mutations occur.
 */
object AppScreenCache {
    var homeSelectedTab: Int = 0
    var homeShelves: List<Shelf>? = null
    var exploreShelves: List<Shelf>? = null
    var homeContinuation: String? = null
    var homeMixShelf: Shelf? = null
    var homeLoadedAuthVersion: Int = -1
    var isConfirmedOffline: Boolean = false
    var offlineShuffleSeed: Long = System.currentTimeMillis()

    var librarySelectedTab: Int = 0
    var libraryLiked: List<Track>? = null
    var libraryRemotePlaylists: List<BrowseCard>? = null
    var libraryLocalPlaylists: List<LocalPlaylist>? = null
    var libraryHistory: List<Track>? = null
    var sessionUnlikedIds: MutableSet<String> = mutableSetOf()
    var libraryLoadedAuthVersion: Int = -1
    var libraryLoadedRefreshVersion: Int = -1

    var searchQuery: String = ""
    var searchSubmittedQuery: String = ""
    var searchFilter: SearchFilter = SearchFilter.ALL
    var searchShelves: List<Shelf> = emptyList()
    var searchCacheByFilter: MutableMap<SearchFilter, List<Shelf>> = mutableMapOf()
    var searchContinuationByFilter: MutableMap<SearchFilter, String?> = mutableMapOf()
    var searchAllSongsFallbackContinuation: String? = null
    var searchAllSongsFallbackLoaded: Boolean = false
    var searchHistory: List<String> = emptyList()
    var searchRecommendations: List<String> = emptyList()
    var searchRecsAuthVersion: Int = -1

    var dynamicPlaceholders: List<String> = emptyList()
    var placeholdersAuthVersion: Int = -1

    var activeSettingsCategory: String? = null

    fun clearAuthCaches() {
        homeShelves = null
        exploreShelves = null
        homeContinuation = null
        homeMixShelf = null
        homeLoadedAuthVersion = -1
        libraryLiked = null
        libraryRemotePlaylists = null
        libraryLocalPlaylists = null
        libraryHistory = null
        sessionUnlikedIds.clear()
        libraryLoadedAuthVersion = -1
        libraryLoadedRefreshVersion = -1
        searchRecommendations = emptyList()
        searchRecsAuthVersion = -1
        dynamicPlaceholders = emptyList()
        placeholdersAuthVersion = -1
    }
}
