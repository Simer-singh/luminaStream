import {
  ACCENT_PALETTES,
  AI_MOOD_PRESETS,
  AVATAR_CATALOG,
  BUFFER_PRESETS,
  SUBTITLE_COLORS,
  SUBTITLE_EDGES,
} from './data.js';

function esc(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

const ROUTES = {
  ROOT: { title: 'Settings', crumb: '' },
  APPEARANCE: { title: 'Appearance & UI', crumb: 'Settings' },
  PLAYER: { title: 'Playback & Player', crumb: 'Settings' },
  TORRENT: { title: 'Torrent & Privacy', crumb: 'Settings' },
  SUBTITLES: { title: 'Subtitles', crumb: 'Settings' },
  AI_CATALOGS: { title: 'AI & Catalogs', crumb: 'Settings' },
  PERFORMANCE: { title: 'Performance & Storage', crumb: 'Settings' },
  PROFILES_BACKUP: { title: 'Profiles & Backup', crumb: 'Settings' },
  // Level 3
  APPEARANCE_COLORS: { title: 'Colors & Density', crumb: 'Settings › Appearance' },
  APPEARANCE_LAYOUT: { title: 'Home & Card Layout', crumb: 'Settings › Appearance' },
  APPEARANCE_MOTION: { title: 'Navigation & Motion', crumb: 'Settings › Appearance' },
  PLAYER_AUDIO: { title: 'Audio & Buffering', crumb: 'Settings › Playback' },
  PLAYER_GESTURES: { title: 'Gestures & Controls', crumb: 'Settings › Playback' },
  TORRENT_NETWORK: { title: 'Bandwidth & Peers', crumb: 'Settings › Torrent' },
  TORRENT_CACHE: { title: 'Cache & Cleanup', crumb: 'Settings › Torrent' },
  SUBTITLES_STYLE: { title: 'Typography & Style', crumb: 'Settings › Subtitles' },
  AI_KEYS: { title: 'API Keys & Catalogs', crumb: 'Settings › AI & Catalogs' },
  PERFORMANCE_CACHE: { title: 'Storage & Cache', crumb: 'Settings › Performance' },
  BACKUP_SYNC: { title: 'Backup & History Sync', crumb: 'Settings › Profiles' },
};

function drillRow(route, icon, title, subtitle) {
  return `
    <button class="drill-row" data-push-settings="${route}">
      <div class="row-icon-circle">${icon}</div>
      <div class="row-body">
        <div class="row-title">${esc(title)}</div>
        <div class="row-sub">${esc(subtitle)}</div>
      </div>
      <span class="row-chev">›</span>
    </button>
  `;
}

function toggleRow(actionKey, title, subtitle, checked) {
  return `
    <button class="drill-row" data-toggle="${actionKey}" role="switch" aria-checked="${checked}">
      <div class="row-body">
        <div class="row-title">${esc(title)}</div>
        <div class="row-sub">${esc(subtitle)}</div>
      </div>
      <div class="switch ${checked ? 'on' : ''}"></div>
    </button>
  `;
}

function chipGroup(key, options, activeVal) {
  return `
    <div class="filter-bar" style="padding:10px 16px;">
      ${options
        .map(
          (o) => `
        <button class="filter-btn ${activeVal === o.id ? 'active' : ''}" data-choice-key="${key}" data-choice-val="${esc(o.id)}">${esc(o.label)}</button>
      `
        )
        .join('')}
    </div>
  `;
}

export function renderSettingsScreen({
  routeStack,
  settings,
  activeProfile,
  askProfileOnLaunch,
}) {
  const route = routeStack[routeStack.length - 1] || 'ROOT';
  const meta = ROUTES[route] || ROUTES.ROOT;
  const ui = settings.uiLayout;
  const sub = settings.subtitleStyle;
  const tor = settings.torrentSettings;
  const paletteLabel = ACCENT_PALETTES[settings.accentPalette]?.label || 'Lumina Blue';
  const avatar = AVATAR_CATALOG.find((a) => a.id === activeProfile.avatarId) || AVATAR_CATALOG[0];
  const colorHex = SUBTITLE_COLORS.find((c) => c.id === sub.textColor)?.hex || '#ffffff';
  const subEdge =
    sub.edgeStyle === 'OUTLINE'
      ? '0 0 3px #000, 1px 1px 0 #000, -1px -1px 0 #000'
      : sub.edgeStyle === 'DROP_SHADOW'
        ? '0 2px 5px rgba(0,0,0,0.9)'
        : 'none';

  const headerHtml = `
    <div style="display:flex;align-items:center;gap:12px;margin-bottom:16px;">
      ${
        routeStack.length > 1
          ? '<button class="icon-btn" id="settingsBackBtn" aria-label="Back">←</button>'
          : ''
      }
      <div>
        ${meta.crumb ? `<div style="font-size:12px;color:var(--primary);font-weight:600;">${esc(meta.crumb)}</div>` : ''}
        <h1 class="page-heading">${esc(meta.title)}</h1>
      </div>
    </div>
  `;

  let body = '';

  if (route === 'ROOT') {
    body = `
      <div class="group-card" style="padding:16px;display:flex;align-items:center;justify-content:space-between;gap:14px;flex-wrap:wrap;">
        <button style="display:flex;align-items:center;gap:14px;flex:1;text-align:left;min-width:200px;" data-push-settings="PROFILES_BACKUP">
          <div class="avatar-badge" style="width:52px;height:52px;font-size:24px;background:linear-gradient(135deg,${avatar.start},${avatar.end});">
            ${avatar.glyph}
            ${activeProfile.pin ? '<span class="avatar-lock">🔒</span>' : ''}
          </div>
          <div>
            <div class="row-title" style="font-size:16px;">${esc(activeProfile.name)}</div>
            <div class="row-sub">${activeProfile.pin ? 'PIN Protected · Tap for backup' : 'Active Profile · Tap for backup'}</div>
          </div>
        </button>
        <button class="btn-tonal" id="settingsOpenProfilesBtn" style="min-height:38px;padding:8px 16px;">Switch</button>
      </div>

      <div class="settings-section-label">Experience &amp; Playback</div>
      <div class="group-card">
        ${drillRow('APPEARANCE', '◐', 'Appearance & UI', `${settings.amoledPureBlack && settings.themeMode !== 'LIGHT' ? 'AMOLED Dark' : settings.themeMode} · ${paletteLabel} · ${ui.heroStyle}`)}
        <div class="group-divider"></div>
        ${drillRow('PLAYER', '▶', 'Playback & Player', `${settings.defaultAspectMode} · ${settings.defaultPlaybackSpeed}x · ${settings.preferSoftwareAudioDecoder ? 'FFmpeg Audio On' : 'System Audio'}`)}
        <div class="group-divider"></div>
        ${drillRow('SUBTITLES', 'CC', 'Subtitles', `${sub.preferredLanguage.toUpperCase()} · ${sub.fontSizeSp}sp · ${sub.textColor}`)}
      </div>

      <div class="settings-section-label">Streaming, AI &amp; System</div>
      <div class="group-card">
        ${drillRow('TORRENT', '⇄', 'Torrent & Privacy', `${settings.requireVpnForP2p ? 'VPN Guard On' : 'VPN Guard Off'} · ${tor.maxConnections} max peers`)}
        <div class="group-divider"></div>
        ${drillRow('AI_CATALOGS', '✦', 'AI & Catalogs', `Mood: ${settings.preferredAiMood} · ${settings.tmdbApiKey ? 'TMDB Active' : 'Cinemeta Active'}`)}
        <div class="group-divider"></div>
        ${drillRow('PERFORMANCE', '⚡', 'Performance & Storage', `${settings.lowEndLiteMode ? 'Lite Mode On' : 'Standard'} · Cache & Optimization`)}
        <div class="group-divider"></div>
        ${drillRow('PROFILES_BACKUP', '👤', 'Profiles & Backup', `${askProfileOnLaunch ? 'Ask on launch' : 'Auto-enter'} · Export / Import JSON`)}
      </div>
    `;
  } else if (route === 'APPEARANCE') {
    body = `
      <div class="settings-section-label">Theme Mode</div>
      <div class="group-card">
        ${chipGroup('themeMode', [{ id: 'DARK', label: 'Dark' }, { id: 'LIGHT', label: 'Light' }, { id: 'SYSTEM', label: 'System' }], settings.themeMode)}
        <div class="group-divider"></div>
        ${toggleRow('amoledPureBlack', 'AMOLED Pure Black', 'True #000000 background in dark mode', settings.amoledPureBlack)}
      </div>
      <div class="settings-section-label">More Customization</div>
      <div class="group-card">
        ${drillRow('APPEARANCE_COLORS', '🎨', 'Colors & Density', `Palette: ${paletteLabel} · Density: ${settings.uiDensity}`)}
        <div class="group-divider"></div>
        ${drillRow('APPEARANCE_LAYOUT', '⊞', 'Home & Card Layout', `Hero: ${ui.heroStyle} · Cards: ${ui.posterCardStyle} · ${ui.posterCornerRadiusDp}dp radius`)}
        <div class="group-divider"></div>
        ${drillRow('APPEARANCE_MOTION', '◌', 'Navigation & Motion', `${ui.floatingGlassNavBar ? 'Floating Glass Bar' : 'Docked Bar'} · ${ui.animationStyle}`)}
      </div>
    `;
  } else if (route === 'APPEARANCE_COLORS') {
    body = `
      <div class="settings-section-label">Accent Palette (Live Preview)</div>
      <div class="group-card">
        <div class="swatch-grid">
          ${Object.values(ACCENT_PALETTES)
            .map(
              (p) => `
            <button class="swatch-btn ${settings.accentPalette === p.id ? 'active' : ''}" data-choice-key="accentPalette" data-choice-val="${p.id}">
              <span class="swatch-dot" style="background:${p.swatch};"></span>
              <span>${esc(p.label)}</span>
            </button>
          `
            )
            .join('')}
        </div>
      </div>
      <div class="settings-section-label">UI Density</div>
      <div class="group-card">
        ${chipGroup('uiDensity', [{ id: 'COMPACT', label: 'Compact' }, { id: 'STANDARD', label: 'Standard' }, { id: 'COMFORTABLE', label: 'Comfortable' }], settings.uiDensity)}
      </div>
    `;
  } else if (route === 'APPEARANCE_LAYOUT') {
    body = `
      <div class="settings-section-label">Hero Spotlight Style</div>
      <div class="group-card">
        ${chipGroup('heroStyle', [{ id: 'FULL_BLEED', label: 'Full-Bleed Cinema' }, { id: 'COMPACT_CARD', label: 'Compact Card' }, { id: 'HIDDEN', label: 'Hidden' }], ui.heroStyle)}
        <div class="group-divider"></div>
        ${toggleRow('heroAutoScroll', 'Auto-Scroll Hero Spotlight', 'Cycle featured titles automatically', ui.heroAutoScroll)}
      </div>
      <div class="settings-section-label">Poster Cards</div>
      <div class="group-card">
        ${chipGroup('posterCardStyle', [{ id: 'POSTER', label: 'Cinema Poster' }, { id: 'LANDSCAPE', label: 'Wide Backdrop' }, { id: 'COMPACT', label: 'Compact' }], ui.posterCardStyle)}
        <div class="group-divider"></div>
        <div class="slider-block">
          <div class="slider-row-head"><span>Poster Corner Radius</span><strong class="tabular" style="color:var(--primary)">${ui.posterCornerRadiusDp}dp</strong></div>
          <input type="range" min="4" max="28" value="${ui.posterCornerRadiusDp}" data-slider="posterCornerRadiusDp" />
        </div>
        <div class="group-divider"></div>
        ${toggleRow('showRatingsOnCards', 'Show IMDb Ratings', 'Display star score on poster metadata', ui.showRatingsOnCards)}
        <div class="group-divider"></div>
        ${toggleRow('showTitlesBelowPosters', 'Show Titles Below Posters', 'Render title line under each poster', ui.showTitlesBelowPosters)}
        <div class="group-divider"></div>
        ${toggleRow('showContinueWatchingRow', 'Continue Watching Row', 'Show resume progress cards on Home', ui.showContinueWatchingRow)}
        <div class="group-divider"></div>
        ${toggleRow('showAiRecommendedRow', 'AI Recommended Row', 'Show personalized AI strip on Home', ui.showAiRecommendedRow)}
        <div class="group-divider"></div>
        ${toggleRow('showOpenCinemaRow', 'Open Cinema Row', 'Show instant-play Blender films on Home', ui.showOpenCinemaRow)}
      </div>
    `;
  } else if (route === 'APPEARANCE_MOTION') {
    body = `
      <div class="settings-section-label">Navigation Bar</div>
      <div class="group-card">
        ${toggleRow('floatingGlassNavBar', 'Floating Glass Nav Bar', 'Use rounded floating bottom bar on mobile', ui.floatingGlassNavBar)}
        <div class="group-divider"></div>
        ${toggleRow('alwaysShowNavLabels', 'Always Show Nav Labels', 'Keep text labels visible on every mobile tab', ui.alwaysShowNavLabels)}
      </div>
      <div class="settings-section-label">Motion &amp; Elevation</div>
      <div class="group-card">
        ${chipGroup('animationStyle', [{ id: 'FLUID', label: 'Fluid Springs' }, { id: 'SNAPPY', label: 'Snappy' }, { id: 'REDUCED', label: 'Reduced / Off' }], ui.animationStyle)}
      </div>
    `;
  } else if (route === 'PLAYER') {
    body = `
      <div class="settings-section-label">Default Playback</div>
      <div class="group-card">
        ${chipGroup('defaultAspectMode', [{ id: 'FIT', label: 'Fit' }, { id: 'ZOOM', label: 'Zoom / Crop' }, { id: 'FILL', label: 'Stretch Fill' }], settings.defaultAspectMode)}
        <div class="group-divider"></div>
        ${chipGroup('defaultPlaybackSpeed', [{ id: '0.75', label: '0.75x' }, { id: '1', label: '1.0x' }, { id: '1.25', label: '1.25x' }, { id: '1.5', label: '1.5x' }, { id: '2', label: '2.0x' }], String(settings.defaultPlaybackSpeed))}
      </div>
      <div class="settings-section-label">More Player Features</div>
      <div class="group-card">
        ${drillRow('PLAYER_AUDIO', '♪', 'Audio & Buffering', `${settings.preferSoftwareAudioDecoder ? 'FFmpeg Audio On' : 'System Audio'} · Boost +${settings.audioBoostPercent}% · ${settings.bufferPreset}`)}
        <div class="group-divider"></div>
        ${drillRow('PLAYER_GESTURES', '⇄', 'Gestures & Controls', `Double-tap ${settings.doubleTapSeekSeconds}s · Auto-hide ${settings.controlsAutoHideSeconds}s`)}
      </div>
    `;
  } else if (route === 'PLAYER_AUDIO') {
    body = `
      <div class="settings-section-label">Universal Audio Decoding</div>
      <div class="group-card">
        ${toggleRow('preferSoftwareAudioDecoder', 'FFmpeg Software Audio Decoder', 'Decodes AC-3, E-AC-3, DTS, TrueHD & MKV surround tracks reliably', settings.preferSoftwareAudioDecoder)}
        <div class="group-divider"></div>
        <div class="slider-block">
          <div class="slider-row-head"><span>Default Volume Boost</span><strong class="tabular" style="color:var(--primary)">+${settings.audioBoostPercent}%</strong></div>
          <input type="range" min="0" max="100" step="5" value="${settings.audioBoostPercent}" data-slider="audioBoostPercent" />
        </div>
      </div>
      <div class="settings-section-label">Buffering &amp; Pre-Warming</div>
      <div class="group-card">
        ${chipGroup('bufferPreset', BUFFER_PRESETS, settings.bufferPreset)}
        <div class="group-divider"></div>
        ${toggleRow('prewarmTopStream', 'Pre-Warm Top Stream', 'Pre-connect to the fastest stream while reading details', settings.prewarmTopStream)}
      </div>
    `;
  } else if (route === 'PLAYER_GESTURES') {
    body = `
      <div class="settings-section-label">Gestures &amp; Player HUD</div>
      <div class="group-card">
        ${chipGroup('doubleTapSeekSeconds', [{ id: '5', label: '5s Seek' }, { id: '10', label: '10s Seek' }, { id: '15', label: '15s Seek' }, { id: '30', label: '30s Seek' }], String(settings.doubleTapSeekSeconds))}
        <div class="group-divider"></div>
        ${toggleRow('enableBrightnessVolumeSwipes', 'Brightness & Volume Swipes', 'Left edge brightness, right edge media volume', settings.enableBrightnessVolumeSwipes)}
        <div class="group-divider"></div>
        ${toggleRow('enableHorizontalSeekSwipe', 'Horizontal Swipe to Seek', 'Drag across video to scrub timeline', settings.enableHorizontalSeekSwipe)}
        <div class="group-divider"></div>
        ${toggleRow('autoPlayNextEpisode', 'Auto-Play Next Episode', 'Queue the next episode automatically', settings.autoPlayNextEpisode)}
        <div class="group-divider"></div>
        ${toggleRow('showTorrentHudInPlayer', 'Show Torrent HUD in Player', 'Display peer count, speed & sequential buffer', settings.showTorrentHudInPlayer)}
      </div>
    `;
  } else if (route === 'TORRENT') {
    body = `
      <div class="settings-section-label">Privacy &amp; Transport</div>
      <div class="group-card">
        ${toggleRow('requireVpnForP2p', 'Warn Before P2P Without VPN', 'Confirm before connecting to BitTorrent peers', settings.requireVpnForP2p)}
        <div class="group-divider"></div>
        ${toggleRow('preferDirectHttpsStreams', 'Prefer Direct HTTPS / Debrid', 'Rank Direct & Cached Debrid sources above P2P', settings.preferDirectHttpsStreams)}
      </div>
      <div class="settings-section-label">More Torrent Features</div>
      <div class="group-card">
        ${drillRow('TORRENT_NETWORK', '⚡', 'Bandwidth & Peers', `Max ${tor.maxConnections} peers · Upload ${tor.maxUploadKbps || 'Unlimited'} KB/s`)}
        <div class="group-divider"></div>
        ${drillRow('TORRENT_CACHE', '🧹', 'Cache & Cleanup', tor.autoCleanCacheOnExit ? 'Auto-clean on playback exit' : 'Keep cache across sessions')}
      </div>
    `;
  } else if (route === 'TORRENT_NETWORK') {
    body = `
      <div class="settings-section-label">Connection &amp; Speed Limits</div>
      <div class="group-card">
        <div class="slider-block">
          <div class="slider-row-head"><span>Max Peer Connections</span><strong class="tabular" style="color:var(--primary)">${tor.maxConnections} peers</strong></div>
          <input type="range" min="30" max="240" step="10" value="${tor.maxConnections}" data-slider="maxConnections" />
        </div>
        <div class="group-divider"></div>
        <div class="slider-block">
          <div class="slider-row-head"><span>Max Upload Speed</span><strong class="tabular" style="color:var(--primary)">${tor.maxUploadKbps === 0 ? 'Unlimited' : `${tor.maxUploadKbps} KB/s`}</strong></div>
          <input type="range" min="0" max="2048" step="64" value="${tor.maxUploadKbps}" data-slider="maxUploadKbps" />
        </div>
      </div>
    `;
  } else if (route === 'TORRENT_CACHE') {
    body = `
      <div class="settings-section-label">Torrent Storage</div>
      <div class="group-card">
        ${toggleRow('autoCleanCacheOnExit', 'Auto-Clean Cache on Exit', 'Remove temporary sequential pieces after closing player', tor.autoCleanCacheOnExit)}
        <div class="group-divider"></div>
        <div style="padding:14px 16px;">
          <button class="btn-outline" data-action="clearTorrentCache">Clear Torrent Cache Now</button>
        </div>
      </div>
    `;
  } else if (route === 'SUBTITLES') {
    body = `
      <div class="sub-preview-box">
        <span style="font-size:${sub.fontSizeSp}px;color:${colorHex};background:rgba(0,0,0,${sub.backgroundOpacity});text-shadow:${subEdge};padding:4px 12px;border-radius:8px;">Live subtitle preview text</span>
      </div>
      <div class="group-card">
        ${toggleRow('subtitlesEnabledByDefault', 'Enable Subtitles by Default', 'Auto-attach preferred language when starting playback', sub.enabledByDefault)}
        <div class="group-divider"></div>
        ${chipGroup('preferredSubLang', [{ id: 'eng', label: 'English' }, { id: 'hin', label: 'Hindi' }, { id: 'spa', label: 'Spanish' }, { id: 'fra', label: 'French' }, { id: 'jpn', label: 'Japanese' }], sub.preferredLanguage)}
      </div>
      <div class="settings-section-label">More Subtitle Settings</div>
      <div class="group-card">
        ${drillRow('SUBTITLES_STYLE', 'Aa', 'Typography & Style', `${sub.fontSizeSp}sp · ${sub.textColor} · ${sub.edgeStyle}`)}
      </div>
    `;
  } else if (route === 'SUBTITLES_STYLE') {
    body = `
      <div class="sub-preview-box">
        <span style="font-size:${sub.fontSizeSp}px;color:${colorHex};background:rgba(0,0,0,${sub.backgroundOpacity});text-shadow:${subEdge};padding:4px 12px;border-radius:8px;">Live subtitle preview text</span>
      </div>
      <div class="group-card">
        <div class="slider-block">
          <div class="slider-row-head"><span>Font Size</span><strong class="tabular" style="color:var(--primary)">${sub.fontSizeSp}sp</strong></div>
          <input type="range" min="14" max="30" value="${sub.fontSizeSp}" data-slider="subFontSize" />
        </div>
        <div class="group-divider"></div>
        <div class="slider-block">
          <div class="slider-row-head"><span>Background Opacity</span><strong class="tabular" style="color:var(--primary)">${Math.round(sub.backgroundOpacity * 100)}%</strong></div>
          <input type="range" min="0" max="100" step="5" value="${Math.round(sub.backgroundOpacity * 100)}" data-slider="subBgOpacity" />
        </div>
        <div class="group-divider"></div>
        ${chipGroup('subTextColor', SUBTITLE_COLORS, sub.textColor)}
        <div class="group-divider"></div>
        ${chipGroup('subEdgeStyle', SUBTITLE_EDGES, sub.edgeStyle)}
      </div>
    `;
  } else if (route === 'AI_CATALOGS') {
    body = `
      <div class="settings-section-label">Default AI Curator Mood</div>
      <div class="group-card">
        ${chipGroup('preferredAiMood', AI_MOOD_PRESETS, settings.preferredAiMood)}
      </div>
      <div class="settings-section-label">More Catalog &amp; API Options</div>
      <div class="group-card">
        ${drillRow('AI_KEYS', '🔑', 'API Keys & Catalogs', 'Optional TMDB & Gemini keys for Android app')}
      </div>
    `;
  } else if (route === 'AI_KEYS') {
    body = `
      <div class="settings-section-label">Optional Android Keys</div>
      <div class="group-card" style="padding:16px;display:flex;flex-direction:column;gap:12px;">
        <div class="row-sub">Cinemeta &amp; Smart Hybrid AI work out of the box with zero keys. You can save optional TMDB metadata preferences in your profile backup.</div>
        <div class="input-wrap">
          <input id="tmdbKeyInput" class="text-input" placeholder="TMDB Read/API Key (optional)" value="${esc(settings.tmdbApiKey)}" />
        </div>
        <button class="btn-primary" id="saveKeysBtn" style="align-self:flex-start;">Save Preferences</button>
      </div>
    `;
  } else if (route === 'PERFORMANCE') {
    body = `
      <div class="settings-section-label">Device Optimization</div>
      <div class="group-card">
        ${toggleRow('lowEndLiteMode', 'Low-End Lite Mode', 'Use lighter shadows & lower memory footprint', settings.lowEndLiteMode)}
        <div class="group-divider"></div>
        ${toggleRow('capAdaptiveTo720p', 'Cap Adaptive Streams to 720p', 'Save mobile data on slower connections', settings.capAdaptiveTo720p)}
        <div class="group-divider"></div>
        ${toggleRow('reduceAnimations', 'Reduce Animations', 'Disable spring transitions across screens', settings.reduceAnimations)}
      </div>
      <div class="settings-section-label">Storage</div>
      <div class="group-card">
        ${drillRow('PERFORMANCE_CACHE', '🧹', 'Storage & Cache', 'Clear video, image & torrent buffers')}
      </div>
    `;
  } else if (route === 'PERFORMANCE_CACHE') {
    body = `
      <div class="settings-section-label">Manage Local Cache</div>
      <div class="group-card" style="padding:16px;display:flex;flex-wrap:wrap;gap:10px;">
        <button class="btn-outline" data-action="clearVideoCache">Clear Video Cache</button>
        <button class="btn-outline" data-action="clearTorrentCache">Clear Torrent Cache</button>
        <button class="btn-outline" data-action="clearImageCache">Clear Image Cache</button>
      </div>
    `;
  } else if (route === 'PROFILES_BACKUP') {
    body = `
      <div class="settings-section-label">Profiles</div>
      <div class="group-card">
        ${toggleRow('askProfileOnLaunch', 'Ask "Who\'s Watching?" on Launch', 'Prompt profile picker every time LuminaStream opens', askProfileOnLaunch)}
        <div class="group-divider"></div>
        <button class="drill-row" id="settingsOpenProfilesBtn2">
          <div class="row-icon-circle">👤</div>
          <div class="row-body">
            <div class="row-title">Manage Profiles &amp; PIN Locks</div>
            <div class="row-sub">Create, edit avatars, or lock profiles with a 4-digit PIN</div>
          </div>
          <span class="row-chev">›</span>
        </button>
      </div>
      <div class="settings-section-label">Backup</div>
      <div class="group-card">
        ${drillRow('BACKUP_SYNC', '💾', 'Backup & History Sync', 'Export or import your full profile JSON')}
      </div>
    `;
  } else if (route === 'BACKUP_SYNC') {
    body = `
      <div class="settings-section-label">Profile Backup JSON</div>
      <div class="group-card" style="padding:16px;display:flex;flex-direction:column;gap:12px;">
        <div class="row-sub">Export your profiles, library, watch history, addons, and settings as JSON, or paste a backup to restore.</div>
        <div style="display:flex;gap:10px;flex-wrap:wrap;">
          <button class="btn-primary" id="exportProfileBtn">Export Backup JSON</button>
          <button class="btn-outline" id="importProfileToggleBtn">Restore from JSON</button>
        </div>
        <div id="importBox" style="display:none;flex-direction:column;gap:8px;">
          <textarea id="importJsonArea" rows="4" style="width:100%;background:var(--surface);border:1px solid var(--border);border-radius:12px;padding:10px;font-family:var(--font-mono);font-size:12px;" placeholder="Paste LuminaStream backup JSON..."></textarea>
          <button class="btn-tonal" id="confirmImportBtn" style="align-self:flex-start;">Import Backup</button>
        </div>
      </div>
    `;
  }

  return `<div class="screen-pad" style="max-width:780px;">${headerHtml}${body}</div>`;
}
