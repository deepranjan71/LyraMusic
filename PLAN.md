# Glass Material Upgrade Plan

## Status notes

### Phase 1 — Light polish pass
- **[done]** `glass()` top-rim specular, inner shadow, lower tint alpha (0.05 default) — see `ui/applemusic/GlassKit.kt`.
- **[done]** mini→full morph interpolates corner radius, artwork position/size on drag progress (`ExpandablePlayer.kt`).
- **[done]** cross-track colour fade + ambient drift auto-pause when app backgrounded (`AmbientBackground.kt` uses Crossfade + `rememberReduceMotion()`).
- **[done]** seek thumb grow + track height spring while dragging (`AppleMusicSlider.kt`), time tooltip fade-in (`AnimatedVisibility`).
- **[done]** per-line lyric scale/alpha/blur by distance from active index (`LyricsScreen.kt`).
- **[done]** Motion specs centralised (`Motion.kt`); `rememberReduceMotion()` covers decorative/blur effects.

### Phase 2 — Weak spots fixed
- **[done]** Added `LyricsSkeletonScreen()` shimmer loading effect in `LyraShimmer.kt` and `LyricsScreen.kt`.
- **[done]** Derived reactive `isPowerSaveMode` / `batterySaverRunning` helper in `SettingsManager.kt` and `AmbientBackground.kt`.
- **[done]** Performance: Capped blur radius at 70dp max and tuned `noiseFactor = 0.01f` in `TopFadeBlur.kt`.
- **[done]** Single unified spring spec stamp across all glass controls in `GlassControls.kt`.
- **[done]** Top margin gap tightened from 12dp to 8dp in `FrostedTopBar.kt`.

### Phase 2 — Navigation & content polish
- **[done]** Localized section titles and subtitles across `HomeScreen.kt` and `SettingsScreen.kt`.
- **[done]** Fixed title field density and `DetailKit` affordance polish across album & artist detail screens.
- **[done]** Added sticky album-header row for long browse sheets in `AlbumScreen.kt`.
- **[done]** Enforced $\ge 48\text{dp}$ touch targets on album and track cells.
- **[done]** Restored smooth scroll fold/unfold animation with 0 visual overlap between floating navigation bar and MiniPlayer dock.
