# Spec: Local Multi-Favorites

## Requirements

### R1: Multiple Named Local Favorite Lists
- The app MUST support storing multiple named local favorite lists in `SharedPreferences("favorites")`.
- Each list has a unique stable `id`, a non-blank `name`, and an ordered list of `Video` entries (deduplicated by `bvid`).
- A default list (`id = "default"`, initial name `"默认收藏"`) MUST always exist and MUST NOT be deletable.

### R2: Backward-Compatible Migration
- Existing v1 storage (a JSON array of `Video` objects) MUST automatically decode into a single list with `id = "default"`, `name = "默认收藏"`, preserving video order and metadata.
- Empty, unreadable, or corrupted storage MUST safely fall back to an empty default list without crashing.
- Invalid video rows (missing fields or invalid `bvid`) MUST be skipped.

### R3: List Management (Create, Rename, Delete)
- Users MUST be able to create a new favorite list with a non-blank trimmed name. Blank names MUST be rejected without mutating state.
- Users MUST be able to rename any existing favorite list (including the default list) to a non-blank trimmed name.
- Users MUST be able to delete any non-default favorite list. Deleting the default list MUST be rejected.
- If the currently active list is deleted, the UI MUST fall back to selecting the default list.

### R4: Multi-List Video Membership & Playback
- A video MAY belong to zero, one, or multiple favorite lists simultaneously.
- A video's favorite icon MUST appear filled if it belongs to at least one favorite list.
- Tapping the favorite icon when only 1 list exists MUST toggle membership in that list directly.
- Tapping the favorite icon when 2 or more lists exist MUST open a bottom sheet allowing the user to check/uncheck membership across any lists and optionally create a new list (which also adds the video).
- Playing a favorite list (via "顺序播放" or tapping a video row inside that list) MUST enqueue and play only that list's videos in order starting from the chosen index.
