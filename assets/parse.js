/* ReelLink — Instagram URL parsing (shared by the web app and the tests).
   Pure functions, no DOM, no network. Works in browsers and Node. */
(function (global) {
  'use strict';

  var CODE_RE = /^[A-Za-z0-9_-]{5,30}$/;
  var BARE_CODE_RE = /^[A-Za-z0-9_-]{8,20}$/;
  var IG_HOSTS = ['instagram.com', 'www.instagram.com', 'm.instagram.com', 'instagr.am', 'www.instagr.am'];
  var TYPE_SEGMENTS = { reel: 'reel', reels: 'reel', p: 'p', tv: 'tv' };

  function fail(error) { return { ok: false, error: error }; }

  function ok(code, type, username) {
    return {
      ok: true,
      code: code,
      type: type,
      username: username || '',
      canonical: buildCanonicalUrl(code, type),
      embedUrl: buildEmbedUrl(code, type)
    };
  }

  function buildCanonicalUrl(code, type) {
    var seg = type === 'p' ? 'p' : type === 'tv' ? 'tv' : 'reel';
    return 'https://www.instagram.com/' + seg + '/' + code + '/';
  }

  function buildEmbedUrl(code, type) {
    var seg = type === 'p' ? 'p' : type === 'tv' ? 'tv' : 'reel';
    return 'https://www.instagram.com/' + seg + '/' + code + '/embed/';
  }

  function isValidCode(code) {
    return typeof code === 'string' && CODE_RE.test(code);
  }

  /* Parse anything a user might paste:
     - https://www.instagram.com/reel/CxYz123AbC/?igsh=...
     - instagram.com/p/CxYz123AbC
     - https://www.instagram.com/someuser/reel/CxYz123AbC/
     - https://www.instagram.com/tv/CxYz123AbC/
     - a bare shortcode like CxYz123AbC
     Returns { ok:true, code, type, canonical, embedUrl } or { ok:false, error }. */
  function parseInstagramUrl(input) {
    if (typeof input !== 'string') return fail('Paste an Instagram link first.');
    var raw = input.trim();
    if (!raw) return fail('Paste an Instagram link first.');

    // Bare shortcode (no dots, no slashes, no spaces).
    if (BARE_CODE_RE.test(raw)) return ok(raw, 'reel');

    var text = raw;
    if (!/^https?:\/\//i.test(text)) text = 'https://' + text;

    var url;
    try { url = new URL(text); } catch (e) { return fail('That does not look like a valid link.'); }

    var host = url.hostname.toLowerCase();
    if (IG_HOSTS.indexOf(host) === -1) {
      return fail('That is not an Instagram link. Paste a link from instagram.com.');
    }

    var parts = url.pathname.split('/').filter(function (p) { return p.length > 0; });

    if (parts.length && parts[0].toLowerCase() === 'stories') {
      return fail('Stories cannot be shared this way — they need an Instagram login. Use a reel, post, or video link.');
    }

    // Find a type segment (reel/reels/p/tv); it may be preceded by a username.
    for (var i = 0; i < parts.length; i++) {
      var seg = parts[i].toLowerCase();
      if (Object.prototype.hasOwnProperty.call(TYPE_SEGMENTS, seg)) {
        var code = parts[i + 1] || '';
        if (!isValidCode(code)) return fail('That link is missing its video code. Copy the full link from Instagram and try again.');
        var username = '';
        if (i > 0 && /^[A-Za-z0-9._]{1,30}$/.test(parts[i - 1])) username = parts[i - 1];
        return ok(code, TYPE_SEGMENTS[seg], username);
      }
    }

    return fail('That Instagram link has no video in it. Open the reel or video in Instagram, tap Share → Copy link, and paste that.');
  }

  /* Build the ReelLink share URL for a parsed link.
     baseUrl is the app folder URL, e.g. "https://noctsaku.github.io/reellink/". */
  function buildShareLink(baseUrl, parsed) {
    var base = String(baseUrl || '');
    if (base && base.slice(-1) !== '/') base += '/';
    var link = base + 'watch.html?v=' + encodeURIComponent(parsed.code);
    if (parsed.type && parsed.type !== 'reel') link += '&t=' + encodeURIComponent(parsed.type);
    if (parsed.username) link += '&u=' + encodeURIComponent(parsed.username);
    return link;
  }

  /* Validate watch-page query params (?v=CODE&t=reel|p|tv&u=username). */
  function parseWatchParams(search) {
    var params;
    try { params = new URLSearchParams(search || ''); } catch (e) { return fail('This link looks broken.'); }
    var code = params.get('v') || '';
    var t = (params.get('t') || 'reel').toLowerCase();
    var u = params.get('u') || '';
    if (!isValidCode(code)) return fail('This link is missing its video code.');
    if (t !== 'reel' && t !== 'p' && t !== 'tv') t = 'reel';
    if (!/^[A-Za-z0-9._]{1,30}$/.test(u)) u = '';
    return ok(code, t, u);
  }

  var api = {
    parseInstagramUrl: parseInstagramUrl,
    buildShareLink: buildShareLink,
    buildCanonicalUrl: buildCanonicalUrl,
    buildEmbedUrl: buildEmbedUrl,
    parseWatchParams: parseWatchParams,
    isValidCode: isValidCode
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  global.ReelLinkParse = api;
})(typeof window !== 'undefined' ? window : globalThis);
