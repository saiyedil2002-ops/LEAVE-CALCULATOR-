/**
 * Optional Firebase v11 Web SDK bridge (loaded via official gstatic CDN only when configured).
 * - Public users read /holidays and /settings/global without login or signup.
 * - Admin writes require verified Google Sign-In enforced server-side by firestore.rules.
 * - Zero hardcoded passwords, private keys, or anonymous authentication.
 */
import { FIREBASE_CONFIG, FIRESTORE_DATABASE_ID, isFirebaseConfigured } from "../firebase-config.js";
import { parseIsoDate, toIsoDate } from "./leave-engine.js";
import { DEFAULT_RULES, SEED_HOLIDAYS_2027 } from "../data/seed-holidays-2027.js";

let appMod = null;
let authMod = null;
let fsMod = null;
let firebaseApp = null;
let auth = null;
let db = null;

function sanitizeId(raw) {
  const cleaned = String(raw || "").replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 100);
  return cleaned || `h_${Date.now()}`;
}

export async function initFirebaseIfConfigured() {
  if (!isFirebaseConfigured()) {
    return { enabled: false };
  }
  const base = "https://www.gstatic.com/firebasejs/11.0.2";
  appMod = await import(`${base}/firebase-app.js`);
  authMod = await import(`${base}/firebase-auth.js`);
  fsMod = await import(`${base}/firebase-firestore.js`);

  firebaseApp = appMod.initializeApp(FIREBASE_CONFIG);
  auth = authMod.getAuth(firebaseApp);
  db = fsMod.getFirestore(firebaseApp, FIRESTORE_DATABASE_ID);
  return { enabled: true, auth, db };
}

export function onAdminAuthChange(callback) {
  if (!auth || !authMod) {
    callback(null);
    return () => {};
  }
  return authMod.onAuthStateChanged(auth, callback);
}

export async function signInAdminWithGoogle() {
  if (!auth || !authMod) throw new Error("Firebase is not configured in firebase-config.js.");
  const provider = new authMod.GoogleAuthProvider();
  provider.setCustomParameters({ prompt: "select_account" });
  try {
    const cred = await authMod.signInWithPopup(auth, provider);
    return cred.user;
  } catch (err) {
    const code = err?.code || "";
    if (code === "auth/popup-blocked") {
      throw new Error("Pop-up blocked by browser. Allow pop-ups for this site and tap Sign in with Google again.");
    }
    if (code === "auth/popup-closed-by-user") {
      throw new Error("Sign-in window closed before completing login.");
    }
    if (code === "auth/unauthorized-domain") {
      throw new Error("This domain is not authorized yet. Add it under Firebase Console -> Authentication -> Settings -> Authorized domains.");
    }
    throw err;
  }
}

export async function signOutAdmin() {
  if (!auth || !authMod) return;
  await authMod.signOut(auth);
}

export function subscribePublicData({ onHolidays, onSettings, onSyncStatus }) {
  if (!db || !fsMod) return () => {};
  const unsubs = [];

  unsubs.push(
    fsMod.onSnapshot(
      fsMod.collection(db, "holidays"),
      (snap) => {
        const items = [];
        snap.forEach((doc) => {
          const d = doc.data();
          if (!d.name || !d.date || !d.type) return;
          const parsed = parseIsoDate(d.date);
          items.push({
            id: doc.id,
            name: String(d.name),
            date: parsed ? toIsoDate(parsed) : String(d.date),
            type: String(d.type).toUpperCase() === "GH" ? "GH" : "RH",
            year: Number(d.year) || (parsed ? parsed.year : 2027),
            notes: String(d.notes || "")
          });
        });
        if (items.length > 0) {
          items.sort((a, b) => a.date.localeCompare(b.date) || a.type.localeCompare(b.type) || a.name.localeCompare(b.name));
          onHolidays(items);
          onSyncStatus({ synced: true, text: `Synced • ${items.length} Holidays` });
        }
      },
      () => onSyncStatus({ synced: false, text: "Offline Cache Active" })
    )
  );

  unsubs.push(
    fsMod.onSnapshot(
      fsMod.doc(db, "settings", "global"),
      (snap) => {
        if (!snap.exists()) return;
        const d = snap.data();
        onSettings({ ...DEFAULT_RULES, ...d });
      },
      () => {}
    )
  );

  return () => unsubs.forEach((u) => u());
}

export async function refreshPublicOnce() {
  if (!db || !fsMod) return null;
  const hSnap = await fsMod.getDocs(fsMod.collection(db, "holidays"));
  const holidays = [];
  hSnap.forEach((doc) => {
    const d = doc.data();
    if (!d.name || !d.date || !d.type) return;
    holidays.push({
      id: doc.id,
      name: String(d.name),
      date: String(d.date),
      type: String(d.type).toUpperCase() === "GH" ? "GH" : "RH",
      year: Number(d.year) || 2027,
      notes: String(d.notes || "")
    });
  });
  holidays.sort((a, b) => a.date.localeCompare(b.date) || a.type.localeCompare(b.type) || a.name.localeCompare(b.name));

  let settings = null;
  const sSnap = await fsMod.getDoc(fsMod.doc(db, "settings", "global"));
  if (sSnap.exists()) {
    settings = { ...DEFAULT_RULES, ...sSnap.data() };
  }
  return { holidays, settings };
}

export async function upsertHolidayCloud(item, isNew) {
  if (!db || !fsMod) throw new Error("Firebase is not configured.");
  const id = sanitizeId(item.id || `${item.type.toLowerCase()}_${item.date.replace(/-/g, "_")}_${Date.now().toString(36)}`);
  const parsed = parseIsoDate(item.date);
  if (!parsed) throw new Error("Enter a valid YYYY-MM-DD date.");
  if (parsed.year < 2000 || parsed.year > 2100) {
    throw new Error("Holiday year must be between 2000 and 2100.");
  }
  const name = String(item.name || "").trim().slice(0, 120);
  if (!name) throw new Error("Holiday name is required.");
  const type = String(item.type).toUpperCase() === "GH" ? "GH" : "RH";
  const notes = String(item.notes || "").trim().slice(0, 200);
  const ref = fsMod.doc(db, "holidays", id);

  if (isNew) {
    const payload = {
      name,
      date: toIsoDate(parsed),
      type,
      year: parsed.year,
      createdAt: fsMod.serverTimestamp(),
      updatedAt: fsMod.serverTimestamp()
    };
    if (notes) payload.notes = notes;
    await fsMod.setDoc(ref, payload);
  } else {
    await fsMod.updateDoc(ref, {
      name,
      date: toIsoDate(parsed),
      type,
      year: parsed.year,
      notes,
      updatedAt: fsMod.serverTimestamp()
    });
  }
  return { id, name, date: toIsoDate(parsed), type, year: parsed.year, notes };
}

export async function deleteHolidayCloud(id) {
  if (!db || !fsMod) throw new Error("Firebase is not configured.");
  await fsMod.deleteDoc(fsMod.doc(db, "holidays", sanitizeId(id)));
}

export async function seed2027ToCloud() {
  if (!db || !fsMod) throw new Error("Firebase is not configured.");
  const batch = fsMod.writeBatch(db);
  for (const h of SEED_HOLIDAYS_2027) {
    const payload = {
      name: h.name,
      date: h.date,
      type: h.type,
      year: h.year,
      createdAt: fsMod.serverTimestamp(),
      updatedAt: fsMod.serverTimestamp()
    };
    if (h.notes) payload.notes = h.notes;
    batch.set(fsMod.doc(db, "holidays", h.id), payload);
  }
  await batch.commit();
  return SEED_HOLIDAYS_2027.length;
}

export async function saveSettingsCloud(cfg) {
  if (!db || !fsMod) throw new Error("Firebase is not configured.");
  const ref = fsMod.doc(db, "settings", "global");
  const snap = await fsMod.getDoc(ref);
  const rawQuota = Math.round(Number(cfg.rhAnnualQuota));
  const rawOffset = Math.round(Number(cfg.defaultStartOffsetDays ?? 1));
  const payload = {
    rhAnnualQuota: Number.isFinite(rawQuota) ? Math.min(10, Math.max(0, rawQuota)) : 2,
    saturdayDepartureStartsMonday: Boolean(cfg.saturdayDepartureStartsMonday),
    defaultStartOffsetDays: Number.isFinite(rawOffset) ? Math.min(2, Math.max(0, rawOffset)) : 1,
    skipSundayOnClStart: Boolean(cfg.skipSundayOnClStart),
    skipGhOnClStart: Boolean(cfg.skipGhOnClStart),
    skipRhOnClStart: Boolean(cfg.skipRhOnClStart),
    clSundayNotDeducted: Boolean(cfg.clSundayNotDeducted),
    clGhNotDeducted: Boolean(cfg.clGhNotDeducted),
    clAutoUseRh: Boolean(cfg.clAutoUseRh),
    elSundayCounts: Boolean(cfg.elSundayCounts),
    excludeSundayBeforeEl: Boolean(cfg.excludeSundayBeforeEl),
    excludeSundayAfterEl: Boolean(cfg.excludeSundayAfterEl),
    elGhCounts: Boolean(cfg.elGhCounts),
    elRhCounts: Boolean(cfg.elRhCounts),
    saturdayEndJoinsMonday: Boolean(cfg.saturdayEndJoinsMonday),
    joinSkipSunday: Boolean(cfg.joinSkipSunday),
    joinSkipMondayGh: Boolean(cfg.joinSkipMondayGh),
    joinSkipAnyGh: Boolean(cfg.joinSkipAnyGh),
    welcomeMessage: String(cfg.welcomeMessage || DEFAULT_RULES.welcomeMessage).trim().slice(0, 300),
    officialNote: String(cfg.officialNote || "").trim().slice(0, 300),
    updatedAt: fsMod.serverTimestamp()
  };
  if (snap.exists()) {
    await fsMod.updateDoc(ref, payload);
  } else {
    payload.createdAt = fsMod.serverTimestamp();
    await fsMod.setDoc(ref, payload);
  }
}

export function subscribeBackups(onBackups, onError) {
  if (!db || !fsMod) return () => {};
  return fsMod.onSnapshot(
    fsMod.collection(db, "admin_backups"),
    (snap) => {
      const list = [];
      snap.forEach((doc) => list.push({ id: doc.id, ...doc.data() }));
      list.sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
      onBackups(list);
    },
    (err) => onError?.(err)
  );
}

export async function createCloudBackup(label, holidayCount, payloadJson) {
  if (!db || !fsMod || !auth?.currentUser) throw new Error("Admin must sign in first.");
  const id = sanitizeId(`backup_${Date.now()}`);
  await fsMod.setDoc(fsMod.doc(db, "admin_backups", id), {
    label: String(label || "").trim().slice(0, 120) || "Backup",
    holidayCount: Number(holidayCount) || 0,
    createdByEmail: auth.currentUser.email || "",
    payloadJson,
    createdAt: fsMod.serverTimestamp()
  });
}

export async function deleteCloudBackup(id) {
  if (!db || !fsMod) throw new Error("Firebase is not configured.");
  await fsMod.deleteDoc(fsMod.doc(db, "admin_backups", sanitizeId(id)));
}

export async function probeAdminAuthorization() {
  if (!db || !fsMod || !auth?.currentUser) return false;
  try {
    // Only the verified owner or an allowlisted admin can list /admin_backups per firestore.rules
    await fsMod.getDocs(fsMod.query(fsMod.collection(db, "admin_backups"), fsMod.limit(1)));
    return true;
  } catch {
    return false;
  }
}

export async function restoreBackupToCloud(parsed) {
  if (!db || !fsMod) throw new Error("Firebase is not configured.");
  await saveSettingsCloud(parsed.settings);
  const existing = await fsMod.getDocs(fsMod.collection(db, "holidays"));
  const existingIds = new Set();
  existing.forEach((d) => existingIds.add(d.id));
  const newIds = new Set(parsed.holidays.map((h) => sanitizeId(h.id)));

  const toDelete = [...existingIds].filter((id) => !newIds.has(id));
  for (let i = 0; i < toDelete.length; i += 400) {
    const batch = fsMod.writeBatch(db);
    toDelete.slice(i, i + 400).forEach((id) => batch.delete(fsMod.doc(db, "holidays", id)));
    await batch.commit();
  }

  for (let i = 0; i < parsed.holidays.length; i += 400) {
    const batch = fsMod.writeBatch(db);
    parsed.holidays.slice(i, i + 400).forEach((h) => {
      const id = sanitizeId(h.id);
      const ref = fsMod.doc(db, "holidays", id);
      const data = {
        name: h.name.trim().slice(0, 120),
        date: h.date,
        type: h.type === "GH" ? "GH" : "RH",
        year: Number(h.year) || 2027,
        updatedAt: fsMod.serverTimestamp()
      };
      if (existingIds.has(id)) {
        data.notes = String(h.notes || "").trim().slice(0, 200);
        batch.update(ref, data);
      } else {
        data.createdAt = fsMod.serverTimestamp();
        if (h.notes) data.notes = String(h.notes).trim().slice(0, 200);
        batch.set(ref, data);
      }
    });
    await batch.commit();
  }
  return parsed.holidays.length;
}
