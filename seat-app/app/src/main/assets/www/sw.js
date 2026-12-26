// SEAT - Production Offline Service Worker (v118)
const CACHE_NAME = 'aerodrive-3d-offline-v118';

const CORE_ASSETS = [
  '/api/kiosk',
  '/manifest.json',
  '/icon.svg',
  '/pwa-192x192.png',
  '/pwa-512x512.png',
  '/pwa-maskable-512x512.png',
  '/apple-touch-icon.png',
  '/decoders/draco/draco_wasm_wrapper.js',
  '/decoders/draco/draco_decoder.wasm',
  '/decoders/draco/draco_decoder.js',
  '/decoders/basis/basis_transcoder.js',
  '/decoders/basis/basis_transcoder.wasm',
];

const MODEL_ASSETS = [
  '/models/ibiza_plates_IBIZA.glb',
  '/models/gt_sports_coupe.glb',
  '/models/formula_concept.glb',
  '/wallpapers/ios27/WallpaperHero-Dark.jpg',
  '/wallpapers/ios27/WallpaperHero-Light.jpg',
  '/wallpapers/ios27/WallpaperRed-Dark.jpg',
  '/wallpapers/ios27/WallpaperRed-Light.jpg',
  '/wallpapers/ios27/WallpaperBlue-Dark.jpg',
  '/wallpapers/ios27/WallpaperBlue-Light.jpg',
  '/wallpapers/ios27/WallpaperDarkBlue-Dark.jpg',
  '/wallpapers/ios27/WallpaperDarkBlue-Light.jpg',
  '/wallpapers/ios27/WallpaperTeal-Dark.jpg',
  '/wallpapers/ios27/WallpaperTeal-Light.jpg',
  '/wallpapers/ios27/WallpaperPurple-Dark.jpg',
  '/wallpapers/ios27/WallpaperPurple-Light.jpg',
  '/wallpapers/ios27/WallpaperGreen-Dark.jpg',
  '/wallpapers/ios27/WallpaperGreen-Light.jpg',
  '/wallpapers/ios27/WallpaperGrey-Dark.jpg',
  '/wallpapers/ios27/WallpaperGrey-Light.jpg',
  '/wallpapers/ios27/WallpaperBrown-Dark.jpg',
  '/wallpapers/ios27/WallpaperBrown-Light.jpg',
];

function isValidAeroDriveHtmlText(htmlText) {
  if (!htmlText || typeof htmlText !== 'string') return false;
  return (
    htmlText.includes('AERODRIVE_KIOSK_READY') ||
    (htmlText.includes('id="root"') &&
      htmlText.includes('AeroDrive') &&
      !htmlText.includes('aistudio.google.com/app/Prompts'))
  );
}

async function toCleanResponse(res, fallbackContentType) {
  if (!res) return null;
  try {
    const ct = (res.headers.get('content-type') || fallbackContentType || '').toLowerCase();
    if (ct.includes('text/html')) {
      const htmlText = await res.clone().text();
      // Never cache an AI Studio proxy login redirect or hotspot captive portal page over our app
      if (!isValidAeroDriveHtmlText(htmlText)) {
        return null;
      }
      return new Response(htmlText, {
        status: 200,
        statusText: 'OK',
        headers: {
          'Content-Type': 'text/html; charset=utf-8',
          'Cache-Control': 'public, max-age=31536000',
        },
      });
    }

    const blob = await res.blob();
    const headers = new Headers();
    const rawCt = res.headers.get('content-type') || fallbackContentType;
    if (rawCt) headers.set('Content-Type', rawCt);
    headers.set('Cache-Control', 'public, max-age=31536000');
    return new Response(blob, {
      status: 200,
      statusText: 'OK',
      headers,
    });
  } catch {
    return null;
  }
}

async function putDualKey(cache, urlStr, response) {
  try {
    const u = new URL(urlStr, self.location.origin);
    const clean = await toCleanResponse(response);
    if (!clean) return null;
    await cache.put(u.href, clean.clone());
    await cache.put(u.pathname, clean.clone());
    if (
      u.pathname === '/' ||
      u.pathname === '/index.html' ||
      u.pathname === '/api/kiosk'
    ) {
      await cache.put('/', clean.clone());
      await cache.put('/index.html', clean.clone());
      await cache.put('/api/kiosk', clean.clone());
      await cache.put('/api/kiosk?__storage_access_granted=1', clean.clone());
      await cache.put('/?__storage_access_granted=1', clean.clone());
    }
    return clean;
  } catch {
    return null;
  }
}

async function precacheShellAndBundles(cache, extraUrls = []) {
  // First verify we have an actual authenticated connection to the AeroDrive backend
  let manifestUrls = [];
  try {
    const res = await fetch('/api/offline-manifest', {
      cache: 'no-store',
      credentials: 'include',
    });
    if (!res || !res.ok) return;
    const ct = (res.headers.get('content-type') || '').toLowerCase();
    if (!ct.includes('application/json')) return;
    const data = await res.json();
    if (!data || !Array.isArray(data.urls) || !data.urls.includes('/manifest.json')) return;
    manifestUrls = data.urls;
  } catch {
    // Offline or proxy session expired — preserve existing CacheStorage untouched
    return;
  }

  const urlsToFetch = new Set([...CORE_ASSETS, ...manifestUrls, ...extraUrls]);
  // Fetch /api/kiosk as the canonical self-contained HTML source rather than /index.html
  urlsToFetch.delete('/');
  urlsToFetch.delete('/index.html');
  urlsToFetch.add('/api/kiosk');

  await Promise.allSettled(
    Array.from(urlsToFetch).map(async (item) => {
      try {
        const u = new URL(item, self.location.origin);
        const res = await fetch(u.href, { cache: 'reload', credentials: 'include' });
        if (res && res.status === 200 && !res.redirected) {
          await putDualKey(cache, u.href, res);
        }
      } catch {
        // ignore individual fetch error
      }
    })
  );
}

self.addEventListener('install', (event) => {
  // Activate immediately in <10ms without blocking installation on slow network downloads
  self.skipWaiting();
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => {
      // Background non-blocking warm-up
      precacheShellAndBundles(cache, MODEL_ASSETS).catch(() => {});
    })
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    (async () => {
      await self.clients.claim();
      try {
        const cache = await caches.open(CACHE_NAME);
        await precacheShellAndBundles(cache, MODEL_ASSETS);
        const cachedKiosk = await cache.match('/api/kiosk', { ignoreVary: true });
        if (cachedKiosk) {
          const keys = await caches.keys();
          await Promise.all(
            keys
              .filter((k) => k.startsWith('aerodrive-3d-offline-') && k !== CACHE_NAME)
              .map((k) => caches.delete(k))
          );
          const clients = await self.clients.matchAll({ type: 'window' });
          for (const client of clients) {
            client.postMessage({ type: 'AERODRIVE_UPDATED', version: CACHE_NAME });
          }
        }
      } catch {}
    })()
  );
});

self.addEventListener('message', (event) => {
  if (event.data && event.data.type === 'CACHE_URLS') {
    const urls = Array.isArray(event.data.urls) ? event.data.urls : [];
    event.waitUntil(
      caches.open(CACHE_NAME).then(async (cache) => {
        await precacheShellAndBundles(cache, urls);
      })
    );
  }
});

function fetchWithTimeout(requestOrUrl, options, timeoutMs) {
  return new Promise((resolve, reject) => {
    const controller = typeof AbortController !== 'undefined' ? new AbortController() : null;
    const timer = setTimeout(() => {
      if (controller) controller.abort();
      reject(new Error('Network timeout'));
    }, timeoutMs);
    const fetchOpts = controller ? { ...options, signal: controller.signal } : options;
    fetch(requestOrUrl, fetchOpts)
      .then((res) => {
        clearTimeout(timer);
        resolve(res);
      })
      .catch((err) => {
        clearTimeout(timer);
        reject(err);
      });
  });
}

async function matchCachedHtmlDoc(cache, request) {
  const candidates = [
    await cache.match(request, { ignoreVary: true }),
    await cache.match('/api/kiosk', { ignoreVary: true }),
    await cache.match('/api/kiosk?__storage_access_granted=1', { ignoreVary: true }),
    await cache.match('/', { ignoreVary: true }),
    await cache.match('/index.html', { ignoreVary: true }),
    await cache.match(request, { ignoreSearch: true, ignoreVary: true }),
    await caches.match('/api/kiosk', { ignoreVary: true }),
    await caches.match('/', { ignoreVary: true }),
    await caches.match('/index.html', { ignoreVary: true }),
  ];

  for (const cand of candidates) {
    if (cand && cand.status === 200) {
      return cand;
    }
  }
  return null;
}

async function matchCachedAsset(cache, request, url) {
  return (
    (await cache.match(request, { ignoreVary: true })) ||
    (await cache.match(url.pathname, { ignoreVary: true })) ||
    (await cache.match(request, { ignoreSearch: true, ignoreVary: true })) ||
    (await caches.match(request, { ignoreVary: true })) ||
    (await caches.match(url.pathname, { ignoreVary: true })) ||
    (await caches.match(request, { ignoreSearch: true, ignoreVary: true })) ||
    null
  );
}

self.addEventListener('fetch', (event) => {
  const request = event.request;
  const url = new URL(request.url);

  // Only bypass active OAuth handshake token exchange or internal proxy routes
  if (
    request.method !== 'GET' ||
    url.protocol === 'ws:' ||
    url.protocol === 'wss:' ||
    !url.protocol.startsWith('http') ||
    url.origin !== self.location.origin ||
    url.pathname.startsWith('/__') ||
    url.pathname.startsWith('/_aistudio') ||
    url.pathname.startsWith('/api/proxy-glb') ||
    url.pathname.startsWith('/api/offline-manifest') ||
    url.pathname.startsWith('/api/export-apk-zip') ||
    url.pathname.startsWith('/downloads/') ||
    url.searchParams.has('__aistudio_auth_token')
  ) {
    return;
  }

  // 1. HTML Navigation requests (including /, /index.html, /api/kiosk, and ?__storage_access_granted=1)
  if (
    request.mode === 'navigate' ||
    request.destination === 'document' ||
    url.pathname === '/' ||
    url.pathname === '/index.html' ||
    url.pathname === '/api/kiosk' ||
    (request.headers.get('accept') || '').includes('text/html')
  ) {
    event.respondWith(
      (async () => {
        const cache = await caches.open(CACHE_NAME);
        const cachedDoc = await matchCachedHtmlDoc(cache, request);

        // Background revalidate helper: only updates cache if network returns a genuine AeroDrive HTML build
        const revalidateHtmlInBackground = async () => {
          if (!self.navigator.onLine) return null;
          try {
            const netRes = await fetchWithTimeout(
              '/api/kiosk',
              {
                method: 'GET',
                credentials: 'include',
                cache: 'no-cache',
                redirect: 'follow',
              },
              3500
            );
            if (netRes && netRes.status === 200 && !netRes.redirected) {
              const ct = (netRes.headers.get('content-type') || '').toLowerCase();
              if (ct.includes('text/html') && !netRes.url.includes('aistudio.google.com')) {
                const prevText = cachedDoc ? await cachedDoc.clone().text().catch(() => '') : '';
                const nextText = await netRes.clone().text().catch(() => '');
                const saved = await putDualKey(cache, request.url, netRes);
                if (saved && prevText && nextText && prevText.length !== nextText.length) {
                  const clients = await self.clients.matchAll({ type: 'window' });
                  for (const client of clients) {
                    client.postMessage({ type: 'AERODRIVE_UPDATED', version: CACHE_NAME });
                  }
                }
                return saved;
              }
            }
          } catch {
            // Network offline or timed out — keep existing cache
          }
          return null;
        };

        // CACHE-FIRST INSTANT BOOT: If we already have the self-contained app in CacheStorage,
        // serve it immediately in 0ms (never fail offline and never get stuck on expired proxy cookies!)
        if (cachedDoc) {
          event.waitUntil(revalidateHtmlInBackground());
          return cachedDoc;
        }

        // First-ever load when CacheStorage is empty: fetch from network and cache if valid
        try {
          const freshDoc = await revalidateHtmlInBackground();
          if (freshDoc) return freshDoc;

          const directRes = await fetchWithTimeout(
            request.url,
            {
              method: 'GET',
              credentials: 'include',
              cache: 'no-cache',
              redirect: 'follow',
            },
            4500
          );
          if (directRes) {
            const saved = await putDualKey(cache, request.url, directRes.clone());
            if (saved) return saved;
            return directRes;
          }
        } catch {
          const fallbackDoc = await matchCachedHtmlDoc(cache, request);
          if (fallbackDoc) return fallbackDoc;
        }

        return new Response(
          '<!DOCTYPE html><html style="background:#000;color:#fff;"><body style="background:#000;color:#fff;display:flex;align-items:center;justify-content:center;height:100vh;margin:0;font-family:sans-serif;">AeroDrive 3D Offline</body></html>',
          { headers: { 'Content-Type': 'text/html; charset=utf-8' } }
        );
      })()
    );
    return;
  }

  // 2. All compiled bundle assets (/assets/*), 3D models (/models/*), icons, and manifest (Cache-First)
  event.respondWith(
    (async () => {
      const cache = await caches.open(CACHE_NAME);
      const cached = await matchCachedAsset(cache, request, url);
      if (cached) {
        return cached;
      }

      try {
        const netRes = await fetchWithTimeout(
          request.url,
          { method: 'GET', credentials: 'include' },
          3500
        );
        if (netRes && netRes.status === 200 && !netRes.redirected) {
          const saved = await putDualKey(cache, request.url, netRes.clone());
          if (saved) return saved;
          return netRes;
        }
        return netRes;
      } catch {
        const fallback = await matchCachedAsset(cache, request, url);
        if (fallback) return fallback;
        return new Response('', { status: 408, statusText: 'Offline' });
      }
    })()
  );
});
