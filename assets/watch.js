/* ReelLink — watch page: clean full-screen player.
   The video plays through Instagram's official embed, cropped so only
   the video shows — no Instagram header, likes, or comments. */
(function () {
  'use strict';
  var P = window.ReelLinkParse;

  var stageWrap = document.getElementById('stage-wrap');
  var stage = document.getElementById('stage');
  var frame = document.getElementById('player-frame');
  var loading = document.getElementById('player-loading');
  var fallback = document.getElementById('fallback');
  var broken = document.getElementById('broken');
  var originalBtn = document.getElementById('original-btn');
  var copyBtn = document.getElementById('copy-btn');
  var whatsappBtn = document.getElementById('whatsapp-btn');
  var copiedNote = document.getElementById('copied-note');
  var fsBtn = document.getElementById('fs-btn');

  var parsed = P.parseWatchParams(window.location.search);

  if (!parsed.ok) {
    stageWrap.style.display = 'none';
    broken.classList.add('show');
    return;
  }

  /* Fit the stage to the video's shape. */
  stage.className = 'stage stage-' + (parsed.type === 'p' ? 'post' : parsed.type === 'tv' ? 'tv' : 'reel');

  frame.src = parsed.embedUrl;
  originalBtn.href = parsed.canonical;
  whatsappBtn.href = 'https://wa.me/?text=' + encodeURIComponent('Watch this video: ' + window.location.href);

  var loaded = false;
  frame.addEventListener('load', function () {
    loaded = true;
    loading.classList.add('hide');
  });

  /* If the embed stays blank (private/removed/blocked), say so plainly. */
  window.setTimeout(function () {
    if (!loaded) loading.classList.add('hide');
    fallback.classList.add('show');
  }, 7000);

  /* True fullscreen for the stage. */
  fsBtn.addEventListener('click', function () {
    var el = stageWrap;
    if (document.fullscreenElement) {
      document.exitFullscreen();
    } else if (el.requestFullscreen) {
      el.requestFullscreen();
    } else if (el.webkitRequestFullscreen) {
      el.webkitRequestFullscreen();
    }
  });

  /* Alternate player: Instagram's embed.js blockquote method. */
  var altBtn = document.getElementById('alt-player-btn');
  altBtn.addEventListener('click', function () {
    stage.className = 'stage stage-alt';
    stage.innerHTML = '';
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
    stage.appendChild(bq);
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
