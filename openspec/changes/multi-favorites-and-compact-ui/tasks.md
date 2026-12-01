# Tasks: Multi-Favorites, Compact UI & Navbar Search, and IME Overlay Fix

## Change ID
`multi-favorites-and-compact-ui`

## Task Breakdown

- [ ] **TASK-001** (`tdd`): Upgrade `Favorites` data store to support multiple named local favorite lists with v1→v2 backward-compatible migration and full unit tests (`Favorites.kt`, `FavoritesTest.kt`).
- [ ] **TASK-002** (`direct_check`): Fix soft-keyboard opaque overlay bug (`adjustResize` + `consumeWindowInsets` + hide bottom bar when IME visible), move search into an expandable compact navbar, and collapse `PlayerPanel` into a compact `MiniPlayerBar` with an expandable full-player `ModalBottomSheet` (`AndroidManifest.xml`, `PlayerViewModel.kt`, `PlayerScreen.kt`).
- [ ] **TASK-003** (`direct_check`): Wire multi-favorites UI (list selector chips, create/rename/delete dialogs, per-list sequential playback, and multi-list favorite picker sheet on ♡ tap) and remove transitional single-list `entries` (`Favorites.kt`, `PlayerViewModel.kt`, `PlayerScreen.kt`).
