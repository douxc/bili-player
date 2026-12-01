# Proposal: Multi-Favorites, Compact UI & Navbar Search, and IME Overlay Fix

## Change ID
`multi-favorites-and-compact-ui`

## Problem Statement
1. **Single flat favorites list**: Users can only save favorite videos into one undivided list, making it difficult to organize different listening moods, genres, or playlists locally.
2. **Cramped list viewport**: The top navbar (~80dp), a permanent search text field (~80dp), and a permanently expanded bottom playback panel (~250dp) consume over half the screen height, leaving room for only ~4–5 items in home/search lists.
3. **Opaque keyboard-height overlay bug**: When the search input gains focus, an opaque block matching the soft keyboard height appears above the keyboard and completely covers the list, caused by double bottom-inset application (`Scaffold` bottom bar padding + unconsumed `.imePadding()`) and missing `adjustResize` window soft input mode.

## Proposed Solution
1. **Multiple local favorite lists**: Upgrade `Favorites` storage to support multiple named local lists (`FavoriteList`) with automatic backward-compatible migration from legacy v1 JSON array to `"默认收藏"`. Provide list CRUD (create, rename, delete non-default), multi-list membership picker on ♡ tap (with one-tap shortcut when only one list exists), and sequential playback per list.
2. **Compact UI & in-navbar search**:
   - Tighten the top navbar to a single compact row (~52–56dp) and replace the permanent search field with a search icon that expands a search bar directly inside the navbar.
   - Collapse the bottom playback panel by default into a compact mini-player bar (~58dp with thin top progress bar, cover, title, play/pause, next), expanding into a `ModalBottomSheet` with full controls (seek, volume, repeat, parts, favorite, stop) on tap.
   - Tighten `VideoRow` spacing and thumbnail dimensions to show 8–10 items per screen.
3. **Fix IME overlay bug**: Set `android:windowSoftInputMode="adjustResize"` on `MainActivity`, apply `.consumeWindowInsets(padding)` before `.imePadding()` inside `Scaffold` content, and hide the bottom bar while the IME is visible so the list sits flush above the keyboard with zero opaque gap.

## Out of Scope
- Cloud sync or Bilibili remote favorite folder synchronization.
- Reordering videos via drag-and-drop within a favorite list.
- Changes to `PlaybackService` or Media3 queue protocol (reuses existing `PartCommands.playQueue`).
