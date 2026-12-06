import {
  ACCENT_PALETTES,
  AI_MOOD_PRESETS,
  AVATAR_CATALOG,
  AVATAR_CATEGORIES,
  CURATED_MASTERPIECES,
  buildDemoStreamsForTitle,
  createDefaultStore,
} from './data.js';
import { LuminaPlayerController } from './player.js';
import { renderSettingsScreen } from './settings.js';

const STORAGE_KEY = 'luminastream_preview_store_v2';

function esc(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function loadStore() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (parsed && Array.isArray(parsed.profiles) && parsed.profiles.length > 0) {
        return parsed;
      }
    }
  } catch {
    // ignore corrupted storage
  }
  return createDefaultStore();
}

function saveStore(store) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(store));
  } catch {
    // ignore storage quota
  }
}

const TABS = [
  { id: 'home', label: 'Home', icon: '⌂' },
  { id: 'ai_picks', label: 'For You', icon: '✦' },
  { id: 'search', label: 'Search', icon: '⌕' },
  { id: 'library', label: 'Library', icon: '★' },
  { id: 'addons', label: 'Sources', icon: '⊞' },
  { id: 'settings', label: 'Settings', icon: '⚙' },
];

const state = {
  store: loadStore(),
  phoneMode: false,
  tab: 'home',
  showProfiles: false,
  profilesManageMode: false,
  editingProfile: null,
  creatingProfile: false,
  editorAvatarCat: 'MOVIES',
  editorAvatarId: 'mov_space',
  pinUnlockProfile: null,
  pinEntered: '',
  pinError: '',

  apkMeta: { available: false, sizeLabel: '' },
  catalog: {
    featured: CURATED_MASTERPIECES.slice(0, 6),
    trendingMovies: CURATED_MASTERPIECES.filter((i) => i.type === 'movie'),
    trendingSeries: CURATED_MASTERPIECES.filter((i) => i.type === 'series'),
    openCinema: [],
    loading: true,
  },
  heroIndex: 0,
  homeFilter: 'ALL',

  // AI Picks
  aiMood: 'Balanced',
  aiPrompt: '',
  aiTypeFilter: 'ALL',

  // Search
  searchQuery: '',
  searchTypeFilter: 'ALL',
  searchResults: [],
  searching: false,

  // Library
  libraryTab: 'SAVED',
  libraryTypeFilter: 'ALL',

  // Detail
  selectedMedia: null,
  detailLoading: false,
  selectedSeason: 1,
  selectedEpisode: null,
  streams: [],
  streamsLoading: false,
  streamCat: 'ALL',
  streamQuality: 'All',
  streamAddonFilter: 'All',
  showCustomMagnetModal: false,

  // Sources / Addons
  addonFilter: 'ALL',
  addonInstallUrl: '',
  addonInstalling: false,

  // Settings stack
  settingsStack: ['ROOT'],

  // Quick actions sheet
  quickMedia: null,

  // Toast
  toastText: '',
  toastTimer: null,
};

const mediaLookup = new Map();
function indexMedia(list) {
  (list || []).forEach((m) => {
    if (m && m.id) mediaLookup.set(m.id, m);
  });
}
indexMedia(CURATED_MASTERPIECES);

function activeProfile() {
  return (
    state.store.profiles.find((p) => p.id === state.store.activeProfileId) ||
    state.store.profiles[0]
  );
}

function updateActiveProfile(mutator) {
  state.store.profiles = state.store.profiles.map((p) =>
    p.id === activeProfile().id ? mutator(p) : p
  );
  saveStore(state.store);
}

function updateSettings(mutator) {
  updateActiveProfile((p) => ({ ...p, settings: mutator(p.settings) }));
  applyTheme();
  render();
}

function showToast(msg) {
  state.toastText = msg;
  clearTimeout(state.toastTimer);
  renderToastOnly();
  state.toastTimer = setTimeout(() => {
    state.toastText = '';
    renderToastOnly();
  }, 2600);
}

function renderToastOnly() {
  const el = document.getElementById('toastHost');
  if (!el) return;
  el.innerHTML = state.toastText ? `<div class="toast">${esc(state.toastText)}</div>` : '';
}

function applyTheme() {
  const s = activeProfile().settings;
  const palette = ACCENT_PALETTES[s.accentPalette] || ACCENT_PALETTES.GOOGLE_BLUE;
  const prefersDark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
  const isDark = s.themeMode === 'DARK' || (s.themeMode === 'SYSTEM' && prefersDark);
  const tokens = isDark ? palette.dark : palette.light;
  const root = document.documentElement.style;

  root.setProperty('--primary', tokens.primary);
  root.setProperty('--on-primary', tokens.onPrimary);
  root.setProperty('--primary-container', tokens.primaryContainer);
  root.setProperty('--on-primary-container', tokens.onPrimaryContainer);
  root.setProperty('--bg', isDark && s.amoledPureBlack ? '#000000' : tokens.bg);
  root.setProperty('--surface', isDark && s.amoledPureBlack ? '#08090c' : tokens.surface);
  root.setProperty('--surface-variant', tokens.surfaceVariant);
  root.setProperty('--surface-elevated', tokens.surfaceElevated);
  root.setProperty('--text', tokens.text);
  root.setProperty('--muted', tokens.muted);
  root.setProperty('--border', tokens.border);
  root.setProperty('--poster-radius', `${s.uiLayout.posterCornerRadiusDp || 16}px`);
  root.setProperty(
    '--density-scale',
    s.uiDensity === 'COMPACT' ? '0.93' : s.uiDensity === 'COMFORTABLE' ? '1.07' : '1'
  );
}

const player = new LuminaPlayerController({
  onClose: () => render(),
  onSaveProgress: (session, positionMs, durationMs) => {
    if (!session.media || durationMs <= 0) return;
    const watched = positionMs / durationMs >= 0.88;
    updateActiveProfile((p) => {
      const rest = p.watchHistory.filter(
        (h) => !(h.mediaId === session.media.id && h.episodeId === (session.episode?.id || null))
      );
      return {
        ...p,
        watchHistory: [
          {
            mediaId: session.media.id,
            type: session.media.type,
            title: session.media.title,
            posterUrl: session.media.posterUrl || '',
            backdropUrl: session.media.backdropUrl || '',
            episodeId: session.episode?.id || null,
            episodeLabel: session.episode ? `S${session.episode.season}E${session.episode.episode}` : null,
            positionMs,
            durationMs,
            watched,
            updatedAtEpochMs: Date.now(),
          },
          ...rest,
        ].slice(0, 60),
      };
    });
  },
  onUpdateSettings: (fn) => {
    updateActiveProfile((p) => ({ ...p, settings: fn(p.settings) }));
  },
  onToast: showToast,
});

function computeAiRecommendations() {
  const prof = activeProfile();
  const watchedIds = new Set(prof.watchHistory.filter((h) => h.watched).map((h) => h.mediaId));
  const tasteGenres = new Set(
    prof.library.flatMap((m) => (m.genres || []).map((g) => g.toLowerCase()))
  );
  const preset = AI_MOOD_PRESETS.find((m) => m.id === state.aiMood) || AI_MOOD_PRESETS[0];
  const promptTokens = state.aiPrompt
    .toLowerCase()
    .split(/[^a-z0-9]+/)
    .filter((t) => t.length >= 2);

  const scored = CURATED_MASTERPIECES.filter((item) => !watchedIds.has(item.id)).map((pick) => {
    let score = 72;
    const reasons = [];
    const genreHit = pick.genres.find((g) => tasteGenres.has(g.toLowerCase()));
    if (genreHit) {
      score += 10;
      reasons.push(`Matches your ${genreHit} taste`);
    }
    const moodHits = preset.keywords.filter(
      (kw) =>
        pick.genres.some((g) => g.toLowerCase().includes(kw)) ||
        pick.tags.some((t) => t.toLowerCase().includes(kw)) ||
        (kw === 'series' && pick.type === 'series')
    ).length;
    score += moodHits * 6;

    if (promptTokens.length > 0) {
      const hay = `${pick.title} ${pick.genres.join(' ')} ${pick.tags.join(' ')} ${pick.overview} ${pick.type}`.toLowerCase();
      const hits = promptTokens.filter((t) => hay.includes(t)).length;
      score += hits * 12;
      if (hits > 0) reasons.push(`Tailored to "${state.aiPrompt}"`);
    }
    if (pick.rating >= 8.7) score += 5;

    return {
      media: pick,
      matchScore: Math.max(74, Math.min(99, score)),
      reason: reasons.length ? `${reasons[0]} · ${pick.overview}` : pick.overview,
      moodTag: preset.label,
    };
  });

  scored.sort((a, b) => b.matchScore - a.matchScore);
  return scored.slice(0, 14);
}

function toggleLibrary(media) {
  let added = false;
  updateActiveProfile((p) => {
    const exists = p.library.some((i) => i.id === media.id);
    added = !exists;
    return {
      ...p,
      library: exists ? p.library.filter((i) => i.id !== media.id) : [media, ...p.library],
    };
  });
  showToast(added ? `Added "${media.title}" to Library` : `Removed "${media.title}" from Library`);
  render();
}

function toggleWatched(media, episode = null) {
  let nowWatched = false;
  const epId = episode ? episode.id : null;
  updateActiveProfile((p) => {
    const existing = p.watchHistory.find((h) => h.mediaId === media.id && h.episodeId === epId);
    nowWatched = !(existing && existing.watched);
    const rest = p.watchHistory.filter((h) => !(h.mediaId === media.id && h.episodeId === epId));
    if (!nowWatched) return { ...p, watchHistory: rest };
    return {
      ...p,
      watchHistory: [
        {
          mediaId: media.id,
          type: media.type,
          title: media.title,
          posterUrl: media.posterUrl || '',
          backdropUrl: media.backdropUrl || '',
          episodeId: epId,
          episodeLabel: episode ? `S${episode.season}E${episode.episode}` : null,
          positionMs: 1,
          durationMs: 1,
          watched: true,
          updatedAtEpochMs: Date.now(),
        },
        ...rest,
      ],
    };
  });
  showToast(nowWatched ? 'Marked as watched' : 'Marked as unwatched');
  render();
}

async function openMediaDetail(media) {
  indexMedia([media]);
  state.selectedMedia = media;
  state.detailLoading = true;
  state.selectedEpisode = null;
  state.selectedSeason = 1;
  state.streams = [];
  state.streamsLoading = true;
  state.streamCat = 'ALL';
  state.streamQuality = 'All';
  state.streamAddonFilter = 'All';
  state.tab = 'detail';
  render();

  try {
    const res = await fetch(`/api/meta/${media.type}/${encodeURIComponent(media.imdbId || media.id)}`);
    const data = await res.json();
    if (data.meta) {
      state.selectedMedia = { ...media, ...data.meta, posterUrl: data.meta.posterUrl || media.posterUrl, backdropUrl: data.meta.backdropUrl || media.backdropUrl };
      indexMedia([state.selectedMedia]);
      if (state.selectedMedia.type === 'series' && state.selectedMedia.episodes?.length > 0) {
        const seasons = [...new Set(state.selectedMedia.episodes.map((e) => e.season))].sort((a, b) => a - b);
        state.selectedSeason = seasons.includes(1) ? 1 : seasons[0];
        state.selectedEpisode = state.selectedMedia.episodes.find((e) => e.season === state.selectedSeason) || state.selectedMedia.episodes[0];
      }
    }
  } catch {
    // keep initial item metadata
  }
  state.detailLoading = false;
  render();
  await loadStreamsFor(state.selectedMedia, state.selectedEpisode);
}

async function loadStreamsFor(media, episode = null) {
  if (!media) return;
  state.streamsLoading = true;
  render();

  const stremioId = episode ? episode.id : media.imdbId || media.id;
  let fetched = [];
  try {
    const addonsParam = encodeURIComponent(JSON.stringify(state.store.addons));
    const res = await fetch(`/api/streams/${media.type}/${encodeURIComponent(stremioId)}?addons=${addonsParam}`);
    const data = await res.json();
    if (Array.isArray(data.streams) && data.streams.length > 0) {
      fetched = data.streams;
    }
  } catch {
    fetched = [];
  }

  if (fetched.length === 0) {
    fetched = buildDemoStreamsForTitle(media, episode);
  }

  if (activeProfile().settings.preferDirectHttpsStreams) {
    const rank = { HTTPS_DIRECT: 0, HLS_OR_DASH: 1, P2P_MAGNET: 2 };
    fetched.sort((a, b) => (rank[a.transport] ?? 9) - (rank[b.transport] ?? 9));
  }

  state.streams = fetched;
  state.streamsLoading = false;
  render();
}

function launchPlayback(media, episode, stream) {
  const prof = activeProfile();
  const historyMatch = prof.watchHistory.find(
    (h) => h.mediaId === media.id && h.episodeId === (episode?.id || null) && !h.watched
  );
  const isTorrent = stream.transport === 'P2P_MAGNET';
  const streamUrl =
    stream.url && /^https?:\/\//i.test(stream.url)
      ? stream.url
      : 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4';

  const epLabel = episode ? `S${episode.season}E${episode.episode} · ${episode.title}` : '';
  const subtitleLabel = [epLabel, stream.addonName, stream.qualityTag, isTorrent ? 'P2P Sequential Engine' : 'Direct Stream']
    .filter(Boolean)
    .join(' · ');

  player.open(
    {
      media,
      episode,
      title: media.title,
      subtitleLabel,
      streamUrl,
      isTorrent,
      resumeMs: historyMatch?.positionMs || 0,
    },
    prof.settings
  );
}

function launchDirectMagnet(rawMagnet, customTitle, attachMedia = null, episode = null) {
  const trimmed = (rawMagnet || '').trim();
  const isHash = /^[a-fA-F0-9]{40}$/.test(trimmed);
  const magnet = isHash ? `magnet:?xt=urn:btih:${trimmed}` : trimmed;
  if (!magnet.toLowerCase().startsWith('magnet:?')) {
    showToast('Enter a valid magnet:? link or 40-character infoHash.');
    return false;
  }
  const media = attachMedia || {
    id: `magnet_${Date.now()}`,
    title: customTitle || 'Magnet P2P Stream',
    type: 'movie',
    posterUrl: '',
    backdropUrl: '',
  };
  launchPlayback(media, episode, {
    id: `mag_${Date.now()}`,
    addonName: 'Built-in Torrent Engine',
    title: media.title,
    qualityTag: 'P2P',
    url: 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4',
    magnetUri: magnet,
    transport: 'P2P_MAGNET',
  });
  return true;
}

async function fetchHomeCatalog() {
  state.catalog.loading = true;
  render();
  try {
    const res = await fetch('/api/home');
    const data = await res.json();
    if (data.trendingMovies?.length || data.trendingSeries?.length || data.openCinema?.length) {
      state.catalog = {
        featured: data.featured?.length ? data.featured : CURATED_MASTERPIECES.slice(0, 6),
        trendingMovies: data.trendingMovies?.length ? data.trendingMovies : CURATED_MASTERPIECES.filter((i) => i.type === 'movie'),
        trendingSeries: data.trendingSeries?.length ? data.trendingSeries : CURATED_MASTERPIECES.filter((i) => i.type === 'series'),
        openCinema: data.openCinema || [],
        loading: false,
      };
      indexMedia([
        ...state.catalog.featured,
        ...state.catalog.trendingMovies,
        ...state.catalog.trendingSeries,
        ...state.catalog.openCinema,
      ]);
    } else {
      state.catalog.loading = false;
    }
  } catch {
    state.catalog.loading = false;
  }
  render();
}

let searchDebounce = null;
function triggerSearch(q) {
  state.searchQuery = q;
  clearTimeout(searchDebounce);
  if (!q.trim()) {
    state.searchResults = [];
    state.searching = false;
    render();
    return;
  }
  state.searching = true;
  render();
  searchDebounce = setTimeout(async () => {
    try {
      const res = await fetch(`/api/search?q=${encodeURIComponent(q.trim())}`);
      const data = await res.json();
      const live = Array.isArray(data.results) ? data.results : [];
      const localMatches = CURATED_MASTERPIECES.filter((m) =>
        `${m.title} ${m.genres.join(' ')} ${m.overview}`.toLowerCase().includes(q.trim().toLowerCase())
      );
      const seen = new Set();
      const merged = [];
      for (const item of [...live, ...localMatches]) {
        const k = `${item.type}_${item.id}`;
        if (!seen.has(k)) {
          seen.add(k);
          merged.push(item);
        }
      }
      indexMedia(merged);
      state.searchResults = merged;
    } catch {
      state.searchResults = [];
    }
    state.searching = false;
    render();
  }, 260);
}

// Auto-scroll Hero Spotlight
setInterval(() => {
  const s = activeProfile().settings;
  if (state.tab === 'home' && s.uiLayout.heroAutoScroll && s.uiLayout.heroStyle === 'FULL_BLEED' && state.catalog.featured.length > 1) {
    state.heroIndex = (state.heroIndex + 1) % state.catalog.featured.length;
    render();
  }
}, 6000);

function renderPosterCard(media) {
  const prof = activeProfile();
  const ui = prof.settings.uiLayout;
  const isWatched = prof.watchHistory.some((h) => h.mediaId === media.id && h.watched);
  const styleClass = ui.posterCardStyle === 'LANDSCAPE' ? 'landscape' : ui.posterCardStyle === 'COMPACT' ? 'compact' : '';
  const imgSrc = ui.posterCardStyle === 'LANDSCAPE' ? media.backdropUrl || media.posterUrl : media.posterUrl || media.backdropUrl;
  const metaParts = [
    media.year,
    ui.showTypeBadgeOnCards ? (media.type === 'series' ? 'Series' : 'Movie') : '',
    ui.showRatingsOnCards && media.rating > 0 ? `★ ${media.rating.toFixed(1)}` : '',
    ui.showWatchedBadgeOnCards && isWatched ? 'Watched' : '',
  ].filter(Boolean);

  return `
    <div class="poster-card ${styleClass}" data-open-media="${esc(media.id)}" role="button" tabindex="0">
      <div class="poster-media">
        ${
          imgSrc
            ? `<img class="poster-img" src="${esc(imgSrc)}" alt="${esc(media.title)}" loading="lazy" referrerpolicy="no-referrer" onerror="this.style.display='none';this.nextElementSibling.style.display='flex';" />`
            : ''
        }
        <div class="poster-fallback" style="${imgSrc ? 'display:none;' : 'display:flex;'}">
          <span>${esc(media.title)}</span>
        </div>
        <button class="poster-quick-btn" data-quick-media="${esc(media.id)}" aria-label="Quick actions" title="Quick actions">⋮</button>
      </div>
      ${ui.showTitlesBelowPosters ? `<div class="poster-title">${esc(media.title)}</div>` : ''}
      ${metaParts.length ? `<div class="poster-meta">${esc(metaParts.join(' · '))}</div>` : ''}
    </div>
  `;
}

function renderTopHeader(overlay = false) {
  const prof = activeProfile();
  const av = AVATAR_CATALOG.find((a) => a.id === prof.avatarId) || AVATAR_CATALOG[0];
  return `
    <header class="top-header ${overlay ? 'overlay' : ''}">
      <span class="header-brand-mobile">Lumina</span>
      <div class="header-actions">
        <span class="text-meta-inline">${prof.settings.requireVpnForP2p ? 'VPN Guard' : 'HTTPS'}</span>
        <button class="icon-btn" id="hdrMagnetBtn" title="Stream Magnet Link" aria-label="Stream Magnet Link">⛓</button>
        <button class="icon-btn" id="hdrRefreshBtn" title="Refresh Catalog" aria-label="Refresh Catalog">↻</button>
        <button class="icon-btn" id="hdrTogglePhoneBtn" title="${state.phoneMode ? 'Switch to Full Desktop View' : 'Preview in Android Phone Frame'}" aria-label="Toggle Phone Frame">${state.phoneMode ? '⛶' : '📱'}</button>
        <button class="avatar-badge circular" id="hdrProfileBtn" title="Switch Profile (${esc(prof.name)})" style="width:38px;height:38px;font-size:18px;background:linear-gradient(135deg,${av.start},${av.end});">
          ${av.glyph}
          ${prof.pin ? '<span class="avatar-lock">🔒</span>' : ''}
        </button>
      </div>
    </header>
  `;
}

function renderHomeScreen() {
  const prof = activeProfile();
  const ui = prof.settings.uiLayout;
  const featured = state.catalog.featured;
  const hero = featured[state.heroIndex % Math.max(1, featured.length)];
  const inLib = hero && prof.library.some((i) => i.id === hero.id);
  const continueList = prof.watchHistory.filter((h) => !h.watched && h.positionMs > 0);
  const aiPicks = computeAiRecommendations().slice(0, 10);

  const filterMedia = (arr) =>
    state.homeFilter === 'ALL' ? arr : arr.filter((i) => i.type === state.homeFilter);

  let heroHtml = '';
  if (ui.heroStyle === 'FULL_BLEED' && hero) {
    const heroMeta = [hero.year, hero.type === 'series' ? 'Web Series' : 'Movie', hero.rating > 0 ? `★ ${hero.rating.toFixed(1)}` : ''].filter(Boolean).join(' · ');
    heroHtml = `
      <section class="hero-full">
        <img class="hero-bg-img" src="${esc(hero.backdropUrl || hero.posterUrl)}" alt="${esc(hero.title)}" referrerpolicy="no-referrer" onerror="this.style.display='none';" />
        <div class="hero-scrim"></div>
        ${renderTopHeader(true)}
        <div class="hero-content">
          <h1 class="hero-title">${esc(hero.title)}</h1>
          <div class="hero-meta">${esc(heroMeta)}</div>
          ${hero.overview ? `<p class="hero-overview">${esc(hero.overview)}</p>` : ''}
          <div class="hero-actions">
            <button class="btn-primary" data-open-media="${esc(hero.id)}">▶ Watch Now</button>
            <button class="btn-tonal" data-toggle-lib="${esc(hero.id)}">${inLib ? '✓ Saved' : '+ My List'}</button>
          </div>
        </div>
        <div class="hero-dots">
          ${featured
            .slice(0, 8)
            .map(
              (_, i) =>
                `<button class="hero-dot ${i === state.heroIndex % featured.length ? 'active' : ''}" data-hero-dot="${i}" aria-label="Slide ${i + 1}"></button>`
            )
            .join('')}
        </div>
      </section>
    `;
  } else {
    heroHtml = renderTopHeader(false);
    if (ui.heroStyle === 'COMPACT_CARD' && hero) {
      heroHtml += `
        <section class="hero-compact">
          <img class="hero-bg-img" src="${esc(hero.backdropUrl || hero.posterUrl)}" alt="${esc(hero.title)}" referrerpolicy="no-referrer" onerror="this.style.display='none';" />
          <div class="hero-scrim"></div>
          <div style="position:absolute;left:20px;right:20px;bottom:18px;display:flex;align-items:flex-end;justify-content:space-between;gap:12px;flex-wrap:wrap;">
            <div>
              <h2 style="font-family:var(--font-display);font-size:22px;color:#fff;">${esc(hero.title)}</h2>
              <div style="font-size:12.5px;color:rgba(255,255,255,0.8);">${esc(hero.year)} · ${hero.type === 'series' ? 'Series' : 'Movie'}</div>
            </div>
            <div style="display:flex;gap:8px;">
              <button class="btn-primary" data-open-media="${esc(hero.id)}" style="min-height:38px;padding:8px 16px;">▶ Watch</button>
              <button class="btn-tonal" data-toggle-lib="${esc(hero.id)}" style="min-height:38px;padding:8px 14px;">${inLib ? 'Saved' : 'My List'}</button>
            </div>
          </div>
        </section>
      `;
    }
  }

  const filteredContinue = filterMedia(continueList);
  const filteredAi = aiPicks.filter((r) => state.homeFilter === 'ALL' || r.media.type === state.homeFilter);

  return `
    ${heroHtml}
    <div class="screen-pad" style="padding-top:12px;">
      <div class="filter-bar">
        <button class="filter-btn ${state.homeFilter === 'ALL' ? 'active' : ''}" data-home-filter="ALL">All</button>
        <button class="filter-btn ${state.homeFilter === 'movie' ? 'active' : ''}" data-home-filter="movie">Movies</button>
        <button class="filter-btn ${state.homeFilter === 'series' ? 'active' : ''}" data-home-filter="series">Web Series</button>
      </div>

      ${
        ui.showContinueWatchingRow && filteredContinue.length > 0
          ? `
        <div class="section-head">
          <h2 class="section-title">Continue Watching</h2>
        </div>
        <div class="carousel-row">
          ${filteredContinue
            .map((entry) => {
              const pct = entry.durationMs > 0 ? Math.min(100, Math.round((entry.positionMs / entry.durationMs) * 100)) : 20;
              const img = entry.backdropUrl || entry.posterUrl;
              return `
                <button class="cw-card" data-open-history="${esc(entry.mediaId)}">
                  <div class="cw-thumb">
                    ${img ? `<img class="poster-img" src="${esc(img)}" alt="${esc(entry.title)}" referrerpolicy="no-referrer" />` : `<div class="poster-fallback">${esc(entry.title)}</div>`}
                    <div class="cw-progress-track"><div class="cw-progress-fill" style="width:${pct}%"></div></div>
                  </div>
                  <div class="poster-title">${esc(entry.title)}</div>
                  <div class="poster-meta">${esc([entry.episodeLabel, `${pct}% watched`].filter(Boolean).join(' · '))}</div>
                </button>
              `;
            })
            .join('')}
        </div>
      `
          : ''
      }

      ${
        ui.showAiRecommendedRow && filteredAi.length > 0
          ? `
        <div class="section-head">
          <h2 class="section-title">AI Recommended For You</h2>
          <button class="section-link" data-nav="ai_picks">Explore ›</button>
        </div>
        <div class="carousel-row">
          ${filteredAi.map((r) => renderPosterCard(r.media)).join('')}
        </div>
      `
          : ''
      }

      ${
        state.homeFilter === 'ALL' || state.homeFilter === 'movie'
          ? `
        <div class="section-head">
          <h2 class="section-title">Trending Movies</h2>
        </div>
        <div class="carousel-row">
          ${state.catalog.trendingMovies.map(renderPosterCard).join('')}
        </div>
      `
          : ''
      }

      ${
        state.homeFilter === 'ALL' || state.homeFilter === 'series'
          ? `
        <div class="section-head">
          <h2 class="section-title">Trending Web Series</h2>
        </div>
        <div class="carousel-row">
          ${state.catalog.trendingSeries.map(renderPosterCard).join('')}
        </div>
      `
          : ''
      }

      ${
        ui.showOpenCinemaRow && (state.homeFilter === 'ALL' || state.homeFilter === 'movie') && state.catalog.openCinema.length > 0
          ? `
        <div class="section-head">
          <h2 class="section-title">Instant Play · Open Cinema</h2>
        </div>
        <div class="carousel-row">
          ${state.catalog.openCinema.map(renderPosterCard).join('')}
        </div>
      `
          : ''
      }
    </div>
  `;
}

function renderAiPicksScreen() {
  const recs = computeAiRecommendations();
  const filtered = state.aiTypeFilter === 'ALL' ? recs : recs.filter((r) => r.media.type === state.aiTypeFilter);
  return `
    ${renderTopHeader(false)}
    <div class="screen-pad">
      <div style="display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:14px;">
        <div>
          <h1 class="page-heading">AI Picks For You</h1>
          <p class="page-sub">Smart curator tuned to your watch taste, library &amp; mood</p>
        </div>
      </div>

      <form id="aiPromptForm" class="input-wrap" style="margin-bottom:12px;">
        <span style="color:var(--primary);">✦</span>
        <input id="aiPromptInput" class="text-input" placeholder="Ask AI: e.g. dark sci-fi series like Dark..." value="${esc(state.aiPrompt)}" />
        ${state.aiPrompt ? '<button type="button" id="aiClearPromptBtn" style="color:var(--muted);padding:4px 8px;">✕</button>' : ''}
        <button type="submit" class="btn-primary" style="min-height:36px;padding:6px 14px;">Curate</button>
      </form>

      <div class="filter-bar">
        ${AI_MOOD_PRESETS.map(
          (m) => `<button class="filter-btn ${state.aiMood === m.id ? 'active' : ''}" data-ai-mood="${esc(m.id)}">${esc(m.label)}</button>`
        ).join('')}
      </div>

      <div class="filter-bar" style="margin-bottom:12px;">
        <button class="filter-btn ${state.aiTypeFilter === 'ALL' ? 'active' : ''}" data-ai-type="ALL">All (${recs.length})</button>
        <button class="filter-btn ${state.aiTypeFilter === 'movie' ? 'active' : ''}" data-ai-type="movie">Movies</button>
        <button class="filter-btn ${state.aiTypeFilter === 'series' ? 'active' : ''}" data-ai-type="series">Web Series</button>
      </div>

      <div style="display:grid;grid-template-columns:repeat(auto-fill,minmax(320px,1fr));gap:12px;">
        ${filtered
          .map(
            (r) => `
          <button class="ai-card" data-open-media="${esc(r.media.id)}">
            <div class="ai-poster">
              <img class="poster-img" src="${esc(r.media.posterUrl)}" alt="${esc(r.media.title)}" loading="lazy" referrerpolicy="no-referrer" onerror="this.style.display='none';" />
            </div>
            <div class="ai-body">
              <div class="ai-match tabular">${r.matchScore}% Match · ${r.media.type === 'series' ? 'Series' : 'Movie'}</div>
              <div class="ai-title">${esc(r.media.title)}</div>
              <div class="poster-meta">${esc([r.media.year, r.media.rating > 0 ? `★ ${r.media.rating.toFixed(1)}` : '', ...(r.media.genres || []).slice(0, 2)].filter(Boolean).join(' · '))}</div>
              <div class="ai-reason">${esc(r.reason)}</div>
            </div>
            <div class="play-circle">▶</div>
          </button>
        `
          )
          .join('')}
      </div>
    </div>
  `;
}

function renderSearchScreen() {
  const displayed =
    state.searchTypeFilter === 'ALL'
      ? state.searchResults
      : state.searchResults.filter((m) => m.type === state.searchTypeFilter);
  const suggestions = ['Interstellar', 'Breaking Bad', 'Big Buck Bunny', 'Dune', 'Severance', 'Sintel'];

  return `
    ${renderTopHeader(false)}
    <div class="screen-pad">
      <h1 class="page-heading" style="margin-bottom:12px;">Search</h1>
      <div class="input-wrap" style="margin-bottom:12px;">
        <span style="color:var(--muted);">⌕</span>
        <input id="searchInput" class="text-input" placeholder="Search movies, web series, or Open Cinema..." value="${esc(state.searchQuery)}" />
        ${state.searchQuery ? '<button id="searchClearBtn" style="color:var(--muted);padding:4px 8px;">✕</button>' : ''}
      </div>

      ${
        !state.searchQuery.trim()
          ? `
        <div class="settings-section-label">Try Searching</div>
        <div class="filter-bar">
          ${suggestions.map((s) => `<button class="filter-btn" data-quick-search="${esc(s)}">${esc(s)}</button>`).join('')}
        </div>
      `
          : `
        <div class="filter-bar" style="margin-bottom:14px;">
          <button class="filter-btn ${state.searchTypeFilter === 'ALL' ? 'active' : ''}" data-search-type="ALL">All (${state.searchResults.length})</button>
          <button class="filter-btn ${state.searchTypeFilter === 'movie' ? 'active' : ''}" data-search-type="movie">Movies</button>
          <button class="filter-btn ${state.searchTypeFilter === 'series' ? 'active' : ''}" data-search-type="series">Web Series</button>
        </div>
        ${
          state.searching
            ? '<p class="page-sub" style="padding:28px 0;">Searching Cinemeta &amp; Open Cinema...</p>'
            : displayed.length === 0
              ? '<p class="page-sub" style="padding:28px 0;">No titles found for that query.</p>'
              : `<div class="poster-grid">${displayed.map(renderPosterCard).join('')}</div>`
        }
      `
      }
    </div>
  `;
}

function renderLibraryScreen() {
  const prof = activeProfile();
  const watchedList = prof.watchHistory
    .filter((h) => h.watched)
    .map((h) => ({ id: h.mediaId, title: h.title, type: h.type, posterUrl: h.posterUrl, backdropUrl: h.backdropUrl, imdbId: h.mediaId.startsWith('tt') ? h.mediaId : null }));
  const progressList = prof.watchHistory
    .filter((h) => !h.watched && h.positionMs > 0)
    .map((h) => ({ id: h.mediaId, title: h.title, type: h.type, posterUrl: h.posterUrl, backdropUrl: h.backdropUrl, imdbId: h.mediaId.startsWith('tt') ? h.mediaId : null }));

  indexMedia([...prof.library, ...watchedList, ...progressList]);

  const raw = state.libraryTab === 'SAVED' ? prof.library : state.libraryTab === 'WATCHED' ? watchedList : progressList;
  const displayed = state.libraryTypeFilter === 'ALL' ? raw : raw.filter((m) => m.type === state.libraryTypeFilter);

  return `
    ${renderTopHeader(false)}
    <div class="screen-pad">
      <h1 class="page-heading">My Library</h1>
      <p class="page-sub" style="margin-bottom:12px;">Click ⋮ on any poster for quick actions</p>

      <div class="filter-bar">
        <button class="filter-btn ${state.libraryTab === 'SAVED' ? 'active' : ''}" data-lib-tab="SAVED">Saved (${prof.library.length})</button>
        <button class="filter-btn ${state.libraryTab === 'WATCHED' ? 'active' : ''}" data-lib-tab="WATCHED">Watched (${watchedList.length})</button>
        <button class="filter-btn ${state.libraryTab === 'PROGRESS' ? 'active' : ''}" data-lib-tab="PROGRESS">In Progress (${progressList.length})</button>
      </div>
      <div class="filter-bar" style="margin-bottom:16px;">
        <button class="filter-btn ${state.libraryTypeFilter === 'ALL' ? 'active' : ''}" data-lib-type="ALL">All</button>
        <button class="filter-btn ${state.libraryTypeFilter === 'movie' ? 'active' : ''}" data-lib-type="movie">Movies</button>
        <button class="filter-btn ${state.libraryTypeFilter === 'series' ? 'active' : ''}" data-lib-type="series">Web Series</button>
      </div>

      ${
        displayed.length === 0
          ? '<div class="group-card" style="padding:24px;color:var(--muted);">No titles in this list yet. Open any movie or series to save or watch it.</div>'
          : `<div class="poster-grid">${displayed.map(renderPosterCard).join('')}</div>`
      }
    </div>
  `;
}

function renderSourcesScreen() {
  const addons = state.store.addons;
  const savedMagnets = activeProfile().savedMagnets || [];
  const streamAddons = addons.filter((a) => a.resources.includes('stream'));
  const catalogAddons = addons.filter((a) => !a.resources.includes('stream') && (a.resources.includes('catalog') || a.resources.includes('meta')));
  const subAddons = addons.filter((a) => !a.resources.includes('stream') && !a.resources.includes('catalog') && a.resources.includes('subtitles'));

  const sections = [
    { key: 'STREAMS', title: 'Stream Providers', items: streamAddons },
    { key: 'CATALOGS', title: 'Catalog & Metadata', items: catalogAddons },
    { key: 'SUBTITLES', title: 'Subtitle Providers', items: subAddons },
  ].filter((sec) => (state.addonFilter === 'ALL' || state.addonFilter === sec.key) && sec.items.length > 0);

  return `
    ${renderTopHeader(false)}
    <div class="screen-pad" style="max-width:860px;">
      <h1 class="page-heading">Sources &amp; Addons</h1>
      <p class="page-sub" style="margin-bottom:14px;">Categorized Stremio addons &amp; built-in P2P Magnet Streamer</p>

      <div class="settings-section-label">Direct Torrent / Magnet Streamer</div>
      <div class="group-card" style="padding:16px;display:flex;flex-direction:column;gap:10px;">
        <div class="input-wrap">
          <input id="magnetTitleInput" class="text-input" placeholder="Optional title (e.g. Interstellar 4K)" />
        </div>
        <div class="input-wrap">
          <input id="magnetUriInput" class="text-input" placeholder="Paste magnet:?xt=urn:btih:... or 40-char infoHash" />
        </div>
        <div style="display:flex;gap:10px;flex-wrap:wrap;">
          <button class="btn-primary" id="streamMagnetNowBtn">▶ Stream Now</button>
          <button class="btn-outline" id="saveMagnetBtn">Save Magnet</button>
        </div>
        ${
          savedMagnets.length > 0
            ? `
          <div class="group-divider" style="margin:6px 0;"></div>
          ${savedMagnets
            .map(
              (m) => `
            <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;padding:6px 0;">
              <div style="min-width:0;">
                <div class="row-title" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(m.title)}</div>
                <div class="row-sub tabular" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(m.magnetUri)}</div>
              </div>
              <div style="display:flex;gap:6px;flex-shrink:0;">
                <button class="btn-tonal" data-play-saved-magnet="${esc(m.id)}" style="min-height:34px;padding:6px 12px;">Play</button>
                <button class="btn-outline btn-danger" data-del-saved-magnet="${esc(m.id)}" style="min-height:34px;padding:6px 10px;">✕</button>
              </div>
            </div>
          `
            )
            .join('')}
        `
            : ''
        }
      </div>

      <div class="settings-section-label">Install Stremio Addon Manifest</div>
      <form id="installAddonForm" class="group-card" style="padding:14px;display:flex;gap:10px;flex-wrap:wrap;">
        <div class="input-wrap" style="flex:1;min-width:220px;">
          <input id="addonUrlInput" class="text-input" placeholder="https://.../manifest.json or stremio://..." value="${esc(state.addonInstallUrl)}" />
        </div>
        <button type="submit" class="btn-primary" ${state.addonInstalling ? 'disabled' : ''}>${state.addonInstalling ? 'Installing...' : 'Install Addon'}</button>
      </form>

      <div class="filter-bar" style="margin-top:16px;">
        <button class="filter-btn ${state.addonFilter === 'ALL' ? 'active' : ''}" data-addon-cat="ALL">All (${addons.length})</button>
        <button class="filter-btn ${state.addonFilter === 'STREAMS' ? 'active' : ''}" data-addon-cat="STREAMS">Streams (${streamAddons.length})</button>
        <button class="filter-btn ${state.addonFilter === 'CATALOGS' ? 'active' : ''}" data-addon-cat="CATALOGS">Catalogs (${catalogAddons.length})</button>
        <button class="filter-btn ${state.addonFilter === 'SUBTITLES' ? 'active' : ''}" data-addon-cat="SUBTITLES">Subtitles (${subAddons.length})</button>
      </div>

      ${sections
        .map(
          (sec) => `
        <div class="settings-section-label">${sec.title} (${sec.items.length})</div>
        <div class="group-card">
          ${sec.items
            .map(
              (a, idx) => `
            <div class="drill-row" style="cursor:default;">
              <div class="row-body">
                <div class="row-title">${esc(a.name)}</div>
                <div class="row-sub">${esc(`v${a.version} · ${a.types.join(', ')} · ${a.description || a.manifestUrl}`)}</div>
              </div>
              ${!a.isBuiltIn ? `<button class="btn-outline btn-danger" data-remove-addon="${esc(a.id)}" style="min-height:34px;padding:4px 10px;">Remove</button>` : ''}
              <button data-toggle-addon="${esc(a.id)}" aria-label="Toggle ${esc(a.name)}">
                <div class="switch ${a.enabled ? 'on' : ''}"></div>
              </button>
            </div>
            ${idx < sec.items.length - 1 ? '<div class="group-divider"></div>' : ''}
          `
            )
            .join('')}
        </div>
      `
        )
        .join('')}
    </div>
  `;
}

function renderDetailScreen() {
  const media = state.selectedMedia;
  if (!media) return renderHomeScreen();
  const prof = activeProfile();
  const inLib = prof.library.some((i) => i.id === media.id);
  const isWatched = prof.watchHistory.some((h) => h.mediaId === media.id && h.episodeId === (state.selectedEpisode?.id || null) && h.watched);

  const seasons = media.episodes?.length
    ? [...new Set(media.episodes.map((e) => e.season))].sort((a, b) => a - b)
    : [];
  const seasonEps = media.episodes?.filter((e) => e.season === state.selectedSeason) || [];

  const counts = {
    ALL: state.streams.length,
    HTTPS_DIRECT: state.streams.filter((s) => s.transport === 'HTTPS_DIRECT').length,
    HLS_OR_DASH: state.streams.filter((s) => s.transport === 'HLS_OR_DASH').length,
    P2P_MAGNET: state.streams.filter((s) => s.transport === 'P2P_MAGNET').length,
  };
  const qualities = ['All', ...new Set(state.streams.map((s) => s.qualityTag))];
  const addonNames = ['All', ...new Set(state.streams.map((s) => s.addonName))];

  const filteredStreams = state.streams.filter(
    (s) =>
      (state.streamCat === 'ALL' || s.transport === state.streamCat) &&
      (state.streamQuality === 'All' || s.qualityTag === state.streamQuality) &&
      (state.streamAddonFilter === 'All' || s.addonName === state.streamAddonFilter)
  );

  const renderGroup = (title, sub, items) =>
    items.length === 0
      ? ''
      : `
      <div class="stream-group-head">
        <span class="stream-group-title">${title} (${items.length})</span>
        <span class="stream-group-sub">${sub}</span>
      </div>
      ${items
        .map((s) => {
          const metaLine = [
            s.fileSizeLabel,
            s.seeders != null ? `${s.seeders} seeds` : '',
            ...(s.videoTags || []),
            ...(s.audioTags || []),
          ]
            .filter(Boolean)
            .join(' · ');
          return `
            <button class="stream-card" data-play-stream="${esc(s.id)}">
              <div class="quality-col">
                <div class="quality-mark">${esc(s.qualityTag)}</div>
                ${s.isCachedDebrid ? '<div class="quality-sub">Cached</div>' : ''}
              </div>
              <div class="stream-body">
                <div class="stream-title">${esc(s.title)}</div>
                ${metaLine ? `<div class="stream-meta tabular">${esc(metaLine)}</div>` : ''}
                <div class="stream-addon">${esc(s.addonName)}</div>
              </div>
              <div class="play-circle">▶</div>
            </button>
          `;
        })
        .join('')}
    `;

  return `
    <section class="detail-hero">
      <img class="detail-bg" src="${esc(media.backdropUrl || media.posterUrl)}" alt="" referrerpolicy="no-referrer" onerror="this.style.display='none';" />
      <div class="detail-scrim"></div>
      <div style="position:absolute;top:14px;left:18px;z-index:5;">
        <button class="icon-btn" id="detailBackBtn" aria-label="Back">←</button>
      </div>
      <div class="detail-hero-inner">
        <div class="detail-poster">
          <img class="poster-img" src="${esc(media.posterUrl || media.backdropUrl)}" alt="${esc(media.title)}" referrerpolicy="no-referrer" onerror="this.style.display='none';" />
        </div>
        <div class="detail-info">
          <h1 class="detail-title">${esc(media.title)}</h1>
          <div class="poster-meta" style="font-size:13.5px;">
            ${esc([media.year, media.runtime, media.rating > 0 ? `★ ${media.rating.toFixed(1)}` : '', ...(media.genres || []).slice(0, 3)].filter(Boolean).join(' · '))}
          </div>
          ${media.overview ? `<p class="detail-overview">${esc(media.overview)}</p>` : ''}
          <div style="display:flex;gap:10px;flex-wrap:wrap;margin-top:6px;">
            ${
              state.streams[0]
                ? `<button class="btn-primary" data-play-stream="${esc(state.streams[0].id)}">▶ Play Top Stream</button>`
                : ''
            }
            <button class="btn-tonal" id="detailToggleLibBtn">${inLib ? '✓ In Library' : '+ Save'}</button>
            <button class="btn-outline" id="detailToggleWatchedBtn">${isWatched ? '✓ Watched' : 'Mark Watched'}</button>
            <button class="btn-outline" id="detailCustomMagnetBtn">Paste Magnet</button>
          </div>
        </div>
      </div>
    </section>

    <div class="screen-pad">
      ${
        seasons.length > 0
          ? `
        <div class="section-head" style="margin-top:4px;">
          <h2 class="section-title">Episodes</h2>
        </div>
        <div class="filter-bar" style="margin-bottom:10px;">
          ${seasons
            .map(
              (s) => `<button class="filter-btn ${state.selectedSeason === s ? 'active' : ''}" data-select-season="${s}">Season ${s}</button>`
            )
            .join('')}
        </div>
        <div style="max-height:290px;overflow-y:auto;padding-right:4px;margin-bottom:20px;">
          ${seasonEps
            .map((ep) => {
              const selected = state.selectedEpisode?.id === ep.id;
              return `
                <button class="episode-card ${selected ? 'selected' : ''}" data-select-episode="${esc(ep.id)}">
                  <div class="episode-thumb">
                    ${ep.thumbnailUrl ? `<img class="poster-img" src="${esc(ep.thumbnailUrl)}" alt="" loading="lazy" referrerpolicy="no-referrer" />` : `<div class="poster-fallback">E${ep.episode}</div>`}
                  </div>
                  <div class="row-body">
                    <div class="row-title">E${ep.episode} · ${esc(ep.title)}</div>
                    <div class="row-sub" style="display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;">${esc(ep.overview || ep.released || 'Tap to load streams')}</div>
                  </div>
                </button>
              `;
            })
            .join('')}
        </div>
      `
          : ''
      }

      <div class="section-head" style="margin-top:6px;">
        <h2 class="section-title">Stream Sources${state.selectedEpisode ? ` · S${state.selectedEpisode.season}E${state.selectedEpisode.episode}` : ''}</h2>
      </div>

      <div class="filter-bar">
        <button class="filter-btn ${state.streamCat === 'ALL' ? 'active' : ''}" data-stream-cat="ALL">All (${counts.ALL})</button>
        <button class="filter-btn ${state.streamCat === 'HTTPS_DIRECT' ? 'active' : ''}" data-stream-cat="HTTPS_DIRECT">Direct (${counts.HTTPS_DIRECT})</button>
        <button class="filter-btn ${state.streamCat === 'HLS_OR_DASH' ? 'active' : ''}" data-stream-cat="HLS_OR_DASH">HLS / DASH (${counts.HLS_OR_DASH})</button>
        <button class="filter-btn ${state.streamCat === 'P2P_MAGNET' ? 'active' : ''}" data-stream-cat="P2P_MAGNET">Torrent P2P (${counts.P2P_MAGNET})</button>
      </div>

      <div class="filter-bar">
        ${qualities.map((q) => `<button class="filter-btn ${state.streamQuality === q ? 'active' : ''}" data-stream-q="${esc(q)}">${q === 'All' ? 'Any Quality' : esc(q)}</button>`).join('')}
        ${addonNames.length > 2 ? addonNames.map((a) => `<button class="filter-btn ${state.streamAddonFilter === a ? 'active' : ''}" data-stream-addon="${esc(a)}">${a === 'All' ? 'All Addons' : esc(a)}</button>`).join('') : ''}
      </div>

      ${
        state.streamsLoading
          ? '<p class="page-sub" style="padding:24px 0;">Loading stream sources...</p>'
          : filteredStreams.length === 0
            ? '<div class="group-card" style="padding:20px;color:var(--muted);margin-top:10px;">No streams match the selected category/quality filter.</div>'
            : `
          ${renderGroup('Direct & Debrid Streams', 'Fast HTTPS · IP safe', filteredStreams.filter((s) => s.transport === 'HTTPS_DIRECT'))}
          ${renderGroup('Adaptive HLS / DASH', 'Auto bitrate', filteredStreams.filter((s) => s.transport === 'HLS_OR_DASH'))}
          ${renderGroup('Torrent / P2P Streams', 'Built-in sequential engine', filteredStreams.filter((s) => s.transport === 'P2P_MAGNET'))}
        `
      }
    </div>
  `;
}

function renderProfilesOverlay() {
  if (!state.showProfiles) return '';
  const activeId = activeProfile().id;
  return `
    <div class="profiles-overlay">
      <div style="max-width:760px;margin:0 auto;">
        <div style="display:flex;align-items:center;justify-content:space-between;gap:12px;">
          <span class="brand-wordmark" style="color:var(--primary);">LuminaStream</span>
          <div style="display:flex;gap:8px;">
            <button class="btn-tonal" id="toggleProfileManageBtn" style="min-height:38px;padding:8px 16px;">${state.profilesManageMode ? 'Done' : 'Manage'}</button>
            <button class="btn-outline" id="closeProfilesBtn" style="min-height:38px;padding:8px 14px;">Close</button>
          </div>
        </div>

        <div style="text-align:center;margin-top:28px;">
          <h1 class="page-heading">${state.profilesManageMode ? 'Manage Profiles' : "Who's Watching?"}</h1>
          <p class="page-sub">${state.profilesManageMode ? 'Select any profile to edit name, avatar, or 4-digit PIN lock' : 'Each profile keeps its own library, watch history & custom theme'}</p>
        </div>

        <div class="profiles-grid">
          ${state.store.profiles
            .map((p) => {
              const av = AVATAR_CATALOG.find((a) => a.id === p.avatarId) || AVATAR_CATALOG[0];
              return `
                <button class="profile-tile" data-select-profile="${esc(p.id)}">
                  <div class="avatar-badge ${p.id === activeId && !state.profilesManageMode ? 'selected' : ''}" style="width:88px;height:88px;font-size:38px;background:linear-gradient(135deg,${av.start},${av.end});">
                    ${av.glyph}
                    ${p.pin ? '<span class="avatar-lock">🔒</span>' : ''}
                  </div>
                  <div style="font-weight:600;font-size:15px;">${esc(p.name)}</div>
                  ${state.profilesManageMode ? '<div style="font-size:12px;color:var(--primary);">Edit</div>' : ''}
                </button>
              `;
            })
            .join('')}

          <button class="profile-tile" id="addNewProfileBtn">
            <div class="avatar-badge" style="width:88px;height:88px;font-size:34px;background:var(--surface-variant);color:var(--primary);">+</div>
            <div style="font-weight:600;font-size:15px;color:var(--muted);">Add Profile</div>
          </button>
        </div>
      </div>
    </div>
  `;
}

function renderModals() {
  let html = '';

  // Quick Actions Sheet
  if (state.quickMedia) {
    const m = state.quickMedia;
    const prof = activeProfile();
    const inLib = prof.library.some((i) => i.id === m.id);
    const isWatched = prof.watchHistory.some((h) => h.mediaId === m.id && h.watched);
    html += `
      <div class="modal-backdrop" id="modalBackdrop">
        <div class="modal-card">
          <div style="display:flex;justify-content:space-between;align-items:center;">
            <h3 style="font-family:var(--font-display);font-size:18px;">${esc(m.title)}</h3>
            <button class="icon-btn" id="closeModalBtn">✕</button>
          </div>
          <div class="group-card">
            <button class="drill-row" id="qaOpenBtn"><div class="row-body"><div class="row-title">Open Details &amp; Streams</div></div></button>
            <div class="group-divider"></div>
            <button class="drill-row" id="qaLibBtn"><div class="row-body"><div class="row-title">${inLib ? 'Remove from Library' : 'Add to Library'}</div></div></button>
            <div class="group-divider"></div>
            <button class="drill-row" id="qaWatchBtn"><div class="row-body"><div class="row-title">${isWatched ? 'Mark as Unwatched' : 'Mark as Watched'}</div></div></button>
            <div class="group-divider"></div>
            <button class="drill-row" id="qaSimilarBtn"><div class="row-body"><div class="row-title">Find Similar with AI</div></div></button>
          </div>
        </div>
      </div>
    `;
  }

  // Custom Magnet Modal on Detail Screen
  if (state.showCustomMagnetModal && state.selectedMedia) {
    html += `
      <div class="modal-backdrop" id="modalBackdrop">
        <div class="modal-card">
          <h3 style="font-family:var(--font-display);font-size:18px;">Stream Custom Magnet</h3>
          <p class="page-sub">Attach a magnet link or 40-char infoHash to ${esc(state.selectedMedia.title)}.</p>
          <div class="input-wrap">
            <input id="detailMagnetInput" class="text-input" placeholder="magnet:?xt=urn:btih:..." />
          </div>
          <div style="display:flex;justify-content:flex-end;gap:10px;">
            <button class="btn-outline" id="closeModalBtn">Cancel</button>
            <button class="btn-primary" id="confirmDetailMagnetBtn">Stream Now</button>
          </div>
        </div>
      </div>
    `;
  }

  // Create / Edit Profile Modal
  if (state.creatingProfile || state.editingProfile) {
    const existing = state.editingProfile;
    const catAvatars = AVATAR_CATALOG.filter((a) => a.category === state.editorAvatarCat);
    const chosen = AVATAR_CATALOG.find((a) => a.id === state.editorAvatarId) || AVATAR_CATALOG[0];
    html += `
      <div class="modal-backdrop" id="modalBackdrop">
        <div class="modal-card">
          <h3 style="font-family:var(--font-display);font-size:18px;">${existing ? 'Edit Profile' : 'Create Profile'}</h3>
          <div style="display:flex;align-items:center;gap:12px;">
            <div class="avatar-badge" style="width:56px;height:56px;font-size:26px;background:linear-gradient(135deg,${chosen.start},${chosen.end});">${chosen.glyph}</div>
            <div class="input-wrap" style="flex:1;">
              <input id="profNameInput" class="text-input" maxlength="20" placeholder="Profile Name" value="${esc(existing ? existing.name : '')}" />
            </div>
          </div>

          <div class="filter-bar">
            ${AVATAR_CATEGORIES.map(
              (c) => `<button class="filter-btn ${state.editorAvatarCat === c.id ? 'active' : ''}" data-av-cat="${c.id}">${c.label}</button>`
            ).join('')}
          </div>

          <div style="display:grid;grid-template-columns:repeat(3,1fr);gap:8px;">
            ${catAvatars
              .map(
                (a) => `
              <button class="profile-tile" data-pick-avatar="${a.id}" style="padding:8px;${state.editorAvatarId === a.id ? 'background:var(--surface-variant);' : ''}">
                <div class="avatar-badge ${state.editorAvatarId === a.id ? 'selected' : ''}" style="width:50px;height:50px;font-size:24px;background:linear-gradient(135deg,${a.start},${a.end});">${a.glyph}</div>
                <span style="font-size:11.5px;color:var(--muted);">${esc(a.label)}</span>
              </button>
            `
              )
              .join('')}
          </div>

          <div class="input-wrap">
            <input id="profPinInput" class="text-input" maxlength="4" inputmode="numeric" placeholder="${existing?.pin ? 'New 4-digit PIN (or leave blank)' : 'Optional 4-digit PIN lock'}" />
          </div>

          <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;">
            <div style="display:flex;gap:8px;">
              ${existing && state.store.profiles.length > 1 ? '<button class="btn-outline btn-danger" id="deleteProfBtn">Delete</button>' : ''}
              ${existing?.pin ? '<button class="btn-outline" id="clearProfPinBtn">Remove PIN</button>' : ''}
            </div>
            <div style="display:flex;gap:8px;">
              <button class="btn-outline" id="closeModalBtn">Cancel</button>
              <button class="btn-primary" id="saveProfBtn">Save</button>
            </div>
          </div>
        </div>
      </div>
    `;
  }

  // PIN Unlock Modal
  if (state.pinUnlockProfile) {
    const p = state.pinUnlockProfile;
    const av = AVATAR_CATALOG.find((a) => a.id === p.avatarId) || AVATAR_CATALOG[0];
    html += `
      <div class="modal-backdrop" id="modalBackdrop">
        <div class="modal-card" style="text-align:center;">
          <div class="avatar-badge" style="width:60px;height:60px;font-size:28px;margin:0 auto;background:linear-gradient(135deg,${av.start},${av.end});">${av.glyph}</div>
          <h3 style="font-family:var(--font-display);font-size:18px;">Unlock ${esc(p.name)}</h3>
          <div style="display:flex;justify-content:center;gap:12px;">
            ${[0, 1, 2, 3]
              .map(
                (i) => `<span style="width:14px;height:14px;border-radius:50%;background:${i < state.pinEntered.length ? 'var(--primary)' : 'var(--surface-elevated)'};display:inline-block;"></span>`
              )
              .join('')}
          </div>
          ${state.pinError ? `<div style="color:var(--danger);font-size:13px;">${esc(state.pinError)}</div>` : ''}
          <div class="pin-keypad">
            ${['1', '2', '3', '4', '5', '6', '7', '8', '9', '', '0', '⌫']
              .map((k) =>
                k === ''
                  ? '<div></div>'
                  : `<button class="pin-key" data-pin-key="${k}">${k}</button>`
              )
              .join('')}
          </div>
          <button class="btn-outline" id="closeModalBtn" style="align-self:center;">Cancel</button>
        </div>
      </div>
    `;
  }

  return html;
}

function render() {
  const root = document.getElementById('appRoot');
  if (!root) return;
  const prof = activeProfile();
  const ui = prof.settings.uiLayout;

  let mainHtml = '';
  if (state.tab === 'home') mainHtml = renderHomeScreen();
  else if (state.tab === 'ai_picks') mainHtml = renderAiPicksScreen();
  else if (state.tab === 'search') mainHtml = renderSearchScreen();
  else if (state.tab === 'library') mainHtml = renderLibraryScreen();
  else if (state.tab === 'addons') mainHtml = renderSourcesScreen();
  else if (state.tab === 'detail') mainHtml = renderDetailScreen();
  else {
    mainHtml =
      renderTopHeader(false) +
      renderSettingsScreen({
        routeStack: state.settingsStack,
        settings: prof.settings,
        activeProfile: prof,
        askProfileOnLaunch: state.store.askProfileOnLaunch,
      });
  }

  const showBottomBar = state.tab !== 'detail';

  root.innerHTML = `
    <div class="app-shell ${state.phoneMode ? 'phone-mode' : ''}">
      <div class="app-frame">
        <aside class="side-rail" aria-label="Main Navigation">
          <div class="rail-brand">
            <div class="brand-mark">L</div>
            <span class="brand-wordmark">LuminaStream</span>
          </div>
          <nav class="rail-nav">
            ${TABS.map(
              (t) => `
              <button class="rail-btn ${state.tab === t.id ? 'active' : ''}" data-nav="${t.id}">
                <span>${t.icon}</span>
                <span>${t.label}</span>
              </button>
            `
            ).join('')}
          </nav>
          <div class="rail-footer">
            <button class="rail-util-btn secondary" id="railPhoneToggleBtn">📱 Android Phone Frame</button>
            ${
              state.apkMeta.available
                ? `<a class="rail-util-btn primary" href="/download/LuminaStream-debug.apk" download>Download APK (${esc(state.apkMeta.sizeLabel)})</a>`
                : ''
            }
          </div>
        </aside>

        <main class="main-stage">
          <div class="phone-statusbar">
            <span>LuminaStream</span>
            <span>5G · ${prof.settings.requireVpnForP2p ? 'VPN' : 'HTTPS'}</span>
          </div>

          ${mainHtml}

          ${
            showBottomBar
              ? `
            <div class="bottom-nav-wrap" style="${ui.floatingGlassNavBar ? '' : 'left:0;right:0;bottom:0;padding:0;'}">
              <nav class="bottom-nav ${ui.floatingGlassNavBar ? '' : 'docked'}" aria-label="Mobile Navigation">
                ${TABS.map(
                  (t) => `
                  <button class="bottom-nav-btn ${state.tab === t.id ? 'active' : ''}" data-nav="${t.id}">
                    <span>${t.icon}</span>
                    ${state.tab === t.id || ui.alwaysShowNavLabels ? `<span>${t.label}</span>` : ''}
                  </button>
                `
                ).join('')}
              </nav>
            </div>
          `
              : ''
          }
        </main>

        ${renderProfilesOverlay()}
        ${renderModals()}
        <div id="playerRoot"></div>
        <div id="toastHost">${state.toastText ? `<div class="toast">${esc(state.toastText)}</div>` : ''}</div>
      </div>
    </div>
  `;

  bindEvents();
}

function bindEvents() {
  // Navigation tabs
  document.querySelectorAll('[data-nav]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.tab = btn.dataset.nav;
      render();
    });
  });

  // Phone frame toggle
  const togglePhone = () => {
    state.phoneMode = !state.phoneMode;
    render();
  };
  document.getElementById('railPhoneToggleBtn')?.addEventListener('click', togglePhone);
  document.getElementById('hdrTogglePhoneBtn')?.addEventListener('click', togglePhone);

  // Header actions
  document.getElementById('hdrMagnetBtn')?.addEventListener('click', () => {
    state.tab = 'addons';
    render();
  });
  document.getElementById('hdrRefreshBtn')?.addEventListener('click', () => {
    showToast('Refreshing live Cinemeta catalog...');
    fetchHomeCatalog();
  });
  document.getElementById('hdrProfileBtn')?.addEventListener('click', () => {
    state.showProfiles = true;
    state.profilesManageMode = false;
    render();
  });

  // Open media detail
  document.querySelectorAll('[data-open-media]').forEach((el) => {
    el.addEventListener('click', (e) => {
      if (e.target.closest('[data-quick-media]')) return;
      const item = mediaLookup.get(el.dataset.openMedia);
      if (item) openMediaDetail(item);
    });
  });

  document.querySelectorAll('[data-open-history]').forEach((el) => {
    el.addEventListener('click', () => {
      const id = el.dataset.openHistory;
      const cached = mediaLookup.get(id);
      if (cached) return openMediaDetail(cached);
      const h = activeProfile().watchHistory.find((x) => x.mediaId === id);
      if (h) {
        openMediaDetail({
          id: h.mediaId,
          title: h.title,
          type: h.type,
          posterUrl: h.posterUrl,
          backdropUrl: h.backdropUrl,
          imdbId: h.mediaId.startsWith('tt') ? h.mediaId : null,
        });
      }
    });
  });

  // Quick actions sheet trigger
  document.querySelectorAll('[data-quick-media]').forEach((btn) => {
    btn.addEventListener('click', (e) => {
      e.stopPropagation();
      const m = mediaLookup.get(btn.dataset.quickMedia);
      if (m) {
        state.quickMedia = m;
        render();
      }
    });
  });

  // Hero controls
  document.querySelectorAll('[data-hero-dot]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.heroIndex = Number(btn.dataset.heroDot);
      render();
    });
  });
  document.querySelectorAll('[data-toggle-lib]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const m = mediaLookup.get(btn.dataset.toggleLib);
      if (m) toggleLibrary(m);
    });
  });
  document.querySelectorAll('[data-home-filter]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.homeFilter = btn.dataset.homeFilter;
      render();
    });
  });

  // AI Picks
  document.getElementById('aiPromptForm')?.addEventListener('submit', (e) => {
    e.preventDefault();
    state.aiPrompt = document.getElementById('aiPromptInput')?.value.trim() || '';
    render();
  });
  document.getElementById('aiClearPromptBtn')?.addEventListener('click', () => {
    state.aiPrompt = '';
    render();
  });
  document.querySelectorAll('[data-ai-mood]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.aiMood = btn.dataset.aiMood;
      render();
    });
  });
  document.querySelectorAll('[data-ai-type]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.aiTypeFilter = btn.dataset.aiType;
      render();
    });
  });

  // Search
  const searchInput = document.getElementById('searchInput');
  if (searchInput) {
    searchInput.addEventListener('input', (e) => triggerSearch(e.target.value));
    if (state.tab === 'search' && state.searchQuery) {
      searchInput.focus();
      searchInput.setSelectionRange(searchInput.value.length, searchInput.value.length);
    }
  }
  document.getElementById('searchClearBtn')?.addEventListener('click', () => triggerSearch(''));
  document.querySelectorAll('[data-quick-search]').forEach((btn) => {
    btn.addEventListener('click', () => triggerSearch(btn.dataset.quickSearch));
  });
  document.querySelectorAll('[data-search-type]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.searchTypeFilter = btn.dataset.searchType;
      render();
    });
  });

  // Library
  document.querySelectorAll('[data-lib-tab]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.libraryTab = btn.dataset.libTab;
      render();
    });
  });
  document.querySelectorAll('[data-lib-type]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.libraryTypeFilter = btn.dataset.libType;
      render();
    });
  });

  // Detail screen
  document.getElementById('detailBackBtn')?.addEventListener('click', () => {
    state.tab = 'home';
    render();
  });
  document.getElementById('detailToggleLibBtn')?.addEventListener('click', () => {
    if (state.selectedMedia) toggleLibrary(state.selectedMedia);
  });
  document.getElementById('detailToggleWatchedBtn')?.addEventListener('click', () => {
    if (state.selectedMedia) toggleWatched(state.selectedMedia, state.selectedEpisode);
  });
  document.getElementById('detailCustomMagnetBtn')?.addEventListener('click', () => {
    state.showCustomMagnetModal = true;
    render();
  });
  document.querySelectorAll('[data-select-season]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.selectedSeason = Number(btn.dataset.selectSeason);
      const firstEp = state.selectedMedia?.episodes?.find((e) => e.season === state.selectedSeason);
      state.selectedEpisode = firstEp || null;
      render();
      if (state.selectedMedia) loadStreamsFor(state.selectedMedia, state.selectedEpisode);
    });
  });
  document.querySelectorAll('[data-select-episode]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const ep = state.selectedMedia?.episodes?.find((e) => e.id === btn.dataset.selectEpisode);
      if (ep) {
        state.selectedEpisode = ep;
        render();
        loadStreamsFor(state.selectedMedia, ep);
      }
    });
  });
  document.querySelectorAll('[data-stream-cat]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.streamCat = btn.dataset.streamCat;
      render();
    });
  });
  document.querySelectorAll('[data-stream-q]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.streamQuality = btn.dataset.streamQ;
      render();
    });
  });
  document.querySelectorAll('[data-stream-addon]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.streamAddonFilter = btn.dataset.streamAddon;
      render();
    });
  });
  document.querySelectorAll('[data-play-stream]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const stream = state.streams.find((s) => s.id === btn.dataset.playStream);
      if (stream && state.selectedMedia) {
        launchPlayback(state.selectedMedia, state.selectedEpisode, stream);
      }
    });
  });

  // Sources / Addons
  document.querySelectorAll('[data-addon-cat]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.addonFilter = btn.dataset.addonCat;
      render();
    });
  });
  document.querySelectorAll('[data-toggle-addon]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const id = btn.dataset.toggleAddon;
      state.store.addons = state.store.addons.map((a) => (a.id === id ? { ...a, enabled: !a.enabled } : a));
      saveStore(state.store);
      render();
    });
  });
  document.querySelectorAll('[data-remove-addon]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const id = btn.dataset.removeAddon;
      state.store.addons = state.store.addons.filter((a) => a.id !== id);
      saveStore(state.store);
      showToast('Addon removed');
      render();
    });
  });
  document.getElementById('installAddonForm')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const raw = document.getElementById('addonUrlInput')?.value.trim() || '';
    if (!raw) return;
    state.addonInstallUrl = raw;
    state.addonInstalling = true;
    render();
    try {
      const res = await fetch('/api/addon/manifest', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ url: raw }),
      });
      const data = await res.json();
      if (!res.ok || !data.addon) {
        showToast(data.error || 'Failed to install addon');
      } else {
        const rest = state.store.addons.filter((a) => a.id !== data.addon.id);
        state.store.addons = [...rest, data.addon];
        saveStore(state.store);
        state.addonInstallUrl = '';
        showToast(`Installed ${data.addon.name}`);
      }
    } catch {
      showToast('Could not reach addon manifest URL.');
    }
    state.addonInstalling = false;
    render();
  });
  document.getElementById('streamMagnetNowBtn')?.addEventListener('click', () => {
    const uri = document.getElementById('magnetUriInput')?.value || '';
    const title = document.getElementById('magnetTitleInput')?.value.trim() || '';
    launchDirectMagnet(uri, title);
  });
  document.getElementById('saveMagnetBtn')?.addEventListener('click', () => {
    const uri = (document.getElementById('magnetUriInput')?.value || '').trim();
    const title = (document.getElementById('magnetTitleInput')?.value || '').trim() || 'Saved Magnet';
    if (!uri) return showToast('Paste a magnet URI or infoHash first.');
    updateActiveProfile((p) => ({
      ...p,
      savedMagnets: [{ id: `sm_${Date.now()}`, title, magnetUri: uri }, ...(p.savedMagnets || [])],
    }));
    showToast(`Saved "${title}"`);
    render();
  });
  document.querySelectorAll('[data-play-saved-magnet]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const m = (activeProfile().savedMagnets || []).find((x) => x.id === btn.dataset.playSavedMagnet);
      if (m) launchDirectMagnet(m.magnetUri, m.title);
    });
  });
  document.querySelectorAll('[data-del-saved-magnet]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const id = btn.dataset.delSavedMagnet;
      updateActiveProfile((p) => ({
        ...p,
        savedMagnets: (p.savedMagnets || []).filter((x) => x.id !== id),
      }));
      render();
    });
  });

  // Settings navigation & live controls
  document.getElementById('settingsBackBtn')?.addEventListener('click', () => {
    if (state.settingsStack.length > 1) {
      state.settingsStack.pop();
      render();
    }
  });
  document.querySelectorAll('[data-push-settings]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.settingsStack.push(btn.dataset.pushSettings);
      render();
    });
  });
  const openProfs = () => {
    state.showProfiles = true;
    state.profilesManageMode = false;
    render();
  };
  document.getElementById('settingsOpenProfilesBtn')?.addEventListener('click', openProfs);
  document.getElementById('settingsOpenProfilesBtn2')?.addEventListener('click', openProfs);

  document.querySelectorAll('[data-toggle]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const k = btn.dataset.toggle;
      if (k === 'askProfileOnLaunch') {
        state.store.askProfileOnLaunch = !state.store.askProfileOnLaunch;
        saveStore(state.store);
        render();
        return;
      }
      updateSettings((s) => {
        if (k === 'subtitlesEnabledByDefault') return { ...s, subtitleStyle: { ...s.subtitleStyle, enabledByDefault: !s.subtitleStyle.enabledByDefault } };
        if (k === 'autoCleanCacheOnExit') return { ...s, torrentSettings: { ...s.torrentSettings, autoCleanCacheOnExit: !s.torrentSettings.autoCleanCacheOnExit } };
        if (k in s.uiLayout) return { ...s, uiLayout: { ...s.uiLayout, [k]: !s.uiLayout[k] } };
        return { ...s, [k]: !s[k] };
      });
    });
  });

  document.querySelectorAll('[data-choice-key]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const k = btn.dataset.choiceKey;
      const v = btn.dataset.choiceVal;
      updateSettings((s) => {
        if (['heroStyle', 'posterCardStyle', 'animationStyle'].includes(k)) {
          return { ...s, uiLayout: { ...s.uiLayout, [k]: v } };
        }
        if (k === 'defaultPlaybackSpeed') return { ...s, defaultPlaybackSpeed: Number(v) };
        if (k === 'doubleTapSeekSeconds') return { ...s, doubleTapSeekSeconds: Number(v) };
        if (k === 'preferredSubLang') return { ...s, subtitleStyle: { ...s.subtitleStyle, preferredLanguage: v } };
        if (k === 'subTextColor') return { ...s, subtitleStyle: { ...s.subtitleStyle, textColor: v } };
        if (k === 'subEdgeStyle') return { ...s, subtitleStyle: { ...s.subtitleStyle, edgeStyle: v } };
        if (k === 'preferredAiMood') {
          state.aiMood = v;
          return { ...s, preferredAiMood: v };
        }
        return { ...s, [k]: v };
      });
    });
  });

  document.querySelectorAll('[data-slider]').forEach((input) => {
    input.addEventListener('input', () => {
      const k = input.dataset.slider;
      const val = Number(input.value);
      updateSettings((s) => {
        if (k === 'posterCornerRadiusDp') return { ...s, uiLayout: { ...s.uiLayout, posterCornerRadiusDp: val } };
        if (k === 'audioBoostPercent') return { ...s, audioBoostPercent: val };
        if (k === 'maxConnections') return { ...s, torrentSettings: { ...s.torrentSettings, maxConnections: val } };
        if (k === 'maxUploadKbps') return { ...s, torrentSettings: { ...s.torrentSettings, maxUploadKbps: val } };
        if (k === 'subFontSize') return { ...s, subtitleStyle: { ...s.subtitleStyle, fontSizeSp: val } };
        if (k === 'subBgOpacity') return { ...s, subtitleStyle: { ...s.subtitleStyle, backgroundOpacity: val / 100 } };
        return s;
      });
    });
  });

  document.querySelectorAll('[data-action]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const a = btn.dataset.action;
      if (a === 'clearVideoCache') showToast('Video playback cache cleared');
      if (a === 'clearTorrentCache') showToast('Torrent sequential cache cleared');
      if (a === 'clearImageCache') showToast('Poster image cache cleared');
    });
  });

  document.getElementById('saveKeysBtn')?.addEventListener('click', () => {
    const tmdb = document.getElementById('tmdbKeyInput')?.value.trim() || '';
    updateSettings((s) => ({ ...s, tmdbApiKey: tmdb }));
    showToast('Catalog preferences saved');
  });

  document.getElementById('exportProfileBtn')?.addEventListener('click', () => {
    const jsonStr = JSON.stringify(state.store, null, 2);
    navigator.clipboard?.writeText(jsonStr).catch(() => {});
    const blob = new Blob([jsonStr], { type: 'application/json' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = 'luminastream-backup.json';
    a.click();
    showToast('Exported backup JSON & copied to clipboard');
  });

  document.getElementById('importProfileToggleBtn')?.addEventListener('click', () => {
    const box = document.getElementById('importBox');
    if (box) box.style.display = box.style.display === 'none' ? 'flex' : 'none';
  });

  document.getElementById('confirmImportBtn')?.addEventListener('click', () => {
    try {
      const raw = document.getElementById('importJsonArea')?.value || '';
      const parsed = JSON.parse(raw);
      if (!parsed || !Array.isArray(parsed.profiles) || parsed.profiles.length === 0) {
        throw new Error('Invalid profile backup');
      }
      state.store = parsed;
      saveStore(state.store);
      applyTheme();
      showToast('Backup restored successfully');
      render();
    } catch {
      showToast('Invalid LuminaStream backup JSON');
    }
  });

  // Profiles overlay
  document.getElementById('closeProfilesBtn')?.addEventListener('click', () => {
    state.showProfiles = false;
    render();
  });
  document.getElementById('toggleProfileManageBtn')?.addEventListener('click', () => {
    state.profilesManageMode = !state.profilesManageMode;
    render();
  });
  document.getElementById('addNewProfileBtn')?.addEventListener('click', () => {
    state.creatingProfile = true;
    state.editingProfile = null;
    state.editorAvatarCat = 'MOVIES';
    state.editorAvatarId = 'mov_bat';
    render();
  });
  document.querySelectorAll('[data-select-profile]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const target = state.store.profiles.find((p) => p.id === btn.dataset.selectProfile);
      if (!target) return;
      if (state.profilesManageMode) {
        state.editingProfile = target;
        state.creatingProfile = false;
        const av = AVATAR_CATALOG.find((a) => a.id === target.avatarId);
        state.editorAvatarCat = av?.category || 'MOVIES';
        state.editorAvatarId = target.avatarId;
        render();
      } else if (target.pin) {
        state.pinUnlockProfile = target;
        state.pinEntered = '';
        state.pinError = '';
        render();
      } else {
        state.store.activeProfileId = target.id;
        saveStore(state.store);
        applyTheme();
        state.showProfiles = false;
        showToast(`Switched to ${target.name}`);
        render();
      }
    });
  });

  // Modals
  const closeModals = () => {
    state.quickMedia = null;
    state.showCustomMagnetModal = false;
    state.creatingProfile = false;
    state.editingProfile = null;
    state.pinUnlockProfile = null;
    render();
  };
  document.getElementById('closeModalBtn')?.addEventListener('click', closeModals);
  document.getElementById('modalBackdrop')?.addEventListener('click', (e) => {
    if (e.target.id === 'modalBackdrop') closeModals();
  });

  // Quick actions handlers
  document.getElementById('qaOpenBtn')?.addEventListener('click', () => {
    const m = state.quickMedia;
    state.quickMedia = null;
    if (m) openMediaDetail(m);
  });
  document.getElementById('qaLibBtn')?.addEventListener('click', () => {
    const m = state.quickMedia;
    state.quickMedia = null;
    if (m) toggleLibrary(m);
  });
  document.getElementById('qaWatchBtn')?.addEventListener('click', () => {
    const m = state.quickMedia;
    state.quickMedia = null;
    if (m) toggleWatched(m);
  });
  document.getElementById('qaSimilarBtn')?.addEventListener('click', () => {
    const m = state.quickMedia;
    state.quickMedia = null;
    if (m) {
      state.aiPrompt = `Similar to ${m.title}`;
      state.tab = 'ai_picks';
      render();
    }
  });

  // Custom magnet modal confirm
  document.getElementById('confirmDetailMagnetBtn')?.addEventListener('click', () => {
    const uri = document.getElementById('detailMagnetInput')?.value || '';
    if (launchDirectMagnet(uri, state.selectedMedia?.title, state.selectedMedia, state.selectedEpisode)) {
      state.showCustomMagnetModal = false;
    }
  });

  // Profile editor modal
  document.querySelectorAll('[data-av-cat]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.editorAvatarCat = btn.dataset.avCat;
      render();
    });
  });
  document.querySelectorAll('[data-pick-avatar]').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.editorAvatarId = btn.dataset.pickAvatar;
      render();
    });
  });
  document.getElementById('saveProfBtn')?.addEventListener('click', () => {
    const name = (document.getElementById('profNameInput')?.value || '').trim() || 'Profile';
    const rawPin = (document.getElementById('profPinInput')?.value || '').replace(/\D/g, '').slice(0, 4);
    if (rawPin && rawPin.length !== 4) return showToast('PIN must be 4 digits.');

    if (state.editingProfile) {
      const id = state.editingProfile.id;
      state.store.profiles = state.store.profiles.map((p) =>
        p.id === id ? { ...p, name, avatarId: state.editorAvatarId, pin: rawPin || p.pin } : p
      );
      showToast(`Updated ${name}`);
    } else {
      const created = {
        ...createDefaultStore().profiles[0],
        id: `prof_${Date.now()}`,
        name,
        avatarId: state.editorAvatarId,
        pin: rawPin || null,
        library: [],
        watchHistory: [],
        savedMagnets: [],
      };
      state.store.profiles.push(created);
      showToast(`Created profile "${name}"`);
    }
    saveStore(state.store);
    closeModals();
  });
  document.getElementById('clearProfPinBtn')?.addEventListener('click', () => {
    if (!state.editingProfile) return;
    const id = state.editingProfile.id;
    state.store.profiles = state.store.profiles.map((p) => (p.id === id ? { ...p, pin: null } : p));
    saveStore(state.store);
    showToast('Profile PIN removed');
    closeModals();
  });
  document.getElementById('deleteProfBtn')?.addEventListener('click', () => {
    if (!state.editingProfile || state.store.profiles.length <= 1) return;
    const id = state.editingProfile.id;
    state.store.profiles = state.store.profiles.filter((p) => p.id !== id);
    if (state.store.activeProfileId === id) state.store.activeProfileId = state.store.profiles[0].id;
    saveStore(state.store);
    applyTheme();
    showToast('Profile deleted');
    closeModals();
  });

  // PIN keypad
  document.querySelectorAll('[data-pin-key]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const k = btn.dataset.pinKey;
      if (k === '⌫') {
        state.pinEntered = state.pinEntered.slice(0, -1);
        state.pinError = '';
        render();
        return;
      }
      if (state.pinEntered.length >= 4) return;
      state.pinEntered += k;
      if (state.pinEntered.length === 4) {
        if (state.pinEntered === state.pinUnlockProfile?.pin) {
          state.store.activeProfileId = state.pinUnlockProfile.id;
          saveStore(state.store);
          applyTheme();
          const unlockedName = state.pinUnlockProfile.name;
          state.pinUnlockProfile = null;
          state.showProfiles = false;
          showToast(`Unlocked ${unlockedName}`);
          render();
          return;
        }
        state.pinError = 'Incorrect PIN. Try again.';
        state.pinEntered = '';
      }
      render();
    });
  });
}

// Boot
applyTheme();
if (state.store.askProfileOnLaunch) state.showProfiles = true;
render();
fetchHomeCatalog();
fetch('/api/apk-status')
  .then((r) => r.json())
  .then((meta) => {
    state.apkMeta = meta;
    render();
  })
  .catch(() => {});
