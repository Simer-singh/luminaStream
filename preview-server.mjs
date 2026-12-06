import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.DEFAULT_APP_PORT || 3000);
const HOST = '0.0.0.0';

const PREVIEW_DIR = path.join(__dirname, 'preview');
const APK_PATH = path.join(__dirname, 'app', 'build', 'outputs', 'apk', 'debug', 'app-debug.apk');

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
};

const OPEN_CINEMA = [
  {
    id: 'open_big_buck_bunny',
    title: 'Big Buck Bunny',
    type: 'movie',
    posterUrl: 'https://upload.wikimedia.org/wikipedia/commons/c/c5/Big_buck_bunny_poster_big.jpg',
    backdropUrl: 'https://peach.blender.org/wp-content/uploads/title_anouncement.jpg?x11217',
    overview: 'A giant, gentle rabbit deals with three mischievous rodents in this open-source animated short film by the Blender Institute.',
    year: '2008',
    rating: 8.1,
    genres: ['Animation', 'Comedy', 'Open Cinema'],
    runtime: '10 min',
    streams: [
      {
        id: 'open_bbb_1080',
        addonName: 'Open Cinema',
        title: 'Big Buck Bunny · Direct HTTPS MP4 (Fast Start)',
        qualityTag: '1080p',
        url: 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4',
        transport: 'HTTPS_DIRECT',
        videoTags: ['H.264'],
        audioTags: ['AAC', '2.0'],
        fileSizeLabel: '158 MB',
        isCachedDebrid: true,
        seeders: null,
      },
      {
        id: 'open_bbb_hls',
        addonName: 'Open Cinema',
        title: 'Big Buck Bunny · Adaptive Stream Fallback',
        qualityTag: '720p',
        url: 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4',
        transport: 'HLS_OR_DASH',
        videoTags: ['H.264'],
        audioTags: ['AAC'],
        fileSizeLabel: '84 MB',
        isCachedDebrid: false,
        seeders: null,
      },
    ],
  },
  {
    id: 'open_sintel',
    title: 'Sintel',
    type: 'movie',
    posterUrl: 'https://upload.wikimedia.org/wikipedia/commons/8/8f/Sintel_poster.jpg',
    backdropUrl: 'https://durian.blender.org/wp-content/uploads/2010/06/05.8b_comp_000272.jpg',
    overview: 'A lonely young woman searches for a baby dragon she befriended in this critically acclaimed Blender Open Movie.',
    year: '2010',
    rating: 8.4,
    genres: ['Animation', 'Fantasy', 'Open Cinema'],
    runtime: '15 min',
    streams: [
      {
        id: 'open_sintel_1080',
        addonName: 'Open Cinema',
        title: 'Sintel · Direct HTTPS MP4 (Fast Start)',
        qualityTag: '1080p',
        url: 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4',
        transport: 'HTTPS_DIRECT',
        videoTags: ['H.264'],
        audioTags: ['AAC', '5.1'],
        fileSizeLabel: '190 MB',
        isCachedDebrid: true,
        seeders: null,
      },
    ],
  },
  {
    id: 'open_tears_of_steel',
    title: 'Tears of Steel',
    type: 'movie',
    posterUrl: 'https://upload.wikimedia.org/wikipedia/commons/7/70/Tears_of_Steel_poster.jpg',
    backdropUrl: 'https://mango.blender.org/wp-content/uploads/2012/09/02_thom_celia_bridge.jpg',
    overview: 'In an apocalyptic Amsterdam, a group of warriors and scientists gather to stage a crucial event from the past.',
    year: '2012',
    rating: 7.6,
    genres: ['Sci-Fi', 'Action', 'Open Cinema'],
    runtime: '12 min',
    streams: [
      {
        id: 'open_tos_1080',
        addonName: 'Open Cinema',
        title: 'Tears of Steel · Direct HTTPS MP4 (Fast Start)',
        qualityTag: '1080p',
        url: 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4',
        transport: 'HTTPS_DIRECT',
        videoTags: ['H.264'],
        audioTags: ['AAC', '5.1'],
        fileSizeLabel: '185 MB',
        isCachedDebrid: true,
        seeders: null,
      },
    ],
  },
];

// Simple TTL cache to keep Cinemeta browsing snappy
const cache = new Map();
function getCached(key, ttlMs = 10 * 60 * 1000) {
  const entry = cache.get(key);
  if (!entry) return null;
  if (Date.now() - entry.ts > ttlMs) {
    cache.delete(key);
    return null;
  }
  return entry.data;
}
function setCached(key, data) {
  cache.set(key, { ts: Date.now(), data });
  if (cache.size > 160) {
    const firstKey = cache.keys().next().value;
    cache.delete(firstKey);
  }
}

async function fetchJson(url, timeoutMs = 6000) {
  const res = await fetch(url, {
    headers: { 'User-Agent': 'LuminaStream/1.0 (Android)' },
    signal: AbortSignal.timeout(timeoutMs),
  });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.json();
}

function normalizeImageUrl(raw, imdbId, isBackdrop = false) {
  const trimmed = (raw || '').trim();
  if (trimmed) {
    if (trimmed.startsWith('//')) return `https:${trimmed}`;
    return trimmed.replace(/^http:\/\/(image\.tmdb\.org|images\.metahub\.space)/, 'https://$1');
  }
  if (imdbId && imdbId.startsWith('tt')) {
    return isBackdrop
      ? `https://images.metahub.space/background/medium/${imdbId}/img`
      : `https://images.metahub.space/poster/medium/${imdbId}/img`;
  }
  return '';
}

function parseMeta(obj, fallbackType = 'movie') {
  if (!obj || !obj.id || !obj.name) return null;
  const type = ['series', 'tv', 'show'].includes((obj.type || fallbackType).toLowerCase()) ? 'series' : 'movie';
  const imdbId = obj.id.startsWith('tt') ? obj.id : (obj.imdb_id && obj.imdb_id.startsWith('tt') ? obj.imdb_id : null);
  const posterUrl = normalizeImageUrl(obj.poster, imdbId, false);
  const backdropUrl = normalizeImageUrl(obj.background, imdbId, true) || posterUrl;
  const rating = Number.parseFloat(obj.imdbRating) || 0;
  const episodes = Array.isArray(obj.videos)
    ? obj.videos
        .filter((v) => v && v.id)
        .map((v) => ({
          id: v.id,
          season: Number(v.season) || 1,
          episode: Number(v.episode) || 1,
          title: v.title || v.name || `Episode ${v.episode || 1}`,
          overview: v.overview || '',
          thumbnailUrl: v.thumbnail || '',
          released: (v.released || '').slice(0, 10),
        }))
        .sort((a, b) => a.season - b.season || a.episode - b.episode)
    : [];

  return {
    id: obj.id,
    title: obj.name,
    type,
    posterUrl,
    backdropUrl,
    overview: obj.description || '',
    year: String(obj.releaseInfo || obj.year || ''),
    rating,
    genres: Array.isArray(obj.genres) ? obj.genres : [],
    runtime: obj.runtime || '',
    imdbId,
    episodes,
  };
}

function parseStremioStream(obj, addonName, addonId, index) {
  const directUrl = obj.url || null;
  const infoHash = obj.infoHash || null;
  if (!directUrl && !infoHash) return null;

  const name = obj.name || '';
  const title = (obj.title || obj.description || name || `Stream #${index + 1}`).replace(/\n/g, ' · ').trim();
  const combined = `${name} ${title}`;

  let transport = 'P2P_MAGNET';
  if (directUrl) {
    transport = /\.(m3u8|mpd)(\?|$)/i.test(directUrl) ? 'HLS_OR_DASH' : 'HTTPS_DIRECT';
  }

  let qualityTag = 'HD';
  if (/2160|4k|uhd/i.test(combined)) qualityTag = '4K';
  else if (/1080/i.test(combined)) qualityTag = '1080p';
  else if (/720/i.test(combined)) qualityTag = '720p';
  else if (/480|360|cam/i.test(combined)) qualityTag = 'SD';

  const videoTags = [];
  if (/remux/i.test(combined)) videoTags.push('REMUX');
  if (/dolby vision|\bDV\b/i.test(combined)) videoTags.push('DV');
  if (/hdr10\+/i.test(combined)) videoTags.push('HDR10+');
  else if (/hdr/i.test(combined)) videoTags.push('HDR');
  if (/hevc|x265|h\.?265/i.test(combined)) videoTags.push('HEVC');
  else if (/av1/i.test(combined)) videoTags.push('AV1');
  else if (/x264|h\.?264/i.test(combined)) videoTags.push('H.264');

  const audioTags = [];
  if (/atmos/i.test(combined)) audioTags.push('Atmos');
  if (/truehd/i.test(combined)) audioTags.push('TrueHD');
  if (/ddp|dd\+|eac3/i.test(combined)) audioTags.push('DD+');
  else if (/ac3|dd5/i.test(combined)) audioTags.push('AC3');
  if (/dts/i.test(combined)) audioTags.push('DTS');
  if (/7\.1/.test(combined)) audioTags.push('7.1');
  else if (/5\.1/.test(combined)) audioTags.push('5.1');
  else if (/aac/i.test(combined)) audioTags.push('AAC');

  const isCachedDebrid =
    transport !== 'P2P_MAGNET' &&
    /\[(RD|AD|PM|TB|DL)\+\]|⚡|cached|debrid/i.test(combined);

  const seedMatch = combined.match(/(?:👤|seed(?:er)?s?[:\s]*|S:)\s*(\d+)/i);
  const seeders = seedMatch ? Number.parseInt(seedMatch[1], 10) : null;

  const sizeMatch = combined.match(/(\d+(?:\.\d+)?\s*(?:GB|MB|GiB|MiB))/i);
  let fileSizeLabel = sizeMatch ? sizeMatch[1] : '';
  const hintBytes = obj.behaviorHints?.videoSize;
  if (!fileSizeLabel && Number(hintBytes) > 0) {
    const mb = Number(hintBytes) / (1024 * 1024);
    fileSizeLabel = mb >= 1024 ? `${(mb / 1024).toFixed(2)} GB` : `${Math.round(mb)} MB`;
  }

  return {
    id: `${addonId}_${index}_${directUrl || infoHash}`,
    addonName,
    title,
    qualityTag,
    url: directUrl,
    infoHash,
    magnetUri: infoHash ? `magnet:?xt=urn:btih:${infoHash}&dn=${encodeURIComponent(title)}` : null,
    fileIdx: obj.fileIdx ?? null,
    transport,
    sizeOrMeta: name.replace(/\n/g, ' ').trim(),
    audioTags,
    videoTags,
    seeders,
    isCachedDebrid,
    fileSizeLabel,
  };
}

function normalizeManifestUrl(raw) {
  let trimmed = (raw || '').trim();
  if (trimmed.startsWith('stremio://')) trimmed = `https://${trimmed.slice('stremio://'.length)}`;
  if (!/^https?:\/\//i.test(trimmed) && !trimmed.startsWith('local://')) trimmed = `https://${trimmed}`;
  if (!trimmed.endsWith('manifest.json') && !trimmed.startsWith('local://')) {
    trimmed = `${trimmed.replace(/\/+$/, '')}/manifest.json`;
  }
  return trimmed;
}

function getApkMeta() {
  try {
    const stat = fs.statSync(APK_PATH);
    return {
      available: true,
      sizeBytes: stat.size,
      sizeLabel: `${(stat.size / (1024 * 1024)).toFixed(1)} MB`,
      updatedAt: stat.mtime.toISOString(),
    };
  } catch {
    return { available: false, sizeBytes: 0, sizeLabel: 'Not built', updatedAt: null };
  }
}

function sendJson(res, status, data) {
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
  });
  res.end(JSON.stringify(data));
}

function readBody(req, limitBytes = 64 * 1024) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on('data', (chunk) => {
      total += chunk.length;
      if (total > limitBytes) {
        reject(new Error('Body too large'));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')));
    req.on('error', reject);
  });
}

async function handleApi(req, res, url) {
  // APK status
  if (url.pathname === '/api/apk-status') {
    return sendJson(res, 200, getApkMeta());
  }

  // Home catalog (live Cinemeta + Open Cinema)
  if (url.pathname === '/api/home') {
    const cached = getCached('home', 10 * 60 * 1000);
    if (cached) return sendJson(res, 200, cached);

    const [moviesRes, seriesRes] = await Promise.allSettled([
      fetchJson('https://v3-cinemeta.strem.io/catalog/movie/top.json'),
      fetchJson('https://v3-cinemeta.strem.io/catalog/series/top.json'),
    ]);

    const trendingMovies =
      moviesRes.status === 'fulfilled' && Array.isArray(moviesRes.value?.metas)
        ? moviesRes.value.metas.slice(0, 24).map((m) => parseMeta(m, 'movie')).filter(Boolean)
        : [];
    const trendingSeries =
      seriesRes.status === 'fulfilled' && Array.isArray(seriesRes.value?.metas)
        ? seriesRes.value.metas.slice(0, 24).map((m) => parseMeta(m, 'series')).filter(Boolean)
        : [];

    const openCinema = OPEN_CINEMA.map(({ streams, ...item }) => item);
    const featured = [
      ...trendingMovies.slice(0, 4),
      ...trendingSeries.slice(0, 2),
      ...openCinema.slice(0, 2),
    ];

    const payload = {
      live: trendingMovies.length > 0 || trendingSeries.length > 0,
      featured,
      trendingMovies,
      trendingSeries,
      openCinema,
    };
    setCached('home', payload);
    return sendJson(res, 200, payload);
  }

  // Search
  if (url.pathname === '/api/search') {
    const q = (url.searchParams.get('q') || '').trim();
    if (!q) return sendJson(res, 200, { results: [] });

    const cacheKey = `search:${q.toLowerCase()}`;
    const cached = getCached(cacheKey, 5 * 60 * 1000);
    if (cached) return sendJson(res, 200, cached);

    const encoded = encodeURIComponent(q);
    const [mRes, sRes] = await Promise.allSettled([
      fetchJson(`https://v3-cinemeta.strem.io/catalog/movie/top/search=${encoded}.json`),
      fetchJson(`https://v3-cinemeta.strem.io/catalog/series/top/search=${encoded}.json`),
    ]);

    const openHits = OPEN_CINEMA.filter((i) => i.title.toLowerCase().includes(q.toLowerCase())).map(
      ({ streams, ...item }) => item
    );
    const movies =
      mRes.status === 'fulfilled' && Array.isArray(mRes.value?.metas)
        ? mRes.value.metas.slice(0, 18).map((m) => parseMeta(m, 'movie')).filter(Boolean)
        : [];
    const series =
      sRes.status === 'fulfilled' && Array.isArray(sRes.value?.metas)
        ? sRes.value.metas.slice(0, 18).map((m) => parseMeta(m, 'series')).filter(Boolean)
        : [];

    const seen = new Set();
    const results = [];
    for (const item of [...openHits, ...movies, ...series]) {
      const k = `${item.type}_${item.id}`;
      if (!seen.has(k)) {
        seen.add(k);
        results.push(item);
      }
    }
    const payload = { results };
    setCached(cacheKey, payload);
    return sendJson(res, 200, payload);
  }

  // Metadata + episodes
  const metaMatch = url.pathname.match(/^\/api\/meta\/(movie|series)\/(.+)$/);
  if (metaMatch) {
    const [, type, rawId] = metaMatch;
    const id = decodeURIComponent(rawId);
    const openFound = OPEN_CINEMA.find((i) => i.id === id);
    if (openFound) {
      const { streams, ...item } = openFound;
      return sendJson(res, 200, { meta: item });
    }

    const cacheKey = `meta:${type}:${id}`;
    const cached = getCached(cacheKey, 15 * 60 * 1000);
    if (cached) return sendJson(res, 200, cached);

    try {
      const data = await fetchJson(`https://v3-cinemeta.strem.io/meta/${type}/${encodeURIComponent(id)}.json`);
      const parsed = parseMeta(data.meta, type);
      const payload = { meta: parsed };
      if (parsed) setCached(cacheKey, payload);
      return sendJson(res, 200, payload);
    } catch {
      return sendJson(res, 200, { meta: null });
    }
  }

  // Streams from installed addons + Open Cinema
  const streamMatch = url.pathname.match(/^\/api\/streams\/(movie|series)\/(.+)$/);
  if (streamMatch) {
    const [, type, rawId] = streamMatch;
    const stremioId = decodeURIComponent(rawId);
    const openFound = OPEN_CINEMA.find((i) => i.id === stremioId);
    if (openFound) {
      return sendJson(res, 200, { streams: openFound.streams, fromLiveAddons: true });
    }

    let addonList = [];
    const rawAddons = url.searchParams.get('addons');
    if (rawAddons) {
      try {
        const parsed = JSON.parse(rawAddons);
        if (Array.isArray(parsed)) addonList = parsed.slice(0, 6);
      } catch {
        addonList = [];
      }
    }

    const externalStreamAddons = addonList.filter(
      (a) =>
        a &&
        a.enabled !== false &&
        typeof a.manifestUrl === 'string' &&
        /^https?:\/\//i.test(a.manifestUrl) &&
        Array.isArray(a.resources) &&
        a.resources.includes('stream')
    );

    const results = [];
    await Promise.allSettled(
      externalStreamAddons.map(async (addon) => {
        try {
          const base = addon.manifestUrl.replace(/\/manifest\.json$/, '').replace(/\/+$/, '');
          const data = await fetchJson(`${base}/stream/${type}/${encodeURIComponent(stremioId)}.json`, 5500);
          if (Array.isArray(data?.streams)) {
            data.streams.slice(0, 25).forEach((s, idx) => {
              const parsed = parseStremioStream(s, addon.name || 'Addon', addon.id || 'addon', idx);
              if (parsed) results.push(parsed);
            });
          }
        } catch {
          // Ignore unreachable individual addon
        }
      })
    );

    return sendJson(res, 200, {
      streams: results,
      fromLiveAddons: externalStreamAddons.length > 0,
    });
  }

  // Subtitles via OpenSubtitles v3
  const subMatch = url.pathname.match(/^\/api\/subtitles\/(movie|series)\/(.+)$/);
  if (subMatch) {
    const [, type, rawId] = subMatch;
    const stremioId = decodeURIComponent(rawId);
    try {
      const data = await fetchJson(
        `https://opensubtitles-v3.strem.io/subtitles/${type}/${encodeURIComponent(stremioId)}.json`,
        5500
      );
      const subtitles = Array.isArray(data?.subtitles)
        ? data.subtitles.slice(0, 24).map((s, idx) => ({
            id: s.id || `sub_${idx}`,
            url: s.url || '',
            lang: (s.lang || 'eng').toUpperCase(),
            label: `${(s.lang || 'ENG').toUpperCase()} · OpenSubtitles #${idx + 1}`,
            addonName: 'OpenSubtitles v3',
          }))
        : [];
      return sendJson(res, 200, { subtitles });
    } catch {
      return sendJson(res, 200, { subtitles: [] });
    }
  }

  // Install Stremio addon manifest validator
  if (url.pathname === '/api/addon/manifest' && req.method === 'POST') {
    try {
      const rawBody = await readBody(req);
      const { url: rawUrl } = JSON.parse(rawBody || '{}');
      if (!rawUrl || typeof rawUrl !== 'string') {
        return sendJson(res, 400, { error: 'Manifest URL is required.' });
      }
      const normalized = normalizeManifestUrl(rawUrl);
      if (!/^https?:\/\//i.test(normalized)) {
        return sendJson(res, 400, { error: 'Only http/https Stremio manifest URLs are supported.' });
      }
      const manifest = await fetchJson(normalized, 6500);
      const resources = Array.isArray(manifest.resources)
        ? manifest.resources
            .map((r) => (typeof r === 'string' ? r : r?.name))
            .filter(Boolean)
        : ['stream'];
      const addon = {
        id: manifest.id || normalized,
        name: manifest.name || 'Custom Addon',
        manifestUrl: normalized,
        description: manifest.description || '',
        version: manifest.version || '1.0.0',
        types: Array.isArray(manifest.types) && manifest.types.length ? manifest.types : ['movie', 'series'],
        resources: resources.length ? resources : ['stream'],
        enabled: true,
        isBuiltIn: false,
      };
      return sendJson(res, 200, { addon });
    } catch (err) {
      return sendJson(res, 400, { error: `Could not load manifest: ${err.message}` });
    }
  }

  return sendJson(res, 404, { error: 'Not found' });
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);

  if (url.pathname === '/health') {
    return sendJson(res, 200, { status: 'ok' });
  }

  if (url.pathname.startsWith('/api/')) {
    try {
      await handleApi(req, res, url);
    } catch (err) {
      sendJson(res, 500, { error: err.message || 'Server error' });
    }
    return;
  }

  if (url.pathname === '/download/LuminaStream-debug.apk') {
    if (!fs.existsSync(APK_PATH)) {
      return sendJson(res, 404, { error: 'Debug APK not found yet.' });
    }
    const stat = fs.statSync(APK_PATH);
    res.writeHead(200, {
      'Content-Type': 'application/vnd.android.package-archive',
      'Content-Length': stat.size,
      'Content-Disposition': 'attachment; filename="LuminaStream-debug.apk"',
      'Cache-Control': 'no-store',
    });
    if (req.method === 'HEAD') {
      res.end();
      return;
    }
    const stream = fs.createReadStream(APK_PATH);
    stream.on('error', () => {
      if (!res.headersSent) res.writeHead(500);
      res.end();
    });
    stream.pipe(res);
    return;
  }

  // Static files inside /preview/
  let relPath = url.pathname === '/' ? 'index.html' : url.pathname.replace(/^\/+/, '');
  const safePath = path.normalize(relPath).replace(/^(\.\.[/\\])+/, '');
  let filePath = path.join(PREVIEW_DIR, safePath);
  if (!filePath.startsWith(PREVIEW_DIR) || !fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
    filePath = path.join(PREVIEW_DIR, 'index.html');
  }

  try {
    const ext = path.extname(filePath).toLowerCase();
    const content = fs.readFileSync(filePath);
    res.writeHead(200, {
      'Content-Type': MIME_TYPES[ext] || 'application/octet-stream',
      'Cache-Control': 'no-store',
    });
    res.end(req.method === 'HEAD' ? undefined : content);
  } catch (err) {
    res.writeHead(500, { 'Content-Type': 'text/plain; charset=utf-8' });
    res.end(`Preview asset error: ${err.message}`);
  }
});

server.listen(PORT, HOST, () => {
  console.log(`LuminaStream Full Preview Server running at http://${HOST}:${PORT}`);
});

for (const sig of ['SIGTERM', 'SIGINT']) {
  process.on(sig, () => {
    server.close(() => process.exit(0));
  });
}
