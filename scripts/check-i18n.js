#!/usr/bin/env node
/*
 * Verifies that the UI dictionaries in src/main/resources/static/i18n stay in sync:
 *  - every locale has the same key set
 *  - every key referenced from index.html exists
 *  - placeholders like {name} match between locales
 * Exits non-zero on any problem. No dependencies beyond Node.js.
 */
const fs = require('fs');
const path = require('path');

const root = path.resolve(__dirname, '..');
const staticDir = path.join(root, 'src', 'main', 'resources', 'static');
const i18nDir = path.join(staticDir, 'i18n');
const html = fs.readFileSync(path.join(staticDir, 'index.html'), 'utf8');

const locales = fs.readdirSync(i18nDir).filter(f => f.endsWith('.json')).sort();
if (locales.length < 2) {
  console.error('expected at least two locale files in ' + i18nDir);
  process.exit(1);
}
const dicts = {};
for (const f of locales) {
  dicts[f] = JSON.parse(fs.readFileSync(path.join(i18nDir, f), 'utf8'));
}
const reference = locales[0];
const problems = [];

// 1. key sets identical across locales
const refKeys = Object.keys(dicts[reference]);
for (const f of locales.slice(1)) {
  const keys = Object.keys(dicts[f]);
  const missing = refKeys.filter(k => !(k in dicts[f]));
  const extra = keys.filter(k => !(k in dicts[reference]));
  if (missing.length) problems.push(`${f}: missing keys ${missing.join(', ')}`);
  if (extra.length) problems.push(`${f}: extra keys ${extra.join(', ')}`);
}

// 2. placeholders identical across locales
for (const k of refKeys) {
  const vars = s => (s.match(/\{[a-zA-Z]+\}/g) || []).sort().join(',');
  for (const f of locales.slice(1)) {
    if (!(k in dicts[f])) continue;
    if (vars(dicts[reference][k]) !== vars(dicts[f][k])) {
      problems.push(`${f}: placeholder mismatch for ${k}: "${vars(dicts[reference][k])}" vs "${vars(dicts[f][k])}"`);
    }
  }
}

// 3. every key referenced from index.html exists in every locale
const used = new Set();
for (const m of html.matchAll(/\bt\('([a-zA-Z0-9._-]+)'/g)) used.add(m[1]);
for (const m of html.matchAll(/data-i18n(?:-placeholder|-title)?="([^"]+)"/g)) used.add(m[1]);
for (const m of html.matchAll(/\bt\('([a-z]+)\.'\+/g)) {
  // dynamic prefix such as t('status.'+s.status) or t('meta.'+view+'.t')
  const prefix = m[1] + '.';
  for (const k of refKeys) if (k.startsWith(prefix)) used.add(k);
}
for (const k of used) {
  if (k.endsWith('.')) continue; // dynamic prefixes are expanded above
  for (const f of locales) {
    if (!(k in dicts[f])) problems.push(`${f}: key used in index.html is missing: ${k}`);
  }
}

if (problems.length) {
  console.error('i18n check failed:');
  for (const p of problems) console.error('  - ' + p);
  process.exit(1);
}
console.log(`i18n check passed: ${locales.length} locales, ${refKeys.length} keys, ${used.size} referenced`);
