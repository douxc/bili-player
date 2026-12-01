# Spec: Compact UI, In-Navbar Search, and IME Overlay Fix

## Requirements

### R1: In-Navbar Expandable Search
- The main content area MUST NOT display a permanent search text field.
- The top navbar MUST display a compact single-row header (~52–56dp) with a search icon button.
- Tapping the search icon MUST replace the navbar contents in-place with an auto-focused search input field, a back button to exit search, a clear button when text is present, and a search action trigger.
- Submitting search via keyboard IME action or search button MUST dismiss the keyboard and display search results while keeping the search navbar active for refinement or exit.

### R2: Compact Mini-Player with Expandable Full Controls
- The bottom playback bar MUST default to a compact mini-player (~58dp) showing a thin progress indicator, cover art, single-line title and status/author, play/pause button, and next-track button.
- Tapping the mini-player MUST open an expanded `ModalBottomSheet` containing full playback controls: seek bar with timestamps, music volume slider and mute button, single-track repeat, previous/play-pause/next/stop controls, favorite button, queue counter, and part selector trigger.

### R3: Higher List Density
- Home (recently played), search results, and favorites lists MUST use compact row padding and spacing so significantly more items (8+ on standard phones) are visible simultaneously.

### R4: No Opaque Block Above Soft Keyboard (IME Fix)
- `MainActivity` MUST declare `android:windowSoftInputMode="adjustResize"` in `AndroidManifest.xml`.
- `Scaffold` content MUST call `.consumeWindowInsets(padding)` before `.imePadding()` so bottom bar insets and IME insets are never double-counted.
- When the soft keyboard is visible, the bottom mini-player MUST be hidden so the list extends flush to the top edge of the keyboard with zero opaque blank block.
