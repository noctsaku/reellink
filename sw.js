/* ReelLink service worker — caches the app shell only.
   Instagram embeds and videos are never cached. */
var CACHE = 'reellink-shell-v4';
var SHELL = [
  './',
  'index.html',
  'watch.html',
  'assets/styles.css',
  'assets/parse.js',
  'assets/home.js',
  'assets/watch.js',
  'assets/pwa.js',
  'manifest.webmanifest',
  'icons/icon-192.png',
  'icons/icon-512.png'
];

self.addEventListener('install', function (event) {
  event.waitUntil(
    caches.open(CACHE).then(function (cache) { return cache.addAll(SHELL); })
      .then(function () { return self.skipWaiting(); })
  );
});

self.addEventListener('activate', function (event) {
  event.waitUntil(
    caches.keys().then(function (keys) {
      return Promise.all(keys.map(function (k) { return k === CACHE ? null : caches.delete(k); }));
    }).then(function () { return self.clients.claim(); })
  );
});

self.addEventListener('fetch', function (event) {
  var url = new URL(event.request.url);
  if (url.origin !== self.location.origin) return; // let Instagram stream normally
  if (event.request.method !== 'GET') return;

  function store(res) {
    if (res && res.status === 200) {
      var copy = res.clone();
      caches.open(CACHE).then(function (cache) { cache.put(event.request, copy); });
    }
    return res;
  }

  /* Pages: network-first so updates (like the clean player) show at once,
     with the cached shell as an offline fallback. */
  var isPage = event.request.mode === 'navigate' || /\.html$/.test(url.pathname) || url.pathname.endsWith('/');
  if (isPage) {
    event.respondWith(
      fetch(event.request).then(store).catch(function () {
        return caches.match(event.request, { ignoreSearch: true });
      })
    );
    return;
  }

  /* Assets: network-first too, so returning visitors always get the newest
     player code; cache is only an offline fallback. */
  event.respondWith(
    fetch(event.request).then(store).catch(function () {
      return caches.match(event.request, { ignoreSearch: true });
    })
  );
});
