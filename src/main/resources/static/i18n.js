/*
 * Middleware Hub - minimal front-end i18n runtime.
 * Dictionaries live in /i18n/<locale>.json. No external dependencies.
 * Usage: await I18n.load(); I18n.t('key', {name: 'value'}); I18n.applyStatic();
 */
const I18n = (() => {
  const SUPPORTED = ['zh-CN', 'en-US'];
  const STORAGE_KEY = 'mwhub.lang';
  let lang = 'en-US';
  let dict = {};

  function detect() {
    try {
      const q = new URLSearchParams(location.search).get('lang');
      if (q && SUPPORTED.includes(q)) return q;
    } catch (e) { /* ignore */ }
    try {
      const saved = localStorage.getItem(STORAGE_KEY);
      if (saved && SUPPORTED.includes(saved)) return saved;
    } catch (e) { /* private mode */ }
    const nav = (navigator.language || '').toLowerCase();
    return nav.startsWith('zh') ? 'zh-CN' : 'en-US';
  }

  async function load(next) {
    lang = SUPPORTED.includes(next) ? next : detect();
    const res = await fetch('/i18n/' + lang + '.json', { cache: 'no-cache' });
    if (!res.ok) throw new Error('i18n: failed to load ' + lang);
    dict = await res.json();
    document.documentElement.lang = lang;
    document.documentElement.dataset.lang = lang;
    return lang;
  }

  function t(key, vars) {
    let s = dict[key];
    if (s === undefined) return key;
    if (vars) {
      for (const k of Object.keys(vars)) s = s.split('{' + k + '}').join(vars[k]);
    }
    return s;
  }

  function applyStatic(root) {
    const scope = root || document;
    scope.querySelectorAll('[data-i18n]').forEach(el => { el.textContent = t(el.dataset.i18n); });
    scope.querySelectorAll('[data-i18n-placeholder]').forEach(el => { el.placeholder = t(el.dataset.i18nPlaceholder); });
    scope.querySelectorAll('[data-i18n-title]').forEach(el => { el.title = t(el.dataset.i18nTitle); });
  }

  async function setLang(next) {
    await load(next);
    try { localStorage.setItem(STORAGE_KEY, lang); } catch (e) { /* ignore */ }
    applyStatic();
    document.dispatchEvent(new CustomEvent('mwhub:lang'));
    return lang;
  }

  function toggle() { return setLang(lang === 'zh-CN' ? 'en-US' : 'zh-CN'); }

  return { load, t, applyStatic, setLang, toggle, supported: SUPPORTED, get lang() { return lang; } };
})();
