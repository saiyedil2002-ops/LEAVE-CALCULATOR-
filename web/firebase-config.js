/**
 * Public Firebase Web App configuration for BSF LEAVE CALC.
 *
 * By default this stays unconfigured so the app works immediately offline/locally
 * with the pre-seeded 2027 GH/RH calendar and zero login required.
 *
 * To connect live Firestore sync and owner Google Sign-In on your web host:
 * Paste the public Web App snippet from Firebase Console into FIREBASE_CONFIG below
 * (and authorize your hosting domain under Firebase Authentication -> Settings -> Authorized domains).
 * NEVER place admin passwords, private keys, or service-account credentials in this file.
 */
export const FIREBASE_CONFIG = {
  apiKey: "",
  authDomain: "",
  projectId: "gen-lang-client-0626209479",
  storageBucket: "",
  messagingSenderId: "",
  appId: ""
};

export const FIRESTORE_DATABASE_ID = "ai-studio-android-bsfleave-9fb941ca-5b64-4d11-a227-3229962cf32c";

export function isFirebaseConfigured() {
  return Boolean(
    FIREBASE_CONFIG.apiKey &&
    FIREBASE_CONFIG.authDomain &&
    FIREBASE_CONFIG.projectId &&
    FIREBASE_CONFIG.appId
  );
}
