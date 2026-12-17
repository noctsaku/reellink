/* ReelLink — home screen logic. */
(function () {
  'use strict';
  var P = window.ReelLinkParse;
  var STORAGE_KEY = 'reellink.recents.v1';
  var MAX_RECENTS = 20;

  var form = document.getElementById('link-form');
  var input = document.getElementById('ig-url');
  var pasteBtn = document.getElementById('paste-btn');
  var errorBox = document.getElementById('error');
  var resultBox = document.getElementById('result');
  var resultInput = document.getElementById('share-link');
  var copyBtn = document.getElementById('copy-btn');
  var whatsappBtn = document.getElementById('whatsapp-btn');
  var previewBtn = document.getElementById('preview-btn');
  var copiedNote = document.getElementById('copied-note');
  var recentsList = document.getElementById('recents-list');
  var clearBtn = document.getElementById('clear-recents');

  var currentLink = '';

  function appBaseUrl() {
    var href = window.location.href.split('#')[0].split('?')[0];
    return href.slice(0, href.lastIndexOf('/') + 1);
  }

  function showError(msg) {
    errorBox.textContent = msg;
    errorBox.classList.add('show');
  }
  function hideError() { errorBox.classList.remove('show'); }

  function flashCopied() {
    copiedNote.classList.add('show');
    window.setTimeout(function () { copiedNote.classList.remove('show'); }, 2200);
  }

  function copyText(text, fallbackEl) {
    function done() { flashCopied(); }
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(done, function () { legacyCopy(text, fallbackEl); done(); });
    } else {
      legacyCopy(text, fallbackEl);
      done();
    }
  }

  function legacyCopy(text, el) {
    var ta = el || document.createElement('textarea');
    if (!el) {
      ta.value = text;
      ta.style.position = 'fixed';
      ta.style.opacity = '0';
      document.body.appendChild(ta);
    }
    ta.focus();
    ta.select();
    try { document.execCommand('copy'); } catch (e) { /* user can long-press copy */ }
    if (!el) document.body.removeChild(ta);
  }

  function loadRecents() {
    try {
      var raw = window.localStorage.getItem(STORAGE_KEY);
      var list = raw ? JSON.parse(raw) : [];
      return Array.isArray(list) ? list : [];
    } catch (e) { return []; }
  }

  function saveRecents(list) {
    try { window.localStorage.setItem(STORAGE_KEY, JSON.stringify(list)); } catch (e) { /* storage unavailable */ }
  }

  function addRecent(parsed, shareLink) {
    var list = loadRecents().filter(function (r) { return !(r.code === parsed.code && r.type === parsed.type); });
    list.unshift({ code: parsed.code, type: parsed.type, link: shareLink, at: Date.now() });
    saveRecents(list.slice(0, MAX_RECENTS));
    renderRecents();
  }

  function typeLabel(type) {
    return type === 'p' ? 'Post' : type === 'tv' ? 'Video' : 'Reel';
  }

  function timeAgo(ts) {
    var s = Math.floor((Date.now() - ts) / 1000);
    if (s < 60) return 'just now';
    var m = Math.floor(s / 60);
    if (m < 60) return m + ' min ago';
    var h = Math.floor(m / 60);
    if (h < 24) return h + ' hr ago';
    var d = Math.floor(h / 24);
    return d + (d === 1 ? ' day ago' : ' days ago');
  }

  function renderRecents() {
    var list = loadRecents();
    recentsList.innerHTML = '';
    clearBtn.style.display = list.length ? '' : 'none';
    if (!list.length) {
      var empty = document.createElement('p');
      empty.className = 'empty-note';
      empty.textContent = 'Links you make will appear here, so you can copy them again later.';
      recentsList.appendChild(empty);
      return;
    }
    list.forEach(function (r, idx) {
      var item = document.createElement('div');
      item.className = 'recent-item';

      var meta = document.createElement('div');
      meta.className = 'recent-meta';
      var code = document.createElement('div');
      code.className = 'recent-code';
      code.textContent = typeLabel(r.type) + ' · ' + r.code;
      var sub = document.createElement('div');
      sub.className = 'recent-sub';
      sub.textContent = timeAgo(r.at);
      meta.appendChild(code);
      meta.appendChild(sub);

      var actions = document.createElement('div');
      actions.className = 'recent-actions';

      var copy = document.createElement('button');
      copy.type = 'button';
      copy.className = 'icon-btn';
      copy.textContent = 'Copy';
      copy.addEventListener('click', function () { copyText(r.link); });

      var open = document.createElement('a');
      open.className = 'icon-btn';
      open.style.textDecoration = 'none';
      open.style.display = 'inline-flex';
      open.style.alignItems = 'center';
      open.href = r.link;
      open.textContent = 'Open';

      var del = document.createElement('button');
      del.type = 'button';
      del.className = 'icon-btn';
      del.textContent = '✕';
      del.setAttribute('aria-label', 'Remove this link');
      del.addEventListener('click', function () {
        var next = loadRecents();
        next.splice(idx, 1);
        saveRecents(next);
        renderRecents();
      });

      actions.appendChild(copy);
      actions.appendChild(open);
      actions.appendChild(del);
      item.appendChild(meta);
      item.appendChild(actions);
      recentsList.appendChild(item);
    });
  }

  var playerBox = document.getElementById('player-box');
  var playerIframe = document.getElementById('player-iframe');
  var playerCrop = playerBox ? playerBox.querySelector('.player-frame') : null;

  /* Clean-player cover (same approach as the watch page): scale the embed
     so the video covers the frame and Instagram's white footer falls below
     the crop. Height comes from the embed's postMessage when available. */
  var homeEmbedHeight = 0;
  var homeParsed = null;
  function applyHomeCover() {
    if (!playerCrop || !homeParsed) return;
    var stageH = playerCrop.clientHeight;
    var stageW = playerCrop.clientWidth;
    if (!stageH || !stageW) return;
    var HEADER_PX = 54;
    var FOOTER_PX = homeParsed.type === 'p' ? 300 : 230;
    var aspect = homeParsed.type === 'p' ? 1 : 16 / 9;
    var boxAspect = homeParsed.type === 'p' ? 1.0 : 1.25;
    var videoH = stageW * boxAspect;
    var intrinsic = videoH + HEADER_PX + FOOTER_PX;
    if (homeEmbedHeight && homeEmbedHeight > 200 && homeEmbedHeight < intrinsic + 40) {
      videoH = Math.min(videoH, homeEmbedHeight - HEADER_PX - FOOTER_PX);
    }
    if (videoH < 50) videoH = stageW * boxAspect;
    var scale = ((stageH + HEADER_PX) / videoH) * 1.02;
    if (scale < 1) scale = 1;
    if (scale > 2.4) scale = 2.4;
    playerIframe.style.height = homeEmbedHeight ? homeEmbedHeight + 'px' : 'calc(100% + ' + (HEADER_PX + FOOTER_PX + 200) + 'px)';
    playerIframe.style.transformOrigin = '50% 0';
    playerIframe.style.transform = 'translateY(' + (-HEADER_PX * scale) + 'px) scale(' + scale + ')';
  }
  window.addEventListener('message', function (e) {
    if (!e.origin || e.origin.indexOf('instagram.com') === -1) return;
    var h = 0;
    try {
      var d = typeof e.data === 'string' ? JSON.parse(e.data) : e.data;
      if (d && typeof d.height === 'number') h = d.height;
      else if (typeof d === 'number') h = d;
    } catch (err) { /* ignore */ }
    if (h > 100) { homeEmbedHeight = h; applyHomeCover(); }
  });
  if (playerIframe) {
    playerIframe.addEventListener('load', function () {
      applyHomeCover();
      window.setTimeout(applyHomeCover, 1200);
      window.setTimeout(applyHomeCover, 3000);
    });
  }
  window.addEventListener('resize', applyHomeCover);

  function makeLink() {
    hideError();
    var parsed = P.parseInstagramUrl(input.value);
    if (!parsed.ok) {
      showError(parsed.error);
      resultBox.classList.remove('show');
      playerBox.hidden = true;
      playerIframe.removeAttribute('src');
      return;
    }
    currentLink = P.buildShareLink(appBaseUrl(), parsed);
    resultInput.value = currentLink;
    whatsappBtn.href = 'https://wa.me/?text=' + encodeURIComponent('Watch this video: ' + currentLink);
    previewBtn.href = currentLink;
    resultBox.classList.add('show');
    // Paste-and-watch: play the video right here on the home page.
    homeParsed = parsed;
    homeEmbedHeight = 0;
    playerIframe.src = parsed.embedUrl;
    playerBox.hidden = false;
    applyHomeCover();
    addRecent(parsed, currentLink);
    playerBox.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
  }

  form.addEventListener('submit', function (ev) {
    ev.preventDefault();
    makeLink();
  });

  input.addEventListener('paste', function () {
    window.setTimeout(makeLink, 60);
  });

  pasteBtn.addEventListener('click', function () {
    if (navigator.clipboard && navigator.clipboard.readText) {
      navigator.clipboard.readText().then(function (text) {
        if (text) { input.value = text.trim(); makeLink(); }
        else input.focus();
      }, function () { input.focus(); });
    } else {
      input.focus();
    }
  });

  copyBtn.addEventListener('click', function () { copyText(currentLink, resultInput); });
  resultInput.addEventListener('click', function () { resultInput.select(); });

  clearBtn.addEventListener('click', function () {
    saveRecents([]);
    renderRecents();
  });

  renderRecents();
})();
