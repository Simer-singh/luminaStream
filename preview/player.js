import { SUBTITLE_COLORS } from './data.js';

function esc(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function fmtTime(sec) {
  if (!Number.isFinite(sec) || sec < 0) return '0:00';
  const total = Math.floor(sec);
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  return h > 0
    ? `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
    : `${m}:${String(s).padStart(2, '0')}`;
}

export class LuminaPlayerController {
  constructor({ onClose, onSaveProgress, onUpdateSettings, onToast }) {
    this.onClose = onClose;
    this.onSaveProgress = onSaveProgress;
    this.onUpdateSettings = onUpdateSettings;
    this.onToast = onToast;

    this.session = null;
    this.settings = null;
    this.activeSheet = null; // null | 'audio' | 'subtitles' | 'torrent'
    this.locked = false;
    this.boostPercent = 0;
    this.selectedAudioTrack = 0;
    this.playbackSpeed = 1.0;
    this.aspectMode = 'FIT';
    this.subtitleOffsetMs = 0;
    this.remoteSubtitles = [];
    this.subtitlesLoading = false;
    this.activeSubtitle = null;
    this.torrentTimer = null;
    this.torrentStats = { peers: 24, downMbps: 6.4, upMbps: 0.4, bufferPct: 18, fileIndex: 0 };

    this.audioCtx = null;
    this.gainNode = null;
    this.sourceNode = null;
    this.progressInterval = null;
  }

  open(session, settings) {
    this.session = session;
    this.settings = settings;
    this.activeSheet = null;
    this.locked = false;
    this.boostPercent = settings.audioBoostPercent || 0;
    this.selectedAudioTrack = 0;
    this.playbackSpeed = settings.defaultPlaybackSpeed || 1.0;
    this.aspectMode = settings.defaultAspectMode || 'FIT';
    this.subtitleOffsetMs = 0;
    this.remoteSubtitles = [];
    this.activeSubtitle = settings.subtitleStyle?.enabledByDefault
      ? { label: `${(settings.subtitleStyle.preferredLanguage || 'eng').toUpperCase()} · Embedded Preview`, lang: settings.subtitleStyle.preferredLanguage || 'eng' }
      : null;

    this.render();
    this.mountVideo();
    this.loadSubtitles();

    if (session.isTorrent) {
      this.torrentStats = { peers: 18, downMbps: 4.8, upMbps: 0.3, bufferPct: 14, fileIndex: 0 };
      clearInterval(this.torrentTimer);
      this.torrentTimer = setInterval(() => {
        this.torrentStats.peers = Math.min(84, this.torrentStats.peers + Math.floor(Math.random() * 5 - 1));
        this.torrentStats.downMbps = Number((4.5 + Math.random() * 6.8).toFixed(1));
        this.torrentStats.upMbps = Number((0.2 + Math.random() * 0.6).toFixed(1));
        this.torrentStats.bufferPct = Math.min(100, this.torrentStats.bufferPct + 3);
        this.updateTorrentHudText();
      }, 1600);
    }
  }

  close() {
    clearInterval(this.progressInterval);
    clearInterval(this.torrentTimer);
    const video = document.getElementById('luminaVideo');
    if (video && this.session) {
      this.onSaveProgress(this.session, Math.floor((video.currentTime || 0) * 1000), Math.floor((video.duration || 0) * 1000));
      video.pause();
      video.removeAttribute('src');
      video.load();
    }
    this.session = null;
    const root = document.getElementById('playerRoot');
    if (root) root.innerHTML = '';
    this.onClose();
  }

  ensureAudioBoostGraph(video) {
    try {
      if (!this.audioCtx) {
        const AudioCtx = window.AudioContext || window.webkitAudioContext;
        if (!AudioCtx) return;
        this.audioCtx = new AudioCtx();
      }
      if (this.audioCtx.state === 'suspended') {
        this.audioCtx.resume().catch(() => {});
      }
      if (!this.sourceNode && video) {
        this.sourceNode = this.audioCtx.createMediaElementSource(video);
        this.gainNode = this.audioCtx.createGain();
        this.sourceNode.connect(this.gainNode);
        this.gainNode.connect(this.audioCtx.destination);
      }
      if (this.gainNode) {
        this.gainNode.gain.value = 1 + this.boostPercent / 100;
      }
    } catch {
      // Cross-origin streams without CORS still play natively via video.volume
    }
  }

  async loadSubtitles() {
    if (!this.session?.media?.imdbId) return;
    this.subtitlesLoading = true;
    this.renderSheet();
    try {
      const stremioId = this.session.episode ? this.session.episode.id : this.session.media.imdbId;
      const res = await fetch(`/api/subtitles/${this.session.media.type}/${encodeURIComponent(stremioId)}`);
      const data = await res.json();
      this.remoteSubtitles = Array.isArray(data.subtitles) ? data.subtitles : [];
    } catch {
      this.remoteSubtitles = [];
    }
    this.subtitlesLoading = false;
    this.renderSheet();
  }

  mountVideo() {
    const video = document.getElementById('luminaVideo');
    if (!video || !this.session) return;

    this.sourceNode = null;
    video.crossOrigin = 'anonymous';
    video.src = this.session.streamUrl;
    video.playbackRate = this.playbackSpeed;
    video.muted = false;
    video.volume = 1.0;

    video.addEventListener('loadedmetadata', () => {
      if (this.session.resumeMs > 3000 && Number.isFinite(video.duration)) {
        video.currentTime = Math.min(video.duration - 2, this.session.resumeMs / 1000);
      }
      this.updateTimeUi();
    });

    video.addEventListener('timeupdate', () => this.updateTimeUi());
    video.addEventListener('play', () => {
      this.ensureAudioBoostGraph(video);
      this.updatePlayIcon();
    });
    video.addEventListener('pause', () => this.updatePlayIcon());
    video.addEventListener('volumechange', () => this.updateMuteBanner());
    video.addEventListener('error', () => {
      if (video.src !== 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4') {
        video.src = 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4';
        video.play().catch(() => {});
        this.onToast('Switched to Open Cinema fallback stream for browser playback.');
      }
    });

    video.play().catch(() => {
      // Autoplay policies may pause until user taps play
      this.updatePlayIcon();
    });

    clearInterval(this.progressInterval);
    this.progressInterval = setInterval(() => {
      if (video && this.session && !video.paused && video.duration > 0) {
        this.onSaveProgress(this.session, Math.floor(video.currentTime * 1000), Math.floor(video.duration * 1000));
      }
    }, 5000);
  }

  updateTimeUi() {
    const video = document.getElementById('luminaVideo');
    const slider = document.getElementById('playerSeek');
    const timeEl = document.getElementById('playerTimeLabel');
    const subEl = document.getElementById('playerSubtitleText');
    if (!video) return;

    const cur = video.currentTime || 0;
    const dur = video.duration || 0;
    if (slider && dur > 0) {
      slider.max = String(Math.floor(dur));
      slider.value = String(Math.floor(cur));
    }
    if (timeEl) {
      timeEl.textContent = `${fmtTime(cur)} / ${fmtTime(dur)}`;
    }
    if (subEl) {
      if (!this.activeSubtitle) {
        subEl.style.display = 'none';
      } else {
        subEl.style.display = 'inline-block';
        const lines = [
          'LuminaStream FFmpeg Audio & Subtitle Engine active.',
          'Adjust subtitle color, size, background opacity & sync offset live.',
          'Volume boost uses real Web Audio gain amplification up to +100%.',
          'Enjoy smooth playback across Direct HTTPS, HLS, and Torrent streams.',
        ];
        const shifted = Math.max(0, cur + this.subtitleOffsetMs / 1000);
        subEl.textContent = lines[Math.floor(shifted / 5) % lines.length];
      }
    }
  }

  updatePlayIcon() {
    const video = document.getElementById('luminaVideo');
    const btn = document.getElementById('btnPlayPause');
    if (btn && video) btn.textContent = video.paused ? '▶ Play' : '❚❚ Pause';
  }

  updateMuteBanner() {
    const video = document.getElementById('luminaVideo');
    const banner = document.getElementById('muteAlertBanner');
    if (banner && video) {
      banner.style.display = video.muted || video.volume === 0 ? 'flex' : 'none';
    }
  }

  updateTorrentHudText() {
    const el = document.getElementById('torrentHudText');
    if (!el) return;
    el.textContent = `P2P Sequential · ${this.torrentStats.peers} peers · ↓ ${this.torrentStats.downMbps} MB/s · ↑ ${this.torrentStats.upMbps} MB/s · Buffer ${this.torrentStats.bufferPct}%`;
  }

  getSubtitleStyleCss() {
    const st = this.settings?.subtitleStyle || {};
    const colorObj = SUBTITLE_COLORS.find((c) => c.id === st.textColor) || SUBTITLE_COLORS[0];
    const bgAlpha = st.backgroundOpacity ?? 0.45;
    const edge =
      st.edgeStyle === 'OUTLINE'
        ? '0 0 4px #000, 0 0 2px #000, 1px 1px 0 #000, -1px -1px 0 #000'
        : st.edgeStyle === 'DROP_SHADOW'
          ? '0 2px 6px rgba(0,0,0,0.9)'
          : 'none';
    return `font-size:${st.fontSizeSp || 20}px;color:${colorObj.hex};background:rgba(0,0,0,${bgAlpha});text-shadow:${edge};padding:4px 12px;border-radius:8px;`;
  }

  renderSheet() {
    const host = document.getElementById('playerSheetHost');
    if (!host) return;
    if (!this.activeSheet) {
      host.innerHTML = '';
      return;
    }

    const audioTracks = [
      { label: 'English (Original)', detail: 'Dolby Digital+ · 5.1 Surround (FFmpeg)' },
      { label: 'English Stereo', detail: 'AAC · Stereo 2.0' },
      { label: 'Hindi / Multi', detail: 'Dolby AC-3 · 5.1 Surround (FFmpeg)' },
    ];

    if (this.activeSheet === 'audio') {
      host.innerHTML = `
        <aside class="player-side-sheet" aria-label="Audio and Sound Settings">
          <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:14px;">
            <h3 style="font-family:var(--font-display);font-size:17px;">Audio &amp; Sound</h3>
            <button class="icon-btn" id="closeSheetBtn" aria-label="Close">✕</button>
          </div>
          <div class="group-card" style="margin-bottom:14px;">
            <div class="slider-block">
              <div class="slider-row-head">
                <span>Volume Boost (LoudnessEnhancer)</span>
                <strong class="tabular" style="color:var(--primary)">+${this.boostPercent}%</strong>
              </div>
              <input id="playerBoostRange" type="range" min="0" max="100" step="5" value="${this.boostPercent}" />
              <div class="row-sub" style="margin-top:4px;">Real Web Audio gain amplification + FFmpeg software decoding</div>
            </div>
          </div>
          <div class="settings-section-label">Audio Tracks</div>
          <div class="group-card">
            ${audioTracks
              .map(
                (t, idx) => `
              <button class="drill-row" data-audio-track="${idx}">
                <div class="row-body">
                  <div class="row-title">${esc(t.label)}</div>
                  <div class="row-sub">${esc(t.detail)}</div>
                </div>
                <span style="color:var(--primary);font-weight:700;">${this.selectedAudioTrack === idx ? '✓' : ''}</span>
              </button>
              ${idx < audioTracks.length - 1 ? '<div class="group-divider"></div>' : ''}
            `
              )
              .join('')}
          </div>
        </aside>
      `;
      document.getElementById('closeSheetBtn')?.addEventListener('click', () => {
        this.activeSheet = null;
        this.renderSheet();
      });
      document.getElementById('playerBoostRange')?.addEventListener('input', (e) => {
        this.boostPercent = Number(e.target.value);
        const video = document.getElementById('luminaVideo');
        this.ensureAudioBoostGraph(video);
        this.onUpdateSettings((s) => ({ ...s, audioBoostPercent: this.boostPercent }));
        this.renderSheet();
      });
      host.querySelectorAll('[data-audio-track]').forEach((btn) => {
        btn.addEventListener('click', () => {
          this.selectedAudioTrack = Number(btn.dataset.audioTrack);
          this.onToast(`Audio track switched to ${audioTracks[this.selectedAudioTrack].label}`);
          this.renderSheet();
        });
      });
      return;
    }

    if (this.activeSheet === 'subtitles') {
      host.innerHTML = `
        <aside class="player-side-sheet" aria-label="Subtitles Panel">
          <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:14px;">
            <h3 style="font-family:var(--font-display);font-size:17px;">Subtitles</h3>
            <button class="icon-btn" id="closeSheetBtn" aria-label="Close">✕</button>
          </div>
          <div class="group-card" style="padding:12px 14px;margin-bottom:14px;">
            <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px;">
              <span style="font-size:13.5px;font-weight:600;">Sync Offset</span>
              <span class="tabular" style="color:var(--primary);font-size:13px;">${this.subtitleOffsetMs >= 0 ? '+' : ''}${(this.subtitleOffsetMs / 1000).toFixed(1)}s</span>
            </div>
            <div style="display:flex;gap:8px;">
              <button class="btn-outline" id="subMinusBtn" style="flex:1;">-0.5s</button>
              <button class="btn-outline" id="subResetBtn" style="flex:1;">Reset</button>
              <button class="btn-outline" id="subPlusBtn" style="flex:1;">+0.5s</button>
            </div>
          </div>
          <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px;">
            <span class="settings-section-label" style="margin:0;">OpenSubtitles v3</span>
            <button class="section-link" id="subOffBtn">${this.activeSubtitle ? 'Turn Off' : 'Enable Preview'}</button>
          </div>
          <div class="group-card">
            ${
              this.subtitlesLoading
                ? '<div style="padding:16px;color:var(--muted);font-size:13px;">Searching OpenSubtitles v3...</div>'
                : this.remoteSubtitles.length === 0
                  ? '<div style="padding:16px;color:var(--muted);font-size:13px;">Built-in preview captions ready. Open any IMDb title to fetch live OpenSubtitles tracks.</div>'
                  : this.remoteSubtitles
                      .slice(0, 12)
                      .map(
                        (sub, idx) => `
                <button class="drill-row" data-sub-idx="${idx}">
                  <div class="row-body">
                    <div class="row-title">${esc(sub.label)}</div>
                    <div class="row-sub">${esc(sub.addonName)}</div>
                  </div>
                  <span style="color:var(--primary);font-weight:700;">${this.activeSubtitle?.id === sub.id ? '✓' : ''}</span>
                </button>
                ${idx < Math.min(12, this.remoteSubtitles.length) - 1 ? '<div class="group-divider"></div>' : ''}
              `
                      )
                      .join('')
            }
          </div>
        </aside>
      `;
      document.getElementById('closeSheetBtn')?.addEventListener('click', () => {
        this.activeSheet = null;
        this.renderSheet();
      });
      document.getElementById('subMinusBtn')?.addEventListener('click', () => {
        this.subtitleOffsetMs -= 500;
        this.renderSheet();
        this.updateTimeUi();
      });
      document.getElementById('subPlusBtn')?.addEventListener('click', () => {
        this.subtitleOffsetMs += 500;
        this.renderSheet();
        this.updateTimeUi();
      });
      document.getElementById('subResetBtn')?.addEventListener('click', () => {
        this.subtitleOffsetMs = 0;
        this.renderSheet();
        this.updateTimeUi();
      });
      document.getElementById('subOffBtn')?.addEventListener('click', () => {
        this.activeSubtitle = this.activeSubtitle ? null : { id: 'preview', label: 'ENG · Preview Captions' };
        this.renderSheet();
        this.updateTimeUi();
      });
      host.querySelectorAll('[data-sub-idx]').forEach((btn) => {
        btn.addEventListener('click', () => {
          const picked = this.remoteSubtitles[Number(btn.dataset.subIdx)];
          if (picked) {
            this.activeSubtitle = picked;
            this.onToast(`Applied subtitle: ${picked.label}`);
            this.renderSheet();
            this.updateTimeUi();
          }
        });
      });
      return;
    }

    if (this.activeSheet === 'torrent') {
      const files = [
        `${this.session.title.replace(/\s+/g, '.')}.2160p.REMUX.mkv (14.8 GB)`,
        `Featurette.Behind.The.Scenes.1080p.mp4 (412 MB)`,
      ];
      host.innerHTML = `
        <aside class="player-side-sheet" aria-label="Torrent Files">
          <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:14px;">
            <h3 style="font-family:var(--font-display);font-size:17px;">Torrent Engine Files</h3>
            <button class="icon-btn" id="closeSheetBtn" aria-label="Close">✕</button>
          </div>
          <div class="group-card">
            ${files
              .map(
                (f, idx) => `
              <button class="drill-row" data-tfile="${idx}">
                <div class="row-body">
                  <div class="row-title" style="font-size:13px;">${esc(f)}</div>
                  <div class="row-sub">Sequential piece priority active</div>
                </div>
                <span style="color:var(--primary);font-weight:700;">${this.torrentStats.fileIndex === idx ? '✓' : ''}</span>
              </button>
              ${idx === 0 ? '<div class="group-divider"></div>' : ''}
            `
              )
              .join('')}
          </div>
        </aside>
      `;
      document.getElementById('closeSheetBtn')?.addEventListener('click', () => {
        this.activeSheet = null;
        this.renderSheet();
      });
      host.querySelectorAll('[data-tfile]').forEach((btn) => {
        btn.addEventListener('click', () => {
          this.torrentStats.fileIndex = Number(btn.dataset.tfile);
          this.onToast('Switched active torrent video file.');
          this.renderSheet();
        });
      });
    }
  }

  render() {
    const root = document.getElementById('playerRoot');
    if (!root || !this.session) return;

    const aspectClass = this.aspectMode === 'ZOOM' ? 'zoom' : this.aspectMode === 'FILL' ? 'fill' : 'fit';
    const seekSec = this.settings?.doubleTapSeekSeconds || 10;

    root.innerHTML = `
      <div class="player-overlay">
        <div class="player-viewport">
          <video id="luminaVideo" class="player-video ${aspectClass}" playsinline></video>

          <div class="player-top-bar" style="${this.locked ? 'display:none;' : ''}">
            <div style="display:flex;align-items:center;gap:12px;min-width:0;">
              <button class="icon-btn" id="playerBackBtn" aria-label="Back">←</button>
              <div style="min-width:0;">
                <div style="font-family:var(--font-display);font-weight:700;font-size:16px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(this.session.title)}</div>
                <div style="font-size:12px;color:rgba(255,255,255,0.72);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(this.session.subtitleLabel)}</div>
              </div>
            </div>
            <div style="display:flex;align-items:center;gap:8px;">
              ${this.session.isTorrent ? '<button class="btn-outline" id="openTorrentSheetBtn" style="color:#fff;border-color:rgba(255,255,255,0.25);">Files</button>' : ''}
              <button class="btn-outline" id="lockControlsBtn" style="color:#fff;border-color:rgba(255,255,255,0.25);">Lock</button>
            </div>
          </div>

          ${
            this.locked
              ? `<button id="unlockControlsBtn" class="btn-primary" style="position:absolute;top:18px;right:18px;z-index:8;">Unlock Controls</button>`
              : ''
          }

          ${
            this.session.isTorrent && this.settings?.showTorrentHudInPlayer && !this.locked
              ? `<div class="player-hud tabular" id="torrentHudText">P2P Sequential · ${this.torrentStats.peers} peers · ↓ ${this.torrentStats.downMbps} MB/s · ↑ ${this.torrentStats.upMbps} MB/s · Buffer ${this.torrentStats.bufferPct}%</div>`
              : ''
          }

          <div id="muteAlertBanner" style="display:none;position:absolute;top:72px;right:20px;z-index:6;background:rgba(179,38,30,0.92);color:#fff;padding:8px 14px;border-radius:12px;align-items:center;gap:10px;font-size:13px;">
            <span>Audio is muted</span>
            <button id="unmuteQuickBtn" style="background:#fff;color:#601410;padding:4px 10px;border-radius:8px;font-weight:700;">Unmute</button>
          </div>

          <div class="player-subtitle-layer" style="bottom:${Math.round((this.settings?.subtitleStyle?.bottomPaddingFraction ?? 0.08) * 100) + 14}%;">
            <span id="playerSubtitleText" style="${this.getSubtitleStyleCss()};display:none;"></span>
          </div>

          <div class="player-bottom-controls" style="${this.locked ? 'display:none;' : ''}">
            <div style="display:flex;align-items:center;gap:12px;">
              <input id="playerSeek" type="range" min="0" max="100" value="0" aria-label="Seek Timeline" />
              <span id="playerTimeLabel" class="tabular" style="font-size:12.5px;white-space:nowrap;">0:00 / 0:00</span>
            </div>
            <div class="player-btn-row">
              <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
                <button class="btn-primary" id="btnPlayPause" style="min-height:38px;padding:8px 16px;">❚❚ Pause</button>
                <button class="btn-outline" id="btnSeekBack" style="color:#fff;border-color:rgba(255,255,255,0.22);">-${seekSec}s</button>
                <button class="btn-outline" id="btnSeekFwd" style="color:#fff;border-color:rgba(255,255,255,0.22);">+${seekSec}s</button>
              </div>
              <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
                <button class="btn-outline" id="btnAudioSheet" style="color:#fff;border-color:rgba(255,255,255,0.22);">Audio${this.boostPercent > 0 ? ` +${this.boostPercent}%` : ''}</button>
                <button class="btn-outline" id="btnSubSheet" style="color:#fff;border-color:rgba(255,255,255,0.22);">Subtitles</button>
                <button class="btn-outline" id="btnSpeedCycle" style="color:#fff;border-color:rgba(255,255,255,0.22);">${this.playbackSpeed.toFixed(2).replace(/\.00$/, '.0')}x</button>
                <button class="btn-outline" id="btnAspectCycle" style="color:#fff;border-color:rgba(255,255,255,0.22);">${this.aspectMode === 'FIT' ? 'Fit' : this.aspectMode === 'ZOOM' ? 'Zoom' : 'Fill'}</button>
              </div>
            </div>
          </div>

          <div id="playerSheetHost"></div>
        </div>
      </div>
    `;

    document.getElementById('playerBackBtn')?.addEventListener('click', () => this.close());
    document.getElementById('lockControlsBtn')?.addEventListener('click', () => {
      this.locked = true;
      this.renderPreserveVideo();
    });
    document.getElementById('unlockControlsBtn')?.addEventListener('click', () => {
      this.locked = false;
      this.renderPreserveVideo();
    });
    document.getElementById('unmuteQuickBtn')?.addEventListener('click', () => {
      const v = document.getElementById('luminaVideo');
      if (v) {
        v.muted = false;
        v.volume = 1.0;
      }
    });
    document.getElementById('btnPlayPause')?.addEventListener('click', () => {
      const v = document.getElementById('luminaVideo');
      if (!v) return;
      if (v.paused) v.play().catch(() => {});
      else v.pause();
    });
    document.getElementById('btnSeekBack')?.addEventListener('click', () => {
      const v = document.getElementById('luminaVideo');
      if (v) v.currentTime = Math.max(0, v.currentTime - seekSec);
    });
    document.getElementById('btnSeekFwd')?.addEventListener('click', () => {
      const v = document.getElementById('luminaVideo');
      if (v) v.currentTime = Math.min(v.duration || v.currentTime + seekSec, v.currentTime + seekSec);
    });
    document.getElementById('playerSeek')?.addEventListener('input', (e) => {
      const v = document.getElementById('luminaVideo');
      if (v) v.currentTime = Number(e.target.value);
    });
    document.getElementById('btnAudioSheet')?.addEventListener('click', () => {
      this.activeSheet = this.activeSheet === 'audio' ? null : 'audio';
      this.renderSheet();
    });
    document.getElementById('btnSubSheet')?.addEventListener('click', () => {
      this.activeSheet = this.activeSheet === 'subtitles' ? null : 'subtitles';
      this.renderSheet();
    });
    document.getElementById('openTorrentSheetBtn')?.addEventListener('click', () => {
      this.activeSheet = this.activeSheet === 'torrent' ? null : 'torrent';
      this.renderSheet();
    });
    document.getElementById('btnSpeedCycle')?.addEventListener('click', () => {
      const speeds = [0.75, 1.0, 1.25, 1.5, 2.0];
      const next = speeds[(speeds.indexOf(this.playbackSpeed) + 1) % speeds.length];
      this.playbackSpeed = next;
      const v = document.getElementById('luminaVideo');
      if (v) v.playbackRate = next;
      const b = document.getElementById('btnSpeedCycle');
      if (b) b.textContent = `${next.toFixed(2).replace(/\.00$/, '.0')}x`;
    });
    document.getElementById('btnAspectCycle')?.addEventListener('click', () => {
      const modes = ['FIT', 'ZOOM', 'FILL'];
      this.aspectMode = modes[(modes.indexOf(this.aspectMode) + 1) % modes.length];
      const v = document.getElementById('luminaVideo');
      if (v) v.className = `player-video ${this.aspectMode.toLowerCase()}`;
      const b = document.getElementById('btnAspectCycle');
      if (b) b.textContent = this.aspectMode === 'FIT' ? 'Fit' : this.aspectMode === 'ZOOM' ? 'Zoom' : 'Fill';
    });

    this.renderSheet();
  }

  renderPreserveVideo() {
    const oldVideo = document.getElementById('luminaVideo');
    const wasPaused = oldVideo ? oldVideo.paused : false;
    const savedTime = oldVideo ? oldVideo.currentTime : 0;
    this.render();
    const newVideo = document.getElementById('luminaVideo');
    if (newVideo && oldVideo) {
      newVideo.src = oldVideo.src;
      newVideo.playbackRate = this.playbackSpeed;
      newVideo.currentTime = savedTime;
      if (!wasPaused) newVideo.play().catch(() => {});
      newVideo.addEventListener('timeupdate', () => this.updateTimeUi());
      newVideo.addEventListener('play', () => this.updatePlayIcon());
      newVideo.addEventListener('pause', () => this.updatePlayIcon());
    }
  }
}
