package dev.nfish.biliaudio.data

import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class FavoriteList(val id: String, val name: String, val videos: List<Video>)

/**
 * Local named favorite lists with ordered, bvid-deduplicated video entries.
 * Stores video metadata keyed by BV id only; never stream URLs or credentials.
 */
class Favorites(read: () -> String, private val write: (String) -> Unit) {
    private val _lists = MutableStateFlow(FavoritesCodec.decode(runCatching(read).getOrDefault("")))
    val lists: StateFlow<List<FavoriteList>> = _lists.asStateFlow()

    private val _entries = MutableStateFlow(defaultVideos(_lists.value))
    val entries: StateFlow<List<Video>> = _entries.asStateFlow()

    @Synchronized
    fun createList(name: String): FavoriteList? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val created = FavoriteList(UUID.randomUUID().toString(), trimmed, emptyList())
        persist(_lists.value + created)
        return created
    }

    @Synchronized
    fun renameList(listId: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty() || _lists.value.none { it.id == listId }) return false
        persist(_lists.value.map { if (it.id == listId) it.copy(name = trimmed) else it })
        return true
    }

    @Synchronized
    fun deleteList(listId: String): Boolean {
        if (listId == DEFAULT_LIST_ID || _lists.value.none { it.id == listId }) return false
        persist(_lists.value.filter { it.id != listId })
        return true
    }

    @Synchronized
    fun toggle(video: Video, listId: String = DEFAULT_LIST_ID) {
        if (_lists.value.none { it.id == listId }) return
        val next = _lists.value.map { list ->
            if (list.id != listId) list
            else {
                val exists = list.videos.any { it.bvid == video.bvid }
                val videos = if (exists) list.videos.filter { it.bvid != video.bvid } else list.videos + video
                list.copy(videos = videos)
            }
        }
        persist(next)
    }

    @Synchronized
    fun setMemberships(video: Video, listIds: Set<String>) {
        val next = _lists.value.map { list ->
            val shouldInclude = list.id in listIds
            val isPresent = list.videos.any { it.bvid == video.bvid }
            when {
                shouldInclude && !isPresent -> list.copy(videos = list.videos + video)
                !shouldInclude && isPresent -> list.copy(videos = list.videos.filter { it.bvid != video.bvid })
                else -> list
            }
        }
        persist(next)
    }

    @Synchronized
    fun removeFromList(listId: String, bvid: String) {
        val target = _lists.value.firstOrNull { it.id == listId } ?: return
        if (target.videos.none { it.bvid == bvid }) return
        persist(_lists.value.map { list ->
            if (list.id == listId) list.copy(videos = list.videos.filter { it.bvid != bvid }) else list
        })
    }

    private fun persist(next: List<FavoriteList>) {
        write(FavoritesCodec.encode(next))
        _lists.value = next
        _entries.value = defaultVideos(next)
    }

    private fun defaultVideos(lists: List<FavoriteList>): List<Video> =
        lists.firstOrNull { it.id == DEFAULT_LIST_ID }?.videos.orEmpty()

    companion object {
        const val DEFAULT_LIST_ID = "default"
        const val DEFAULT_LIST_NAME = "默认收藏"
    }
}

internal object FavoritesCodec {
    private const val STORAGE_VERSION = 2

    fun encode(lists: List<FavoriteList>): String = JSONObject().apply {
        put("version", STORAGE_VERSION)
        put("lists", JSONArray().apply {
            lists.forEach { list ->
                put(JSONObject().apply {
                    put("id", list.id)
                    put("name", list.name)
                    put("videos", encodeVideos(list.videos))
                })
            }
        })
    }.toString()

    fun decode(value: String): List<FavoriteList> {
        val trimmed = value.trim()
        return when {
            trimmed.startsWith("[") -> runCatching {
                listOf(FavoriteList(Favorites.DEFAULT_LIST_ID, Favorites.DEFAULT_LIST_NAME, decodeVideos(JSONArray(trimmed))))
            }.getOrElse { defaultFallback() }

            trimmed.startsWith("{") -> runCatching {
                val root = JSONObject(trimmed)
                val listsArray = root.optJSONArray("lists")
                val decoded = if (listsArray == null) emptyList() else {
                    (0 until listsArray.length()).mapNotNull { index ->
                        runCatching {
                            val obj = listsArray.getJSONObject(index)
                            val id = obj.requireString("id").trim()
                            val name = obj.requireString("name").trim()
                            require(id.isNotEmpty() && name.isNotEmpty())
                            val videos = obj.optJSONArray("videos")?.let(::decodeVideos).orEmpty()
                            FavoriteList(id, name, videos)
                        }.getOrNull()
                    }.distinctBy { it.id }
                }
                if (decoded.any { it.id == Favorites.DEFAULT_LIST_ID }) decoded else defaultFallback() + decoded
            }.getOrElse { defaultFallback() }

            else -> defaultFallback()
        }
    }

    private fun defaultFallback(): List<FavoriteList> =
        listOf(FavoriteList(Favorites.DEFAULT_LIST_ID, Favorites.DEFAULT_LIST_NAME, emptyList()))

    private fun encodeVideos(videos: List<Video>): JSONArray = JSONArray().apply {
        videos.forEach { v ->
            put(JSONObject().apply {
                put("bvid", v.bvid)
                put("title", v.title)
                put("author", v.author)
                put("cover", v.cover)
                put("duration", v.duration)
            })
        }
    }

    private fun decodeVideos(array: JSONArray): List<Video> =
        (0 until array.length()).mapNotNull { index ->
            runCatching {
                val o = array.getJSONObject(index)
                val video = Video(
                    o.requireString("bvid"),
                    o.requireString("title"),
                    o.requireString("author"),
                    o.requireString("cover"),
                    o.requireString("duration")
                )
                require(BvidInput.extract(video.bvid) == video.bvid)
                video
            }.getOrNull()
        }.distinctBy { it.bvid }

    private fun JSONObject.requireString(key: String): String {
        require(!isNull(key))
        return getString(key)
    }
}
