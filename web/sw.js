const CACHE_NAME = "bsf-leave-calc-v2";
const APP_SHELL = [
  "./",
  "./index.html",
  "./styles.css",
  "./manifest.webmanifest",
  "./firebase-config.js",
  "./data/seed-holidays-2027.js",
  "./js/leave-engine.js",
  "./js/standard-calc.js",
  "./js/firebase-client.js",
  "./js/pdf-report.js",
  "./js/app.js",
  "./assets/bsf-crest.jpg",
  "./assets/icon-192.png",
  "./assets/icon-192-round.png",
  "./assets/icon-512.jpg"
];

const NETWORK_FIRST_PATHS = new Set([
  "/",
  "/index.html",
  "/manifest.webmanifest",
  "/firebase-config.js"
]);

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => cache.addAll(APP_SHELL)).then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((key) => key !== CACHE_NAME).map((key) => caches.delete(key)))
    ).then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;

  const url = new URL(req.url);
  // Never intercept cross-origin Firebase Auth/Firestore or Google API requests
  if (url.origin !== self.location.origin) {
    return;
  }

  const isNavigate = req.mode === "navigate";
  const isNetworkFirst = isNavigate || NETWORK_FIRST_PATHS.has(url.pathname) || url.pathname.endsWith("/firebase-config.js") || url.pathname.endsWith("/manifest.webmanifest") || url.pathname.endsWith("/index.html");

  if (isNetworkFirst) {
    event.respondWith(
      fetch(req)
        .then((res) => {
          if (res && res.status === 200 && res.type === "basic") {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(req, copy));
          }
          return res;
        })
        .catch(() =>
          caches.match(req).then((cached) => cached || (isNavigate ? caches.match("./index.html") : Response.error()))
        )
    );
    return;
  }

  event.respondWith(
    caches.match(req).then((cached) => {
      const networkFetch = fetch(req)
        .then((res) => {
          if (res && res.status === 200 && res.type === "basic") {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(req, copy));
          }
          return res;
        })
        .catch(() => cached || Response.error());

      return cached || networkFetch;
    })
  );
});
