package dev.nfish.biliaudio.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Favorite videos in the order they were added (also the sequential play order).
 * Stores video metadata keyed by BV id only; never stream URLs or credentials.
 */
class Favorites(read: () -> String, private val write: (String) -> Unit) {
    private val _entries = MutableStateFlow(FavoritesCodec.decode(runCatching(read).getOrDefault("")))
    val entries = _entries.asStateFlow()

    @Synchronized
    fun toggle(video: Video) {
        val current = _entries.value
        val next = if (current.any { it.bvid == video.bvid }) current.filter { it.bvid != video.bvid }
        else current + video
        write(FavoritesCodec.encode(next))
        _entries.value = next
    }
}

internal object FavoritesCodec {
    fun encode(videos: List<Video>): String = JSONArray().apply {
        videos.forEach { v -> put(JSONObject().apply {
            put("bvid", v.bvid); put("title", v.title); put("author", v.author)
            put("cover", v.cover); put("duration", v.duration)
        }) }
    }.toString()

    fun decode(value: String): List<Video> = runCatching {
        val array = JSONArray(value)
        (0 until array.length()).mapNotNull { index -> runCatching {
            val o = array.getJSONObject(index)
            val video = Video(o.getString("bvid"), o.getString("title"), o.getString("author"),
                o.getString("cover"), o.getString("duration"))
            require(BvidInput.extract(video.bvid) == video.bvid)
            video
        }.getOrNull() }.distinctBy { it.bvid }
    }.getOrDefault(emptyList())
}
