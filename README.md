# LuminaStream

A fast, native Android streaming and media discovery app inspired by **Nuvio**, **Stremio**, and **Google Material You (Material 3)** — built with **Kotlin**, **Jetpack Compose**, and **AndroidX Media3 (ExoPlayer)**.


## Key Features

- **Material You / Google-Style UI**: Dynamic Color on Android 12+, 5 curated Google-inspired accent themes, AMOLED Pure Black mode, and smooth Compose spring animations.
- **Optimized Media3 ExoPlayer**:
  - **Hold to 2x** playback speed anywhere on the player (releases smoothly back to normal speed).
  - **Double-tap left/right** to skip 5s, 10s, or 15s (customizable in Settings) with animated overlay.
  - Tunable **Buffer Presets** (Ultra-Fast Start, Balanced, High-Bitrate 4K), speed selector (`0.5x`–`2.5x`), aspect ratio toggle (Fit / Fill / Zoom), and automatic resume progress.
- **Stremio Addon Protocol v3**:
  - Preloaded with **Cinemeta** metadata catalogs and **Open Cinema** (Blender Open Movies) streams so playback works immediately out of the box.
  - Install any Stremio addon via its `manifest.json` or `stremio://` URL.
- **TMDB Integration**:
  - Add your free TMDB API key directly in **Settings** (no rebuild required) to unlock TMDB Trending, Popular, Top Rated, Multi-Search, and full Season/Episode metadata.
- **IP Leak Protection & Privacy Guard**:
  - Real-time Android **VPN Transport Detection** badge.
  - **Strict VPN Guard** blocks opening `magnet:` / P2P links unless an active VPN tunnel is detected.
  - Automatically prioritizes direct **HTTPS / Debrid** streams over P2P magnets, with optional HTTP/SOCKS proxy support in Settings.
- **Library, Watch History & Profile Sync**:
  - Add to Library, Mark as Watched/Unwatched, Continue Watching with progress bars.
  - Export/Import Profile JSON and import **Nuvio / Stremio / Trakt-compatible watch-history JSON** directly in Settings.
