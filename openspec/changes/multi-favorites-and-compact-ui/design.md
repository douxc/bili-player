# Design: Multi-Favorites, Compact UI & Navbar Search, and IME Overlay Fix

## Architecture Overview

```
SharedPreferences("favorites")
        │ (v1 JSONArray auto-migrated -> v2 JSONObject)
        ▼
  Favorites (data/Favorites.kt)
  - lists: StateFlow<List<FavoriteList>>
  - createList / renameList / deleteList / toggle / setMemberships / removeFromList
        │
        ▼
  PlayerViewModel (ui/PlayerViewModel.kt)
  - ScreenState (+ searchOpen, activeFavoriteListId)
  - favoriteLists, search lifecycle, favorite list CRUD & playFavoriteList
        │
        ▼
  PlayerScreen (ui/PlayerScreen.kt) + AndroidManifest.xml (adjustResize)
  - Compact TopBar <-> In-Navbar SearchBar
  - Main Content (consumeWindowInsets(padding) + imePadding())
      ├── FavoritesView (Horizontal List Chips + Active List Actions + LazyColumn)
      ├── HistoryView / EmptyView
      └── SearchResultsView
  - Compact MiniPlayerBar (hidden when IME visible) -> ExpandedPlayerSheet (ModalBottomSheet)
  - FavoritePickerSheet (when >1 lists) + Create/Rename/Delete Dialogs
```

## Detailed Design

### 1. Data Layer (`app/src/main/java/dev/nfish/biliaudio/data/Favorites.kt`)
- Data class:
  ```kotlin
  data class FavoriteList(val id: String, val name: String, val videos: List<Video>)
  ```
- Constants on `Favorites.Companion`:
  - `DEFAULT_LIST_ID = "default"`
  - `DEFAULT_LIST_NAME = "默认收藏"`
- `Favorites(read: () -> String, private val write: (String) -> Unit)`:
  - `_lists = MutableStateFlow(FavoritesCodec.decode(runCatching(read).getOrDefault("")))`
  - `val lists: StateFlow<List<FavoriteList>> = _lists.asStateFlow()`
  - Thread-safe `@Synchronized` mutators:
    - `createList(name: String): FavoriteList?` — trims `name`; returns `null` if blank; creates with `UUID.randomUUID().toString()`, appends, writes v2 JSON, updates `_lists`.
    - `renameList(listId: String, newName: String): Boolean` — trims `newName`; returns `false` if blank or `listId` not found; updates name, writes v2 JSON, updates `_lists`.
    - `deleteList(listId: String): Boolean` — returns `false` if `listId == DEFAULT_LIST_ID` or not found; removes list, writes v2 JSON, updates `_lists`.
    - `toggle(video: Video, listId: String = DEFAULT_LIST_ID)` — toggles `video` by `bvid` in target list; no-op if `listId` not found; writes v2 JSON, updates `_lists`.
    - `setMemberships(video: Video, listIds: Set<String>)` — ensures `video` is in every list whose `id in listIds` (preserving order if already present, appending if absent) and removed from all other lists; writes v2 JSON once, updates `_lists`.
    - `removeFromList(listId: String, bvid: String)` — removes `bvid` from target list; no-op if absent; writes v2 JSON, updates `_lists`.
- `FavoritesCodec`:
  - `encode(lists: List<FavoriteList>): String` -> `{"version":2,"lists":[{"id":...,"name":...,"videos":[...]}]}`.
  - `decode(value: String): List<FavoriteList>`:
    - Trimmed starts with `[`: legacy v1 array -> decode videos (validate `BvidInput.extract(bvid) == bvid`, deduplicate by `bvid`), return `listOf(FavoriteList(DEFAULT_LIST_ID, DEFAULT_LIST_NAME, videos))`.
    - Trimmed starts with `{`: v2 object -> parse `lists` array; skip malformed entries or blank `id`/`name`; deduplicate lists by `id`; decode and deduplicate each list's videos. If no list has `id == DEFAULT_LIST_ID`, prepend `FavoriteList(DEFAULT_LIST_ID, DEFAULT_LIST_NAME, emptyList())`.
    - Blank or malformed JSON: return `listOf(FavoriteList(DEFAULT_LIST_ID, DEFAULT_LIST_NAME, emptyList()))`.

### 2. ViewModel (`app/src/main/java/dev/nfish/biliaudio/ui/PlayerViewModel.kt`)
- `ScreenState`:
  - Add `val searchOpen: Boolean = false`
  - Add `val activeFavoriteListId: String = Favorites.DEFAULT_LIST_ID`
- Expose `val favoriteLists = favoriteStore.lists`.
- Methods:
  - `openSearch()`: `_screen.update { it.copy(searchOpen = true, showFavorites = false) }`
  - `closeSearch()`: cancels `searchJob`, increments `searchEpoch`, updates `_screen` with `searchOpen = false, query = "", searched = "", videos = emptyList(), loading = false, page = 0, hasMore = false, searchError = null`.
  - `clearQuery()`: `_screen.update { it.copy(query = "") }`
  - `showFavorites(value: Boolean)`: `_screen.update { it.copy(showFavorites = value, searchOpen = if (value) false else it.searchOpen) }`
  - `selectFavoriteList(listId: String)`: `_screen.update { it.copy(activeFavoriteListId = listId) }`
  - `createFavoriteList(name: String): FavoriteList?`: calls `favoriteStore.createList(name)`.
  - `renameFavoriteList(listId: String, newName: String)`: calls `favoriteStore.renameList(listId, newName)`.
  - `deleteFavoriteList(listId: String)`: if `favoriteStore.deleteList(listId)` succeeds and `activeFavoriteListId == listId`, resets `activeFavoriteListId = Favorites.DEFAULT_LIST_ID`.
  - `toggleFavorite(video: Video, listId: String = Favorites.DEFAULT_LIST_ID)`: delegates to `favoriteStore.toggle(video, listId)`.
  - `setFavoriteMemberships(video: Video, listIds: Set<String>)`: delegates to `favoriteStore.setMemberships(video, listIds)`.
  - `playFavoriteList(listId: String, index: Int = 0)`: finds list by `listId` and dispatches `PartCommands.playQueue` with its video bvids and `index`.

### 3. UI & IME Fix (`AndroidManifest.xml`, `app/src/main/java/dev/nfish/biliaudio/ui/PlayerScreen.kt`)
- **IME Fix**:
  - `AndroidManifest.xml`: add `android:windowSoftInputMode="adjustResize"` to `.MainActivity`.
  - `PlayerScreen.kt`:
    - Detect IME visibility via `val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0`.
    - In `Scaffold`'s `bottomBar`, only render `MiniPlayerBar` (and error banner) when `!imeVisible`.
    - In `Scaffold`'s content `Column`, apply `Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()`.
- **Compact TopBar & In-Navbar Search**:
  - Normal bar (~52–56dp): `statusBarsPadding().heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 4.dp)`. Brand icon (32.dp) + "听见" (`titleMedium`) + Search `IconButton` + Favorites `IconButton` + compact Login `TextButton`.
  - Search bar (`screen.searchOpen`): same compact row height; Back `IconButton` + rounded `Surface` container (`height(40.dp)`) with `BasicTextField` (auto-focused via `FocusRequester`) + Clear `IconButton` (when query non-empty) + Search `IconButton` (when query non-blank).
  - Remove the standalone `OutlinedTextField` from the content `Column`.
- **Compact Mini-Player & Expanded Player Sheet**:
  - `MiniPlayerBar`: thin 2.dp `LinearProgressIndicator` at top + single `Row` (`padding(horizontal = 12.dp, vertical = 6.dp)`) with 40.dp cover, 1-line title, 1-line subtitle (author / P-number / status), Play/Pause `IconButton`, Next `IconButton`. Clicking the bar opens `ExpandedPlayerSheet` (`ModalBottomSheet`).
  - `ExpandedPlayerSheet`: full playback controls (cover, title, author, favorite heart, queue indicator, part indicator clickable to open parts sheet, seek slider + timestamps, `MusicVolumeRow`, repeat/prev/play-pause/next/stop).
- **Compact `VideoRow`**:
  - Thumbnail `52.dp`, row padding `horizontal = 10.dp, vertical = 8.dp`, `LazyColumn` `contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)`, `verticalArrangement = Arrangement.spacedBy(6.dp)`.
- **Multi-Favorites UI**:
  - Horizontal `LazyRow` of `FilterChip`s for each `FavoriteList` (`"${list.name} (${list.videos.size})"`) + `"+ 新建"` `AssistChip`.
  - Compact action header for active list: `"顺序播放"` button + Rename `IconButton` + Delete `IconButton` (hidden for `DEFAULT_LIST_ID`).
  - Favorite heart tap handler `onFavoriteClick(video)`:
    - If `favoriteLists.size <= 1`, directly calls `vm.toggleFavorite(video, favoriteLists.first().id)`.
    - If `favoriteLists.size > 1`, opens `FavoritePickerSheet` (`ModalBottomSheet`) listing all `favoriteLists` with checkboxes to toggle membership immediately, plus `"+ 新建收藏列表"` which creates a list and adds the video to it.
