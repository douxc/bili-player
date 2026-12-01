package dev.nfish.biliaudio.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoritesTest {
    private fun video(bvid: String, title: String = "标题 $bvid") =
        Video(bvid, title, "UP 主", "https://cover.example/$bvid.jpg", "03:21")

    private fun v1Json(vararg videos: Video): String = JSONArray().apply {
        videos.forEach { v ->
            put(JSONObject().apply {
                put("bvid", v.bvid)
                put("title", v.title)
                put("author", v.author)
                put("cover", v.cover)
                put("duration", v.duration)
            })
        }
    }.toString()

    @Test
    fun emptyCorruptedAndThrowingStorageInitializesWithEmptyDefaultList() {
        listOf("", "   ", "{broken", "[broken", "null", "123").forEach { raw ->
            val store = Favorites({ raw }, {})
            assertEquals(
                listOf(FavoriteList(Favorites.DEFAULT_LIST_ID, Favorites.DEFAULT_LIST_NAME, emptyList())),
                store.lists.value
            )
            assertTrue(store.entries.value.isEmpty())
        }

        val throwingStore = Favorites({ error("read failed") }, {})
        assertEquals(
            listOf(FavoriteList(Favorites.DEFAULT_LIST_ID, Favorites.DEFAULT_LIST_NAME, emptyList())),
            throwingStore.lists.value
        )
        assertTrue(throwingStore.entries.value.isEmpty())
    }

    @Test
    fun legacyV1JsonArrayMigratesIntoDefaultListWithOrderAndDeduplication() {
        val v1 = video("BV1xx411c7mD", "第一首")
        val v2 = video("BV1yy411c7mD", "第二首")
        val array = JSONArray(v1Json(v1, v1.copy(title = "重复BV"), v2)).apply {
            put(JSONObject().put("bvid", "invalid-bvid").put("title", "坏数据").put("author", "a").put("cover", "c").put("duration", "1:00"))
            put(JSONObject().put("bvid", "BV1zz411c7mD").put("title", "缺字段"))
            put("not-an-object")
        }

        val store = Favorites({ array.toString() }, {})

        assertEquals(1, store.lists.value.size)
        val defaultList = store.lists.value.single()
        assertEquals(Favorites.DEFAULT_LIST_ID, defaultList.id)
        assertEquals(Favorites.DEFAULT_LIST_NAME, defaultList.name)
        assertEquals(listOf(v1, v2), defaultList.videos)
        assertEquals(listOf(v1, v2), store.entries.value)
    }

    @Test
    fun v2JsonDecodesWithValidationDeduplicationAndDefaultListFallback() {
        val v1 = video("BV1xx411c7mD")
        val v2 = video("BV1yy411c7mD")
        val raw = JSONObject().apply {
            put("version", 2)
            put("lists", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", "custom-1")
                    put("name", "  工作BGM  ")
                    put("videos", JSONArray(v1Json(v1, v1, v2)).apply {
                        put(JSONObject().put("bvid", "bad").put("title", "t").put("author", "a").put("cover", "c").put("duration", "0:10"))
                    })
                })
                put(JSONObject().apply {
                    put("id", "custom-1")
                    put("name", "重复ID应忽略")
                    put("videos", JSONArray())
                })
                put(JSONObject().apply {
                    put("id", "   ")
                    put("name", "空白ID")
                    put("videos", JSONArray())
                })
                put(JSONObject().apply {
                    put("id", "custom-blank-name")
                    put("name", "   ")
                    put("videos", JSONArray())
                })
                put("malformed-entry")
            })
        }.toString()

        val store = Favorites({ raw }, {})

        assertEquals(2, store.lists.value.size)
        assertEquals(FavoriteList(Favorites.DEFAULT_LIST_ID, Favorites.DEFAULT_LIST_NAME, emptyList()), store.lists.value[0])
        assertEquals(FavoriteList("custom-1", "工作BGM", listOf(v1, v2)), store.lists.value[1])
        assertTrue(store.entries.value.isEmpty())
    }

    @Test
    fun createListEnforcesNonBlankTrimmedNameAndPersists() {
        var saved = ""
        var writeCount = 0
        val store = Favorites({ saved }, { saved = it; writeCount++ })

        assertNull(store.createList(""))
        assertNull(store.createList("   \t\n "))
        assertEquals(0, writeCount)

        val created = store.createList("  夜间纯音乐  ")
        assertNotNull(created)
        assertEquals("夜间纯音乐", created!!.name)
        assertNotEquals(Favorites.DEFAULT_LIST_ID, created.id)
        assertTrue(created.id.isNotBlank())
        assertTrue(created.videos.isEmpty())
        assertEquals(1, writeCount)
        assertEquals(2, store.lists.value.size)

        val restored = Favorites({ saved }, {})
        assertEquals(store.lists.value, restored.lists.value)
    }

    @Test
    fun renameListTrimsNameAllowsDefaultListAndRejectsBlankOrMissing() {
        var saved = ""
        var writeCount = 0
        val store = Favorites({ saved }, { saved = it; writeCount++ })
        val custom = store.createList("列表A")!!
        writeCount = 0

        assertFalse(store.renameList(custom.id, "   "))
        assertFalse(store.renameList("missing-id", "有效名字"))
        assertEquals(0, writeCount)

        assertTrue(store.renameList(Favorites.DEFAULT_LIST_ID, "  我的默认  "))
        assertTrue(store.renameList(custom.id, "  学习歌单  "))
        assertEquals(2, writeCount)
        assertEquals("我的默认", store.lists.value.first { it.id == Favorites.DEFAULT_LIST_ID }.name)
        assertEquals("学习歌单", store.lists.value.first { it.id == custom.id }.name)

        val restored = Favorites({ saved }, {})
        assertEquals(store.lists.value, restored.lists.value)
    }

    @Test
    fun deleteListProtectsDefaultListAndRemovesCustomList() {
        var saved = ""
        var writeCount = 0
        val store = Favorites({ saved }, { saved = it; writeCount++ })
        val custom = store.createList("临时")!!
        writeCount = 0

        assertFalse(store.deleteList(Favorites.DEFAULT_LIST_ID))
        assertFalse(store.deleteList("non-existent"))
        assertEquals(0, writeCount)

        assertTrue(store.deleteList(custom.id))
        assertEquals(1, writeCount)
        assertEquals(listOf(Favorites.DEFAULT_LIST_ID), store.lists.value.map { it.id })

        val restored = Favorites({ saved }, {})
        assertEquals(store.lists.value, restored.lists.value)
    }

    @Test
    fun toggleAddsRemovesInOrderAndSyncsEntriesToDefaultList() {
        var saved = ""
        var writeCount = 0
        val store = Favorites({ saved }, { saved = it; writeCount++ })
        val custom = store.createList("自定义")!!
        val v1 = video("BV1xx411c7mD")
        val v2 = video("BV1yy411c7mD")
        writeCount = 0

        store.toggle(v1)
        store.toggle(v2)
        store.toggle(v1, custom.id)
        store.toggle(v1, "unknown-list")

        assertEquals(3, writeCount)
        assertEquals(listOf(v1, v2), store.entries.value)
        assertEquals(listOf(v1), store.lists.value.first { it.id == custom.id }.videos)

        store.toggle(v1)
        assertEquals(listOf(v2), store.entries.value)
        assertEquals(listOf(v1), store.lists.value.first { it.id == custom.id }.videos)

        val restored = Favorites({ saved }, {})
        assertEquals(store.lists.value, restored.lists.value)
    }

    @Test
    fun setMembershipsUpdatesMultipleListsAtomicallyAndPreservesOrder() {
        var saved = ""
        var writeCount = 0
        val store = Favorites({ saved }, { saved = it; writeCount++ })
        val listA = store.createList("A")!!
        val listB = store.createList("B")!!
        val v1 = video("BV1xx411c7mD")
        val v2 = video("BV1yy411c7mD")
        val v3 = video("BV1zz411c7mD")

        store.toggle(v1, Favorites.DEFAULT_LIST_ID)
        store.toggle(v2, Favorites.DEFAULT_LIST_ID)
        store.toggle(v3, listA.id)
        store.toggle(v1, listA.id)
        writeCount = 0

        store.setMemberships(v1, setOf(listA.id, listB.id))

        assertEquals(1, writeCount)
        assertEquals(listOf(v2), store.entries.value)
        assertEquals(listOf(v3, v1), store.lists.value.first { it.id == listA.id }.videos)
        assertEquals(listOf(v1), store.lists.value.first { it.id == listB.id }.videos)

        val restored = Favorites({ saved }, {})
        assertEquals(store.lists.value, restored.lists.value)
    }

    @Test
    fun removeFromListRemovesVideoAndIgnoresMissingListOrBvid() {
        var saved = ""
        var writeCount = 0
        val store = Favorites({ saved }, { saved = it; writeCount++ })
        val custom = store.createList("自定义")!!
        val v1 = video("BV1xx411c7mD")
        val v2 = video("BV1yy411c7mD")
        store.toggle(v1)
        store.toggle(v2)
        store.toggle(v1, custom.id)
        writeCount = 0

        store.removeFromList("missing", v1.bvid)
        store.removeFromList(custom.id, v2.bvid)
        assertEquals(0, writeCount)

        store.removeFromList(Favorites.DEFAULT_LIST_ID, v1.bvid)
        assertEquals(1, writeCount)
        assertEquals(listOf(v2), store.entries.value)
        assertEquals(listOf(v1), store.lists.value.first { it.id == custom.id }.videos)

        val restored = Favorites({ saved }, {})
        assertEquals(store.lists.value, restored.lists.value)
    }
}
