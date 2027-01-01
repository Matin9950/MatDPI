#!/usr/bin/env node
'use strict';

/*
 * MatVpn ships Persian (fa-IR) only. The canonical strings live in
 * res/values-fa/strings.xml and are mirrored to res/values/strings.xml so
 * Persian is also the fallback on devices whose system language differs.
 * This check intentionally has no dependency on the removed desktop locale
 * catalogue or on generated translations from the former upstream project.
 */
const fs = require('fs');
const path = require('path');
const root = path.join(__dirname, '..', 'app', 'src', 'main', 'res');
const read = (p) => fs.readFileSync(path.join(root, p), 'utf8');
const normalize = (s) => s.replace(/<!--.*?-->/gs, '').trim();
const errors = [];
if (normalize(read('values/strings.xml')) !== normalize(read('values-fa/strings.xml'))) {
  errors.push('default strings must match Persian (fa-IR)');
}
const languages = read('values/languages.xml');
if (!/<item>fa-IR<\/item>/.test(languages) || (languages.match(/<item>/g) || []).length !== 2) {
  errors.push('language_tags and language_names must contain Persian only');
}
const config = read('xml/locales_config.xml');
if (!/<locale android:name="fa-IR"\s*\/>/.test(config) || (config.match(/<locale /g) || []).length !== 1) {
  errors.push('locale config must contain fa-IR only');
}
const stale = fs.readdirSync(root).filter((d) => /^values-[a-z]{2,3}$/.test(d) && d !== 'values-fa');
if (stale.length) errors.push('remove non-Persian resource folders: ' + stale.join(', '));
if (errors.length) {
  console.error('[strings] ' + errors.join('; '));
  process.exit(1);
}
console.log('[strings] Persian-only resources are consistent');
