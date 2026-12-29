# BSF LEAVE CALC — Firebase Hosting & Standalone PWA

This folder (`/web/`) is a complete, zero-build-step **Progressive Web App (PWA)** ready for **Firebase Hosting**, **Cloudflare Pages**, or **Netlify**. Every file is provided individually (no ZIP archive).

## Included Files
- `index.html` — Mobile-first PWA shell (`BSF LEAVE CALC`)
- `404.html` — Branded fallback page for unknown paths
- `robots.txt` — Search indexing permission for the public web app
- `styles.css` — Navy (`#0B1F3A`), Gold (`#D4AF37`), Red GH (`#B91C1C`), Green RH (`#15803D`), Cream (`#FAF4E4`) responsive theme + A4 print/PDF stylesheet
- `manifest.webmanifest` — Web App Manifest for mobile home-screen installation
- `sw.js` — Service Worker with network-first config/shell updates & offline caching
- `firebase-config.example.js` — Safe public Firebase Web App config template
- `firebase-config.js` — Runtime Firebase config (works immediately offline when blank)
- `data/seed-holidays-2027.js` — Official 2027 GH (17) & RH (31) holidays with overlap dates (`2027-04-15`, `2027-08-15`) and default calculation rules
- `js/leave-engine.js` — Pure timezone-safe CL/EL/RH/GH calculation engine
- `js/standard-calc.js` — Precision-safe Standard Calculator engine
- `js/firebase-client.js` — Optional Firebase v11 public read-only sync + owner-only Google Sign-In
- `js/pdf-report.js` — Official A4 print/PDF report builder + JSON backup import/export
- `js/app.js` — SPA router, Leave Calculator, Holiday Calendar, Standard Calculator, Owner Admin Panel & PWA install banner
- `assets/` — BSF crest emblem and PWA icons (`bsf-crest.jpg`, `icon-192.png`, `icon-192-round.png`, `icon-512.jpg`)

Root Firebase Hosting files already configured:
- `/firebase.json` — Serves `web/` with security headers & cache control while keeping Firestore rules and emulators intact
- `/.firebaserc` — Default project set to `gen-lang-client-0626209479`

---

## Easiest Way to Publish Using an Android Phone (No Computer Needed)

1. Tap the **GitHub** button in AI Studio to push this project to your GitHub account.
2. Open your phone browser and sign in to **Cloudflare Pages** (`dash.cloudflare.com`) or **Netlify** (`app.netlify.com`) using GitHub.
3. Choose **Import / Connect Git Repository** and pick your repository.
4. Set:
   - **Build command:** *(leave empty)*
   - **Publish / Output directory:** `web`
5. Tap **Deploy**. You will immediately get a permanent free **HTTPS** URL (`https://<name>.pages.dev` or `https://<name>.netlify.app`) that supports Android/iPhone PWA installation.

*(Optional — Connect Live Cloud Sync & Owner Admin Login)*:
1. Open Firebase Console (`console.firebase.google.com`) for project `gen-lang-client-0626209479`.
2. Add a **Web App** (`</>`) under **Project Settings → General → Your Apps**, and copy the public `firebaseConfig` fields into `web/firebase-config.js` on GitHub (never put admin passwords, service-account JSON, or private keys here).
3. Under **Authentication → Settings → Authorized domains**, add your published website domain (e.g., `your-site.pages.dev`, `your-site.netlify.app`, or `gen-lang-client-0626209479.web.app`).

---

## Alternative: Deploy to Firebase Hosting (From a Computer or Cloud Shell)
Because `/firebase.json` and `/.firebaserc` are already prepared at the project root:
1. `firebase login`
2. `firebase deploy --only hosting`
3. Your permanent HTTPS URL will be `https://gen-lang-client-0626209479.web.app`.

*(Tip: Even without a PC, you can run `firebase deploy --only hosting` inside Google Cloud Shell from your phone browser if you upload or clone your GitHub repo there.)*

## Installing as a Phone App (PWA)
- **Android (Chrome):** Open your HTTPS URL and tap **Install App** (or menu `⋮` → **Add to Home screen**).
- **iPhone / iPad (Safari):** Open the URL, tap **Share** (`↑`), and choose **Add to Home Screen**.
