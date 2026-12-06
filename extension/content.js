// LyricSync Bridge - content script (runs on every page, but only reports pages that are
// actually playing media and publish track info through the standard Media Session API,
// which YouTube, YouTube Music, Spotify, SoundCloud, Apple Music, Deezer, Tidal, Bandcamp etc. all do).
(() => {
  const api = globalThis.browser ?? globalThis.chrome;
  const ID = Math.random().toString(36).slice(2) + "-" + location.hostname;

  let lastSent = 0;
  let wasReporting = false;
  let lastPayload = null;

  function pickMedia() {
    let best = null;
    for (const el of document.querySelectorAll("audio, video")) {
      if (!isFinite(el.duration) || el.duration < 5) continue;
      if (!el.paused && !el.ended) return el; // a playing element always wins
      if (!best || el.duration > best.duration) best = el;
    }
    return best;
  }

  function snapshot(force) {
    const t = performance.now();
    if (!force && t - lastSent < 90) return;

    const md = navigator.mediaSession && navigator.mediaSession.metadata;
    if (!md || !md.title) {
      wasReporting = false;
      return;
    }
    const el = pickMedia();
    if (!el) return;

    lastSent = t;
    wasReporting = true;
    const payload = {
      id: ID,
      title: md.title,
      artist: md.artist || "",
      album: md.album || "",
      duration: Math.round(el.duration * 1000),
      // read as late as possible so the position is as fresh as it can be
      position: Math.round(el.currentTime * 1000),
      playing: !el.paused && !el.ended && el.readyState > 2,
      rate: el.playbackRate || 1,
    };
    lastPayload = payload;
    try {
      const p = api.runtime.sendMessage({ type: "lyricsync", payload });
      if (p && p.catch) p.catch(() => {});
    } catch (e) {
      /* extension was reloaded - the page needs a refresh */
    }
  }

  // Events give instant updates on play / pause / seek, so those never lag.
  for (const ev of ["play", "playing", "pause", "seeked", "seeking", "ratechange", "loadedmetadata", "ended"]) {
    document.addEventListener(ev, () => snapshot(true), true);
  }
  document.addEventListener("timeupdate", () => snapshot(false), true);

  // Safety net for players that fire few events.
  setInterval(() => snapshot(false), 250);

  window.addEventListener("pagehide", () => {
    if (!wasReporting || !lastPayload) return;
    try {
      api.runtime.sendMessage({ type: "lyricsync", payload: { ...lastPayload, playing: false } });
    } catch (e) { /* ignore */ }
  });
})();
