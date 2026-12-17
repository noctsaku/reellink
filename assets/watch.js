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

  /* Clean-player cover: Instagram's embed caps the video height, which can
     leave its white likes/comments footer inside the stage. We learn the
     embed's real content height from its postMessage (or estimate it), then
     scale the iframe so the video itself covers the whole stage and the
     footer falls below the crop. */
  var stageEl = document.querySelector('.stage');
  var HEADER_PX = 54;
  var FOOTER_PX = parsed.type === 'p' ? 300 : 230;
  var embedHeight = 0;
  var videoAspect = parsed.type === 'p' ? 1 : 16 / 9; // height / width
  function applyCover() {
    var stageH = stageEl.clientHeight;
    var stageW = stageEl.clientWidth;
    if (!stageH || !stageW) return;
    /* Instagram's embed renders reels in a 4:5 video box (the 9:16 video is
       letterboxed inside it) and reports the iframe's full height back, so
       model the box height directly and only accept a reported height when
       it is smaller than the intrinsic content height. */
    var boxAspect = parsed.type === 'p' ? 1.0 : 1.25;
    var videoH = stageW * boxAspect;
    var intrinsic = videoH + HEADER_PX + FOOTER_PX;
    if (embedHeight && embedHeight > 200 && embedHeight < intrinsic + 40) {
      videoH = Math.min(videoH, embedHeight - HEADER_PX - FOOTER_PX);
    }
    if (videoH < 50) videoH = stageW * boxAspect;
    var scale = ((stageH + HEADER_PX) / videoH) * 1.02;
    if (scale < 1) scale = 1;
    if (scale > 2.4) scale = 2.4;
    frame.style.height = embedHeight ? embedHeight + 'px' : 'calc(100% + ' + (HEADER_PX + FOOTER_PX + 200) + 'px)';
    frame.style.transformOrigin = '50% 0';
    frame.style.transform = 'translateY(' + (-HEADER_PX * scale) + 'px) scale(' + scale + ')';
  }
  window.addEventListener('message', function (e) {
    if (!e.origin || e.origin.indexOf('instagram.com') === -1) return;
    var h = 0;
    try {
      var d = typeof e.data === 'string' ? JSON.parse(e.data) : e.data;
      if (d && typeof d.height === 'number') h = d.height;
      else if (typeof d === 'number') h = d;
    } catch (err) { /* not our message */ }
    if (h > 100) { embedHeight = h; applyCover(); }
  });
  frame.addEventListener('load', function () {
    applyCover();
    window.setTimeout(applyCover, 1200);
    window.setTimeout(applyCover, 3000);
  });
  window.addEventListener('resize', applyCover);
  document.addEventListener('fullscreenchange', function () { window.setTimeout(applyCover, 150); });
  applyCover();
  whatsappBtn.href = 'https://wa.me/?text=' + encodeURIComponent('Watch this video: ' + window.location.href);

  /* Instagram-style creator tag: just the username, bottom-left over the
     video, so it feels like watching a reel. Username comes from the link
     (&u=) when known; otherwise it is resolved via Instagram oEmbed. */
  var creatorEl = document.getElementById('creator');
  var creatorAvatar = document.getElementById('creator-avatar');
  var creatorName = document.getElementById('creator-name');
  var captionEl = document.getElementById('caption');
  function showCreator(username) {
    if (!username) return;
    creatorName.textContent = '@' + username;
    creatorAvatar.textContent = username.charAt(0).toUpperCase();
    creatorEl.hidden = false;
  }
  function showCaption(text) {
    if (!text) return;
    var clean = String(text).replace(/\s+/g, ' ').trim();
    if (!clean) return;
    captionEl.textContent = clean.length > 140 ? clean.slice(0, 140) + '…' : clean;
    captionEl.hidden = false;
  }
  if (parsed.username) showCreator(parsed.username);
  /* Real metadata (author + caption) via Instagram oEmbed. Like/comment
     counts are not exposed publicly, so none are shown — no fake numbers. */
  var cbName = 'reellinkOembed' + Date.now();
  window[cbName] = function (data) {
    try {
      if (data) {
        if (data.author_name) showCreator(data.author_name);
        if (data.title) showCaption(data.title);
        if (data.thumbnail_width && data.thumbnail_height) {
          videoAspect = data.thumbnail_height / data.thumbnail_width;
          stageEl.style.aspectRatio = data.thumbnail_width + ' / ' + data.thumbnail_height;
          applyCover();
        }
      }
    } catch (e) { /* keep hidden */ }
    delete window[cbName];
  };
  var s = document.createElement('script');
  s.src = 'https://api.instagram.com/oembed/?url=' + encodeURIComponent(parsed.canonical) + '&callback=' + cbName;
  s.onerror = function () { delete window[cbName]; };
  document.body.appendChild(s);

  /* Transparent Instagram-style action rail. */
  var likeBtn = document.getElementById('like-btn');
  var LIKES_KEY = 'reellink.likes.v1';
  function loadLikes() {
    try { return JSON.parse(window.localStorage.getItem(LIKES_KEY) || '[]'); } catch (e) { return []; }
  }
  function renderLike() {
    var liked = loadLikes().indexOf(parsed.code) !== -1;
    likeBtn.classList.toggle('liked', liked);
    likeBtn.querySelector('span').textContent = liked ? 'Liked' : 'Like';
  }
  likeBtn.addEventListener('click', function () {
    var likes = loadLikes();
    var idx = likes.indexOf(parsed.code);
    if (idx === -1) likes.push(parsed.code); else likes.splice(idx, 1);
    try { window.localStorage.setItem(LIKES_KEY, JSON.stringify(likes)); } catch (e) { /* ignore */ }
    renderLike();
  });
  renderLike();

  var commentNote = document.getElementById('comment-note');
  document.getElementById('comment-original').href = parsed.canonical;
  document.getElementById('comment-btn').addEventListener('click', function () {
    commentNote.hidden = !commentNote.hidden;
  });
  document.getElementById('comment-close').addEventListener('click', function () {
    commentNote.hidden = true;
  });

  document.getElementById('share-btn').addEventListener('click', function () {
    var link = window.location.href;
    if (navigator.share) {
      navigator.share({ title: 'Watch this video', text: 'Watch this video: ' + link, url: link }).catch(function () { /* dismissed */ });
    } else if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(link).then(function () {
        copiedNote.classList.add('show');
        window.setTimeout(function () { copiedNote.classList.remove('show'); }, 2200);
      });
    }
  });

  var loaded = false;
  frame.addEventListener('load', function () {
    loaded = true;
    loading.classList.add('hide');
  });

  /* If the embed stays blank (private/removed/blocked), say so plainly. */
  window.setTimeout(function () {
    if (!loaded) {
      loading.classList.add('hide');
      fallback.classList.add('show');
    }
  }, 12000);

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
