# LyricSync (Fabric, Minecraft 1.21.11)

Shows synced lyrics of whatever is playing in your browser (YouTube, YouTube Music, Spotify Web,
SoundCloud, Deezer, Tidal, Apple Music, Bandcamp... any site that reports its track to the browser)
inside Minecraft. Includes a karaoke mode, in-world floating lyrics and a settings menu.

It has two parts:
1. **The mod** (`lyricsync-*.jar`) - goes in your Minecraft `mods` folder.
2. **The browser extension** (`extension/`) - tells the mod what is playing and the exact playback
   position, many times per second. This is what keeps the lyrics in sync.

## Build it with GitHub (no programming tools needed)

1. Create a new repository on github.com (private is fine).
2. Upload everything in this folder. **The `.github` folder must be included** - the web uploader
   sometimes skips folders that start with a dot. If it does, click *Add file > Create new file*,
   type `.github/workflows/build.yml` as the name and paste the contents of that file. (Git or
   GitHub Desktop upload everything correctly.)
3. Open the **Actions** tab. The *Build LyricSync* workflow runs on every push; you can also press
   *Run workflow*. It takes about 3-5 minutes.
4. Open the finished run and download the artifacts:
   - `LyricSync-mod-jar` -> contains the mod `.jar`
   - `LyricSync-Bridge-extension` -> contains `LyricSync-Bridge-extension.zip`
5. If the build is red, open the failed step and send me the red text - I will fix it.

## Install

1. Install Fabric Loader + **Fabric API** for Minecraft 1.21.11. Put the LyricSync `.jar` into `.minecraft/mods`.
2. Install the extension:
   - **Chrome / Edge / Brave:** unzip the extension zip, open `chrome://extensions`, turn on
     *Developer mode*, click *Load unpacked*, choose the unzipped folder.
   - **Firefox:** in the unzipped folder delete `manifest.json`, rename `manifest.firefox.json` to
     `manifest.json`, open `about:debugging#/runtime/this-firefox`, click *Load Temporary Add-on*
     and choose that `manifest.json` (temporary add-ons must be re-loaded after each Firefox restart).
3. Start Minecraft, play a song in your browser. Reload music tabs that were already open before you
   installed the extension.

## Using it

- **Right Shift** opens the settings menu (rebind it in Options > Controls > Key Binds > LyricSync;
  Left Shift is left alone because it is Minecraft's sneak key).
- Tabs: **Display** (size, position, opacity, lines shown, background), **Style** (font, bold,
  italic, underline, shadow, colours, rainbow / pulse highlight), **Karaoke**, **World**, **Sync**.
- **Karaoke bar ON** = sing-along highlight on the HUD *and* floating lyrics in the world.
  Turn it OFF for plain HUD lyrics.
- **Sync tab:** Bluetooth headphones add their own audio delay that no program can see. If the
  lyrics come early or late, use the offset slider or the -50 / +50 ms buttons once and it stays saved.

## How the "no delay" part works

- The extension reads the real `currentTime` of the page's audio/video element and sends it on
  every play / pause / seek event and about every 250 ms.
- The mod does not wait for the next packet: it runs its own clock between updates, glides over
  network jitter, and snaps instantly on seeks.
- Lyrics are looked up on LRCLIB the moment a song changes (usually well under a second). Songs LRCLIB
  has no synced lyrics for show a short "No synced lyrics found" message.

## Notes

- Everything stays on your computer except the lyrics lookup (song title, artist and length go to lrclib.net).
- The mod only listens on 127.0.0.1 port 41327. To change the port, edit `config/lyricsync.json`
  and `PORT` in `extension/background.js` to the same number.
- Config file: `.minecraft/config/lyricsync.json`.
- Licence: MIT.
