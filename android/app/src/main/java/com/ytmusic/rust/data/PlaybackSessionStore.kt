package com.ytmusic.rust.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import uniffi.ytmusic_core.ArtistRef
import uniffi.ytmusic_core.RepeatMode
import uniffi.ytmusic_core.Track

data class SavedPlaybackSession(
    val tracks: List<Track>,
    val currentIndex: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeatMode: RepeatMode
)

object PlaybackSessionStore {
    private const val PREFS_NAME = "rustmusic_playback_session"
    private const val KEY_TRACKS_JSON = "tracks_json"
    private const val KEY_INDEX = "current_index"
    private const val KEY_POSITION_MS = "position_ms"
    private const val KEY_START_OFFSET = "saved_start_offset"
    private const val KEY_SHUFFLE = "shuffle"
    private const val KEY_REPEAT = "repeat_mode"
    private const val MAX_SAVED_TRACKS = 80

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var savedStartOffset: Int = 0

    fun save(
        context: Context,
        tracks: List<Track>,
        currentIndex: Int,
        positionMs: Long,
        shuffle: Boolean,
        repeatMode: RepeatMode
    ) {
        if (tracks.isEmpty()) {
            clear(context)
            return
        }
        val safeIdx = currentIndex.coerceIn(0, tracks.lastIndex)
        val half = MAX_SAVED_TRACKS / 2
        val start = (safeIdx - half).coerceAtLeast(0).coerceAtMost((tracks.size - MAX_SAVED_TRACKS).coerceAtLeast(0))
        val end = (start + MAX_SAVED_TRACKS).coerceAtMost(tracks.size)
        val sliced = tracks.subList(start, end)
        val relIndex = (safeIdx - start).coerceIn(0, sliced.lastIndex)
        savedStartOffset = start

        val arr = JSONArray()
        for (tr in sliced) {
            val artistsArr = JSONArray()
            for (art in tr.artists) {
                artistsArr.put(
                    JSONObject().apply {
                        put("name", art.name)
                        if (art.browseId != null) put("browseId", art.browseId)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("videoId", tr.videoId)
                    put("title", tr.title)
                    put("artists", artistsArr)
                    put("artistDisplay", tr.artistDisplay)
                    if (tr.albumTitle != null) put("albumTitle", tr.albumTitle)
                    if (tr.albumBrowseId != null) put("albumBrowseId", tr.albumBrowseId)
                    if (tr.durationText != null) put("durationText", tr.durationText)
                    val durMs = tr.durationMs
                    if (durMs != null) put("durationMs", durMs.toLong())
                    if (tr.thumbnailUrl != null) put("thumbnailUrl", tr.thumbnailUrl)
                    put("isExplicit", tr.isExplicit)
                    put("isVideo", tr.isVideo)
                }
            )
        }

        prefs(context).edit()
            .putString(KEY_TRACKS_JSON, arr.toString())
            .putInt(KEY_INDEX, relIndex)
            .putInt(KEY_START_OFFSET, start)
            .putLong(KEY_POSITION_MS, positionMs.coerceAtLeast(0L))
            .putBoolean(KEY_SHUFFLE, shuffle)
            .putString(KEY_REPEAT, repeatMode.name)
            .apply()
    }

    fun updatePosition(context: Context, currentIndex: Int, positionMs: Long) {
        val sp = prefs(context)
        if (!sp.contains(KEY_TRACKS_JSON)) return
        val offset = sp.getInt(KEY_START_OFFSET, savedStartOffset)
        savedStartOffset = offset
        val relIndex = (currentIndex - offset).coerceAtLeast(0)
        sp.edit()
            .putInt(KEY_INDEX, relIndex)
            .putLong(KEY_POSITION_MS, positionMs.coerceAtLeast(0L))
            .apply()
    }

    fun load(context: Context): SavedPlaybackSession? {
        val sp = prefs(context)
        val raw = sp.getString(KEY_TRACKS_JSON, null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            val tracks = ArrayList<Track>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val artistsArr = obj.optJSONArray("artists")
                val artists = mutableListOf<ArtistRef>()
                if (artistsArr != null) {
                    for (j in 0 until artistsArr.length()) {
                        val ao = artistsArr.getJSONObject(j)
                        val name = ao.optString("name", "")
                        val bid = ao.optString("browseId", "").takeIf { it.isNotEmpty() }
                        if (name.isNotEmpty()) artists.add(ArtistRef(name, bid))
                    }
                }
                val videoId = obj.optString("videoId", "")
                if (videoId.isEmpty()) continue
                val durLong = if (obj.has("durationMs")) obj.optLong("durationMs", 0L) else 0L
                tracks.add(
                    Track(
                        videoId = videoId,
                        title = obj.optString("title", ""),
                        artists = artists,
                        artistDisplay = obj.optString("artistDisplay", ""),
                        albumTitle = obj.optString("albumTitle", "").takeIf { it.isNotEmpty() },
                        albumBrowseId = obj.optString("albumBrowseId", "").takeIf { it.isNotEmpty() },
                        durationText = obj.optString("durationText", "").takeIf { it.isNotEmpty() },
                        durationMs = durLong.takeIf { it > 0L }?.toULong(),
                        thumbnailUrl = obj.optString("thumbnailUrl", "").takeIf { it.isNotEmpty() },
                        isExplicit = obj.optBoolean("isExplicit", false),
                        isVideo = obj.optBoolean("isVideo", false)
                    )
                )
            }
            if (tracks.isEmpty()) return null
            val idx = sp.getInt(KEY_INDEX, 0).coerceIn(0, tracks.lastIndex)
            val pos = sp.getLong(KEY_POSITION_MS, 0L).coerceAtLeast(0L)
            val shuffle = sp.getBoolean(KEY_SHUFFLE, false)
            val repeat = sp.getString(KEY_REPEAT, null)
                ?.let { name -> RepeatMode.entries.firstOrNull { it.name == name } }
                ?: RepeatMode.OFF
            savedStartOffset = 0
            sp.edit().putInt(KEY_START_OFFSET, 0).apply()
            SavedPlaybackSession(tracks, idx, pos, shuffle, repeat)
        }.getOrNull()
    }

    fun clear(context: Context) {
        savedStartOffset = 0
        prefs(context).edit().clear().apply()
    }
}
