/* يعمل الموقع دون اتصال بعد أول زيارة.
   الشبكة أولا كي تصل التحديثات فورا، والنسخة المحفوظة عند انقطاعها. */
const CACHE = 'qanun-v4';
const SHELL = ['./', 'index.html', 'assets/style.css', 'assets/laws.js', 'assets/app.js',
  'assets/fonts/vazirmatn-arabic-400.woff2', 'assets/fonts/vazirmatn-arabic-600.woff2', 'assets/fonts/vazirmatn-arabic-700.woff2', 'assets/fonts/vazirmatn-latin-400.woff2', 'assets/fonts/vazirmatn-latin-600.woff2', 'assets/fonts/vazirmatn-latin-700.woff2', 'assets/icons/icon-192.png'];
self.addEventListener('install', e => e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting())));
self.addEventListener('activate', e => e.waitUntil(caches.keys().then(k => Promise.all(k.filter(n => n !== CACHE).map(n => caches.delete(n)))).then(() => self.clients.claim())));
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url);
  if (e.request.method !== 'GET' || u.origin !== location.origin || e.request.headers.has('range')) return;
  e.respondWith(fetch(e.request).then(r => {
    if (r.ok && r.status === 200) { const copy = r.clone(); caches.open(CACHE).then(c => c.put(e.request, copy)); }
    return r;
  }).catch(() => caches.match(e.request, { ignoreSearch: true }).then(r => r || (e.request.mode === 'navigate' ? caches.match('index.html') : Response.error()))));
});
