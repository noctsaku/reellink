# ReelLink

**Send reels anyone can watch — no Instagram needed.**

ReelLink turns an Instagram reel, post, or video link into your own shareable link. Whoever opens it watches the video right in their browser — no Instagram app opening, no login, no "sign up to continue" wall. It works like a YouTube link, for Instagram videos.

Made for sharing reels with family and friends who don't use Instagram.

## How to use

1. In Instagram, open the reel → **Share → Copy link**.
2. Open ReelLink, paste the link, tap **Make my link**.
3. Send your ReelLink on WhatsApp (or anywhere). It opens and plays.

Your share link looks like:

```
https://noctsaku.github.io/reellink/watch.html?v=C2mwxDYvQju
```

## Features

- **Paste anything Instagram gives you** — `/reel/`, `/reels/`, `/p/`, and `/tv/` links, with or without tracking params (`?igsh=…`), with or without a username in the path, from `www` or `m` subdomains, or even a bare shortcode. ReelLink extracts the video code and builds a clean link.
- **Watch page that just plays** — the video plays in-page through Instagram's official embed, in a clean mobile-first dark frame with Copy, WhatsApp share, and "Open original" buttons.
- **Alternate player fallback** — if the direct embed stays blank, one tap swaps in Instagram's `embed.js` player (Meta's documented embed route).
- **Friendly failure messages** — private, removed, or embed-blocked videos show a plain explanation instead of a broken page.
- **Recent links** — links you make are saved on your device (browser localStorage) so you can re-copy them later.
- **Installable PWA** — add it to your phone's home screen; the app shell loads instantly and works offline (videos themselves stream from Instagram).
- **Private by design** — there is no server and no account. Your share link carries only the video's public shortcode. Nothing you paste is uploaded anywhere.
- **No dependencies, no build step** — plain HTML/CSS/JS. No CDNs, no trackers, no analytics.

## Honest limits

- **Public videos only.** Private-account, deleted, age-restricted, or embed-disabled videos cannot play without an Instagram login — anywhere, not just here. ReelLink shows a clear message for those.
- **Stories are not supported.** Instagram does not allow embedding Stories.
- **Instagram controls playback.** Videos play through Instagram's official embed, so quality, ads, and availability are Instagram's call. If Instagram changes or removes its embed in the future, ReelLink links would stop playing (the "Open original" button would still work).
- **`/share/` redirect links:** some Instagram share buttons produce `instagram.com/share/…` links. Open those once in a browser and copy the `/reel/…` address it lands on, then paste that into ReelLink.

## Download & self-host

Everything is public. Grab the ZIP from the [Releases](../../releases) page, unzip it, and put the files on any static host — that's the whole app:

- **GitHub Pages:** push the files to a repo → Settings → Pages → deploy from `main` / root.
- **Netlify / Cloudflare Pages:** drag-and-drop the unzipped folder.
- **Your own server or PC:** any static file server works, e.g. `python3 -m http.server` inside the folder, then open `http://localhost:8000`.

Share links are built from wherever the app is hosted, so a self-hosted copy produces links on your own domain automatically. Note: the PWA install prompt and service worker need HTTPS (or localhost), which all the hosts above provide.

## Project structure

```
index.html            Home screen — paste a link, get your share link
watch.html            Watch page — plays the video in-page
assets/parse.js       Instagram URL parsing + link building (shared, tested)
assets/home.js        Home screen logic (recents, copy, WhatsApp share)
assets/watch.js       Watch page logic (embed, fallback, alternate player)
assets/styles.css     Dark, mobile-first styling
assets/pwa.js         Service worker registration
sw.js                 App-shell cache for the PWA
manifest.webmanifest  PWA manifest
icons/                App icons (192, 512, Apple touch)
tests/parse.test.js   URL-parsing test suite
```

## Tests

```bash
npm test
# or directly:
node --test tests/parse.test.js
```

23 tests cover reel/post/tv URL parsing, tracking params, username-prefixed and mobile URLs, invalid input rejection, share-link building, and watch-link round-trips. No dependencies needed — just Node 18+.

## How it works

ReelLink never downloads or re-hosts videos. A share link contains only the video's public shortcode (`watch.html?v=CODE`). The watch page loads Instagram's official embed for that code (`https://www.instagram.com/reel/CODE/embed/`), which Instagram serves for public videos without a login. The video streams from Instagram, under Instagram's rules, credited to its creator.

## License

MIT — see [LICENSE](LICENSE). Videos shown through ReelLink belong to their creators; ReelLink is not affiliated with Instagram or Meta.
