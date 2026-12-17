/* ReelLink — register the service worker so the app can be installed
   and its shell loads instantly. Videos themselves stream from Instagram. */
(function () {
  'use strict';
  if (!('serviceWorker' in navigator)) return;
  if (window.location.protocol !== 'https:' && window.location.hostname !== 'localhost') return;
  window.addEventListener('load', function () {
    navigator.serviceWorker.register('sw.js').catch(function () { /* PWA is a bonus, never a blocker */ });
  });
})();
