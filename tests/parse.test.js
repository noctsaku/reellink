/* ReelLink tests — run with: node --test */
'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const P = require('../assets/parse.js');

const CODE = 'CxYz123AbC-_';

test('parses a standard reel URL', () => {
  const r = P.parseInstagramUrl(`https://www.instagram.com/reel/${CODE}/`);
  assert.equal(r.ok, true);
  assert.equal(r.code, CODE);
  assert.equal(r.type, 'reel');
  assert.equal(r.canonical, `https://www.instagram.com/reel/${CODE}/`);
  assert.equal(r.embedUrl, `https://www.instagram.com/reel/${CODE}/embed/`);
});

test('parses a reel URL with tracking params', () => {
  const r = P.parseInstagramUrl(`https://www.instagram.com/reel/${CODE}/?igsh=MWx4abcd1234&utm_source=ig_web_copy_link`);
  assert.equal(r.ok, true);
  assert.equal(r.code, CODE);
  assert.equal(r.type, 'reel');
});

test('parses /reels/ plural URLs as reels', () => {
  const r = P.parseInstagramUrl(`https://www.instagram.com/reels/${CODE}/`);
  assert.equal(r.ok, true);
  assert.equal(r.type, 'reel');
});

test('parses a post URL', () => {
  const r = P.parseInstagramUrl(`https://www.instagram.com/p/${CODE}/`);
  assert.equal(r.ok, true);
  assert.equal(r.type, 'p');
  assert.equal(r.embedUrl, `https://www.instagram.com/p/${CODE}/embed/`);
});

test('parses a tv URL', () => {
  const r = P.parseInstagramUrl(`https://www.instagram.com/tv/${CODE}/`);
  assert.equal(r.ok, true);
  assert.equal(r.type, 'tv');
  assert.equal(r.embedUrl, `https://www.instagram.com/tv/${CODE}/embed/`);
});

test('parses username-prefixed reel URLs', () => {
  const r = P.parseInstagramUrl(`https://www.instagram.com/some.creator/reel/${CODE}/`);
  assert.equal(r.ok, true);
  assert.equal(r.code, CODE);
  assert.equal(r.type, 'reel');
});

test('parses URLs without protocol and without www', () => {
  const r = P.parseInstagramUrl(`instagram.com/reel/${CODE}`);
  assert.equal(r.ok, true);
  assert.equal(r.code, CODE);
});

test('parses mobile host URLs', () => {
  const r = P.parseInstagramUrl(`https://m.instagram.com/reel/${CODE}/`);
  assert.equal(r.ok, true);
  assert.equal(r.code, CODE);
});

test('parses instagr.am short-domain URLs', () => {
  const r = P.parseInstagramUrl(`https://instagr.am/p/${CODE}/`);
  assert.equal(r.ok, true);
  assert.equal(r.type, 'p');
});

test('trims surrounding whitespace and newlines', () => {
  const r = P.parseInstagramUrl(`  \nhttps://www.instagram.com/reel/${CODE}/\n `);
  assert.equal(r.ok, true);
  assert.equal(r.code, CODE);
});

test('accepts a bare shortcode as a reel', () => {
  const r = P.parseInstagramUrl(CODE);
  assert.equal(r.ok, true);
  assert.equal(r.code, CODE);
  assert.equal(r.type, 'reel');
});

test('rejects empty input', () => {
  assert.equal(P.parseInstagramUrl('').ok, false);
  assert.equal(P.parseInstagramUrl('   ').ok, false);
  assert.equal(P.parseInstagramUrl(null).ok, false);
  assert.equal(P.parseInstagramUrl(undefined).ok, false);
});

test('rejects non-Instagram domains', () => {
  assert.equal(P.parseInstagramUrl(`https://www.youtube.com/watch?v=${CODE}`).ok, false);
  assert.equal(P.parseInstagramUrl(`https://example.com/reel/${CODE}/`).ok, false);
  assert.equal(P.parseInstagramUrl(`https://instagram.com.evil.example/reel/${CODE}/`).ok, false);
});

test('rejects profile URLs with a helpful error', () => {
  const r = P.parseInstagramUrl('https://www.instagram.com/some.creator/');
  assert.equal(r.ok, false);
  assert.match(r.error, /no video/i);
});

test('rejects stories with a specific error', () => {
  const r = P.parseInstagramUrl('https://www.instagram.com/stories/some.creator/1234567890/');
  assert.equal(r.ok, false);
  assert.match(r.error, /Stories/i);
});

test('rejects a reel URL with an invalid code', () => {
  assert.equal(P.parseInstagramUrl('https://www.instagram.com/reel/ab/').ok, false);
  assert.equal(P.parseInstagramUrl('https://www.instagram.com/reel/has space here/').ok, false);
  assert.equal(P.parseInstagramUrl('https://www.instagram.com/reel/').ok, false);
});

test('rejects garbage text', () => {
  assert.equal(P.parseInstagramUrl('hello world this is not a link').ok, false);
  assert.equal(P.parseInstagramUrl('http://').ok, false);
});

test('buildShareLink makes a watch URL for reels', () => {
  const link = P.buildShareLink('https://noctsaku.github.io/reellink/', { code: CODE, type: 'reel' });
  assert.equal(link, `https://noctsaku.github.io/reellink/watch.html?v=${CODE}`);
});

test('buildShareLink includes the type for posts and tv', () => {
  assert.equal(
    P.buildShareLink('https://example.com/app/', { code: CODE, type: 'p' }),
    `https://example.com/app/watch.html?v=${CODE}&t=p`
  );
  assert.equal(
    P.buildShareLink('https://example.com/app', { code: CODE, type: 'tv' }),
    `https://example.com/app/watch.html?v=${CODE}&t=tv`
  );
});

test('parseWatchParams reads reel links', () => {
  const r = P.parseWatchParams(`?v=${CODE}`);
  assert.equal(r.ok, true);
  assert.equal(r.type, 'reel');
  assert.equal(r.embedUrl, `https://www.instagram.com/reel/${CODE}/embed/`);
});

test('parseWatchParams reads typed links and rejects bad ones', () => {
  assert.equal(P.parseWatchParams(`?v=${CODE}&t=p`).type, 'p');
  assert.equal(P.parseWatchParams(`?v=${CODE}&t=tv`).type, 'tv');
  assert.equal(P.parseWatchParams(`?v=${CODE}&t=bogus`).type, 'reel');
  assert.equal(P.parseWatchParams('').ok, false);
  assert.equal(P.parseWatchParams('?v=').ok, false);
  assert.equal(P.parseWatchParams('?v=<script>').ok, false);
});

test('share link round-trips through parseWatchParams', () => {
  const parsed = P.parseInstagramUrl(`https://www.instagram.com/p/${CODE}/?igsh=xyz`);
  const link = P.buildShareLink('https://noctsaku.github.io/reellink/', parsed);
  const search = link.slice(link.indexOf('?'));
  const back = P.parseWatchParams(search);
  assert.equal(back.ok, true);
  assert.equal(back.code, CODE);
  assert.equal(back.type, 'p');
});

test('isValidCode enforces the shortcode charset', () => {
  assert.equal(P.isValidCode(CODE), true);
  assert.equal(P.isValidCode('abc'), false);
  assert.equal(P.isValidCode('has space'), false);
  assert.equal(P.isValidCode('a'.repeat(31)), false);
  assert.equal(P.isValidCode(12345), false);
});
