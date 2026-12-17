/* ReelLink — watch page logic. Plays the video in-page via Instagram's
   official embed, which works for public videos without a login. */
(function () {
  'use strict';
  var P = window.ReelLinkParse;

  var titleEl = document.getElementById('watch-title');
  var subEl = document.getElementById('watch-sub');
  var shell = document.getElementById('player-shell');
  var frame = document.getElementById('player-frame');
  var loading = document.getElementById('player-loading');
  var fallback = document.getElementById('fallback');
  var broken = document.getElementById('broken');
  var originalBtn = document.getElementById('original-btn');
  var copyBtn = document.getElementById('copy-btn');
  var whatsappBtn = document.getElementById('whatsapp-btn');
  var copiedNote = document.getElementById('copied-note');

  var parsed = P.parseWatchParams(window.location.search);

  if (!parsed.ok) {
    shell.style.display = 'none';
    broken.classList.add('show');
    titleEl.textContent = 'This link is broken';
    subEl.textContent = 'The video code is missing. Ask the sender for a fresh link.';
    return;
  }

  var label = parsed.type === 'p' ? 'post' : parsed.type === 'tv' ? 'video' : 'reel';
  titleEl.textContent = 'Shared ' + label;
  subEl.textContent = 'Tap the video to play. No Instagram app or login needed.';

  frame.src = parsed.embedUrl;
  originalBtn.href = parsed.canonical;
  whatsappBtn.href = 'https://wa.me/?text=' + encodeURIComponent('Watch this video: ' + window.location.href);

  var loaded = false;
  frame.addEventListener('load', function () {
    loaded = true;
    loading.classList.add('hide');
  });

  /* If the embed stays blank (private/removed/blocked), say so plainly.
     Instagram does not reliably report embed failures, so this is a
     timed hint, and it also appears if the frame never finishes loading. */
  window.setTimeout(function () {
    if (!loaded) loading.classList.add('hide');
    fallback.classList.add('show');
  }, 7000);

  /* Alternate player: Instagram's embed.js blockquote method (Meta's
     documented embed route). Swaps in if the direct iframe stays blank. */
  var altBtn = document.getElementById('alt-player-btn');
  altBtn.addEventListener('click', function () {
    shell.style.aspectRatio = 'auto';
    shell.style.maxHeight = 'none';
    shell.style.background = '#fff';
    shell.innerHTML = '';
    var bq = document.createElement('blockquote');
    bq.className = 'instagram-media';
    bq.setAttribute('data-instgrm-permalink', parsed.canonical + '?utm_source=ig_embed');
    bq.setAttribute('data-instgrm-version', '14');
    bq.style.margin = '0';
    bq.style.width = '100%';
    var a = document.createElement('a');
    a.href = parsed.canonical;
    a.target = '_blank';
    a.rel = 'noopener';
    a.textContent = 'View this video on Instagram';
    bq.appendChild(a);
    shell.appendChild(bq);
    var script = document.createElement('script');
    script.async = true;
    script.src = 'https://www.instagram.com/embed.js';
    script.onload = function () {
      if (window.instgrm && window.instgrm.Embeds) window.instgrm.Embeds.process();
    };
    document.body.appendChild(script);
    altBtn.disabled = true;
    altBtn.textContent = 'Alternate player loading…';
  });

  copyBtn.addEventListener('click', function () {
    var link = window.location.href;
    function done() {
      copiedNote.classList.add('show');
      window.setTimeout(function () { copiedNote.classList.remove('show'); }, 2200);
    }
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(link).then(done, done);
    } else { done(); }
  });
})();
