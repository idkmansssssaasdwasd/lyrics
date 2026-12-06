// LyricSync Bridge - background worker.
// Content scripts hand their playback snapshots to this worker, which forwards them to the
// Minecraft mod on 127.0.0.1. Going through the worker avoids the browser's mixed-content and
// local-network restrictions that would block a web page from talking to localhost directly.
//
// If you change "port" in config/lyricsync.json, change PORT here to the same number.
const PORT = 41327;

const api = globalThis.browser ?? globalThis.chrome;

api.runtime.onMessage.addListener((msg) => {
  if (!msg || msg.type !== "lyricsync") return;
  fetch(`http://127.0.0.1:${PORT}/update`, {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-LyricSync": "1" },
    body: JSON.stringify(msg.payload),
  }).catch(() => {
    /* Minecraft is not running - that's fine */
  });
});
