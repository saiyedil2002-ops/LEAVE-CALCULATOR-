/**
 * BSF LEAVE CALC — Standalone Responsive PWA Controller
 * Uses safe DOM rendering (textContent / replaceChildren) to prevent XSS.
 */
import { DEFAULT_RULES, SEED_HOLIDAYS_2027 } from "../data/seed-holidays-2027.js";
import {
  buildHolidayIndex,
  calculateLeave,
  dayFull,
  dayOfWeekIndex,
  daysInMonth,
  formatDisplayDate,
  formatShortDate,
  isSunday,
  monthFullName,
  parseIsoDate,
  toIsoDate,
  todayIso
} from "./leave-engine.js";
import {
  applyPercent,
  clearCalc,
  createInitialCalcState,
  deleteLast,
  evaluateCalc,
  inputDecimal,
  inputDigit,
  inputOperator,
  toggleSign
} from "./standard-calc.js";
import {
  buildAndPrintReport,
  downloadTextFile,
  exportBackupJson,
  parseBackupJson
} from "./pdf-report.js";
import {
  createCloudBackup,
  deleteCloudBackup,
  deleteHolidayCloud,
  initFirebaseIfConfigured,
  onAdminAuthChange,
  probeAdminAuthorization,
  refreshPublicOnce,
  restoreBackupToCloud,
  saveSettingsCloud,
  seed2027ToCloud,
  signInAdminWithGoogle,
  signOutAdmin,
  subscribeBackups,
  subscribePublicData,
  upsertHolidayCloud
} from "./firebase-client.js";

const STORAGE_HOLIDAYS = "bsf_leave_calc_holidays_v1";
const STORAGE_RULES = "bsf_leave_calc_rules_v1";

function loadCachedHolidays() {
  try {
    const raw = localStorage.getItem(STORAGE_HOLIDAYS);
    if (!raw) return [...SEED_HOLIDAYS_2027];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) && parsed.length > 0 ? parsed : [...SEED_HOLIDAYS_2027];
  } catch {
    return [...SEED_HOLIDAYS_2027];
  }
}

function loadCachedRules() {
  try {
    const raw = localStorage.getItem(STORAGE_RULES);
    if (!raw) return { ...DEFAULT_RULES };
    return { ...DEFAULT_RULES, ...JSON.parse(raw) };
  } catch {
    return { ...DEFAULT_RULES };
  }
}

function saveCache() {
  try {
    localStorage.setItem(STORAGE_HOLIDAYS, JSON.stringify(state.holidays));
    localStorage.setItem(STORAGE_RULES, JSON.stringify(state.rules));
  } catch {
    // Ignore storage quota errors
  }
}

const state = {
  screen: "home",
  firebaseEnabled: false,
  holidays: loadCachedHolidays(),
  rules: loadCachedRules(),
  leaveType: "CL",
  mode: "AUTO",
  previouslyUsedRh: 0,
  manualSelectedRh: new Set(),
  lastResult: null,
  calYear: 2027,
  calMonth: 1,
  calFilter: "ALL",
  calSelectedIso: "2027-01-26",
  stdCalc: createInitialCalcState(),
  currentUser: null,
  isVerifiedAdmin: false,
  backups: [],
  unsubBackups: null,
  editingHolidayId: null,
  editingIsNew: false,
  editingType: "GH",
  draftRules: null,
  deferredInstallPrompt: null,
  syncText: ""
};

function $(id) {
  return document.getElementById(id);
}

function makeEl(tag, className, text) {
  const n = document.createElement(tag);
  if (className) n.className = className;
  if (text !== undefined && text !== null) n.textContent = String(text);
  return n;
}

function badgeClass(label) {
  if (label.includes("GH") && label.includes("RH")) return "badge badge-overlap";
  if (label.includes("GH")) return "badge badge-red";
  if (label.includes("RH")) return "badge badge-green";
  return "badge badge-slate";
}

/* ============ NAVIGATION ============ */
function navigate(screenName, pushHash = true) {
  const allowed = ["home", "calculator", "calendar", "standard", "admin"];
  const target = allowed.includes(screenName) ? screenName : "home";
  state.screen = target;
  document.querySelectorAll(".screen").forEach((s) => s.classList.remove("active"));
  $(`screen-${target}`)?.classList.add("active");
  if (pushHash) {
    history.replaceState(null, "", target === "home" ? "#home" : `#${target}`);
  }
  window.scrollTo({ top: 0, behavior: "instant" });
  if (target === "calendar") renderCalendar();
  if (target === "admin") renderAdminView();
  if (target === "calculator") syncCalculatorMeta();
}

/* ============ SYNC & HOME ============ */
function updateSyncUI(synced, text) {
  state.syncText = text;
  $("sync-pill-text").textContent = text;
  $("sync-dot").classList.toggle("synced", Boolean(synced));
  $("home-welcome").textContent = state.rules.welcomeMessage || DEFAULT_RULES.welcomeMessage;
  $("home-holiday-badge").textContent = `${state.holidays.length} Dates`;
  syncCalculatorMeta();
}

function syncCalculatorMeta() {
  const quota = state.rules.rhAnnualQuota;
  if (state.previouslyUsedRh > quota) state.previouslyUsedRh = quota;
  $("calc-topbar-sub").textContent = `CL / EL • RH Quota: ${quota}/yr`;
  const dep = parseIsoDate($("input-departure").value);
  const year = dep ? dep.year : 2027;
  $("departure-weekday-hint").textContent = dep ? dayFull(dep) : "";
  $("rh-box-title").textContent = `Previously Used RH (${year})`;
  $("rh-box-sub").textContent = `Shared annual quota: ${quota} • Remaining: ${Math.max(0, quota - state.previouslyUsedRh)}`;
  $("rh-prev-value").textContent = String(state.previouslyUsedRh);
}

/* ============ LEAVE CALCULATOR ============ */
function runCalculation() {
  const errorBox = $("calc-error");
  errorBox.classList.add("hidden");
  try {
    const res = calculateLeave(
      {
        leaveType: state.leaveType,
        requestedDays: $("input-days").value,
        departureDate: $("input-departure").value,
        previouslyUsedRh: state.previouslyUsedRh,
        mode: state.mode,
        manualEffectiveStartDate: state.mode === "MANUAL" ? $("input-manual-start").value : null,
        manualSelectedRhDates: [...state.manualSelectedRh]
      },
      state.holidays,
      state.rules
    );
    state.lastResult = res;
    renderResult(res);
  } catch (err) {
    errorBox.textContent = err.message || "Invalid inputs.";
    errorBox.classList.remove("hidden");
  }
}

function renderResult(r) {
  $("result-section").classList.remove("hidden");
  $("res-joining-date").textContent = formatDisplayDate(r.joiningDate);
  $("res-joining-day").textContent = `${dayFull(r.joiningDate)} Morning`;
  $("res-badge-code").textContent = r.leaveType;
  $("res-badge-deducted").textContent = `${r.actualDeductedDays} DEDUCTED`;

  $("res-departure").textContent = formatDisplayDate(r.departureDate);
  $("res-effective").textContent = formatDisplayDate(r.effectiveStartDate);
  $("res-end").textContent = formatDisplayDate(r.leaveEndDate);
  $("res-requested").textContent = String(r.requestedDays);
  $("res-deducted").textContent = String(r.actualDeductedDays);
  $("res-calendar").textContent = String(r.totalCalendarDays);
  $("res-sundays").textContent = String(r.sundayCount);
  $("res-gh").textContent = String(r.ghCount);
  $("res-rh").textContent = `${r.rhUsed} / ${r.rhRemaining}`;

  const yearBanner = $("res-year-banner");
  if (r.crossedYearBoundary) {
    yearBanner.textContent = `Note: Leave crosses calendar year boundary (${r.departureDate.year} → ${r.leaveEndDate.year}). RH quota reset applied automatically for ${r.leaveEndDate.year}.`;
    yearBanner.classList.remove("hidden");
  } else {
    yearBanner.classList.add("hidden");
  }

  // Manual RH selector
  const rhCard = $("manual-rh-card");
  const rhChips = $("manual-rh-chips");
  rhChips.replaceChildren();
  if (r.leaveType === "CL" && r.mode === "MANUAL" && r.availableRhInWindow.length > 0) {
    rhCard.classList.remove("hidden");
    $("manual-rh-title").textContent = `Select RH Dates to Apply (Quota: ${Math.max(0, r.rhQuota - r.previouslyUsedRh)})`;
    for (const h of r.availableRhInWindow) {
      const d = parseIsoDate(h.date);
      const selected = state.manualSelectedRh.has(h.date);
      const chip = makeEl("button", selected ? "chip selected" : "chip", `${d ? formatShortDate(d) : h.date} • ${h.name.slice(0, 20)}`);
      chip.type = "button";
      chip.addEventListener("click", () => {
        if (state.manualSelectedRh.has(h.date)) state.manualSelectedRh.delete(h.date);
        else state.manualSelectedRh.add(h.date);
        runCalculation();
      });
      rhChips.appendChild(chip);
    }
  } else {
    rhCard.classList.add("hidden");
  }

  // Explanations
  const expUl = $("res-explanations");
  expUl.replaceChildren();
  for (const line of r.explanations) {
    expUl.appendChild(makeEl("li", "", line));
  }

  // Ledger
  $("res-ledger-count").textContent = `${r.ledger.length} entries`;
  const tbody = $("res-ledger-body");
  tbody.replaceChildren();
  for (const row of r.ledger) {
    const tr = document.createElement("tr");
    if (row.category === "DEPARTURE") tr.className = "row-departure";
    else if (row.category === "JOINING") tr.className = "row-joining";
    else if (row.category === "GH_EXCLUDED") tr.className = "row-gh";
    else if (row.category === "RH_USED") tr.className = "row-rh";
    else if (row.category === "SUNDAY_EXCLUDED") tr.className = "row-sun";

    const tdDate = makeEl("td", "mono", formatDisplayDate(row.date));
    tdDate.style.fontWeight = "700";
    const tdDay = makeEl("td", "", row.dayShort);
    if (row.dayShort === "Sun") tdDay.style.color = "var(--red-gh)";

    const tdHol = document.createElement("td");
    if (row.holidayTypeLabel === "—") {
      tdHol.textContent = "—";
    } else {
      tdHol.appendChild(makeEl("span", badgeClass(row.holidayTypeLabel), row.holidayTypeLabel));
    }

    const tdStatus = document.createElement("td");
    tdStatus.appendChild(makeEl("div", "", row.status));
    if (row.holidayNames) tdStatus.appendChild(makeEl("div", "holiday-sub", row.holidayNames));

    const tdDed = makeEl("td", row.leaveDeduction > 0 ? "deduct-neg" : "deduct-zero", row.leaveDeduction > 0 ? `-${row.leaveDeduction}` : "0");
    const tdBal = makeEl("td", "mono", `${row.runningBalance}`);
    tdBal.style.fontWeight = "700";

    tr.append(tdDate, tdDay, tdHol, tdStatus, tdDed, tdBal);
    tbody.appendChild(tr);
  }
}

/* ============ HOLIDAY CALENDAR ============ */
function renderCalendar() {
  const year = state.calYear;
  const month = state.calMonth;
  $("cal-year-label").textContent = String(year);
  $("cal-year-reset").classList.toggle("hidden", year === 2027);
  $("cal-month-label").textContent = `${monthFullName(month).toUpperCase()} ${year}`;

  const filtered = state.holidays.filter((h) => {
    if (state.calFilter === "GH") return h.type === "GH";
    if (state.calFilter === "RH") return h.type === "RH";
    return true;
  });

  const index = buildHolidayIndex(filtered);
  const fullIndex = buildHolidayIndex(state.holidays);

  const first = { year, month, day: 1 };
  const startOffset = dayOfWeekIndex(first);
  const totalDays = daysInMonth(year, month);
  const totalCells = Math.ceil((startOffset + totalDays) / 7) * 7;

  const grid = $("cal-grid");
  grid.replaceChildren();
  for (let i = 0; i < totalCells; i++) {
    const dayNum = i - startOffset + 1;
    if (dayNum < 1 || dayNum > totalDays) {
      grid.appendChild(makeEl("div", "cal-cell empty"));
      continue;
    }
    const d = { year, month, day: dayNum };
    const iso = toIsoDate(d);
    const info = index.get(iso);
    const classes = ["cal-cell"];
    if (isSunday(d)) classes.push("is-sun");
    if (info?.hasOverlap) classes.push("is-overlap");
    else if (info?.hasGh) classes.push("is-gh");
    else if (info?.hasRh) classes.push("is-rh");
    if (state.calSelectedIso === iso) classes.push("selected");

    const cell = makeEl("button", classes.join(" "));
    cell.type = "button";
    cell.appendChild(makeEl("span", "day-num", dayNum));
    if (info?.hasOverlap) cell.appendChild(makeEl("span", "day-tag", "GH+RH"));
    else if (info?.hasGh) cell.appendChild(makeEl("span", "day-tag", "GH"));
    else if (info?.hasRh) cell.appendChild(makeEl("span", "day-tag", "RH"));
    else cell.appendChild(makeEl("span", "day-tag", "\u00A0"));

    cell.setAttribute("aria-label", `${formatDisplayDate(d)}${info ? ` ${info.badgeLabel}` : ""}`);
    cell.addEventListener("click", () => {
      state.calSelectedIso = iso;
      renderCalendar();
    });
    grid.appendChild(cell);
  }

  // Selected date detail
  const selDate = parseIsoDate(state.calSelectedIso) || { year, month, day: 1 };
  const selInfo = fullIndex.get(toIsoDate(selDate));
  $("cal-sel-title").textContent = `${formatDisplayDate(selDate)} (${dayFull(selDate)})`;
  const selBadge = $("cal-sel-badge");
  const selDetails = $("cal-sel-details");
  selDetails.replaceChildren();
  if (selInfo && (selInfo.hasGh || selInfo.hasRh)) {
    selBadge.className = badgeClass(selInfo.badgeLabel);
    selBadge.textContent = selInfo.badgeLabel;
    selBadge.classList.remove("hidden");
    selInfo.ghNames.forEach((n) => {
      const p = makeEl("div", "", `• [GH] ${n}`);
      p.style.color = "var(--red-gh)";
      p.style.fontWeight = "600";
      p.style.fontSize = "13.5px";
      selDetails.appendChild(p);
    });
    selInfo.rhNames.forEach((n) => {
      const p = makeEl("div", "", `• [RH] ${n}`);
      p.style.color = "var(--green-rh)";
      p.style.fontWeight = "600";
      p.style.fontSize = "13.5px";
      selDetails.appendChild(p);
    });
  } else {
    selBadge.classList.add("hidden");
    selDetails.appendChild(
      makeEl(
        "div",
        "field-hint",
        isSunday(selDate)
          ? "Sunday (Weekly Off — excluded in CL, counted in EL)"
          : "Normal Working Day"
      )
    );
  }

  // Month list
  const monthItems = filtered.filter((h) => {
    const p = parseIsoDate(h.date);
    return p && p.year === year && p.month === month;
  }).sort((a, b) => a.date.localeCompare(b.date) || a.type.localeCompare(b.type) || a.name.localeCompare(b.name));

  $("cal-list-title").textContent = `${monthFullName(month)} ${year} Holidays`;
  $("cal-list-count").textContent = `${monthItems.length} item(s)`;
  const listWrap = $("cal-month-list");
  listWrap.replaceChildren();
  if (monthItems.length === 0) {
    const empty = makeEl("div", "field-hint", "No matching holidays recorded for this month.");
    empty.style.padding = "16px";
    listWrap.appendChild(empty);
  } else {
    monthItems.forEach((h) => {
      const p = parseIsoDate(h.date);
      const row = makeEl("button", "holiday-list-row");
      row.type = "button";
      const infoDiv = makeEl("div");
      infoDiv.appendChild(makeEl("div", "holiday-list-name", h.name));
      infoDiv.appendChild(makeEl("div", "holiday-list-meta", p ? `${formatDisplayDate(p)} (${dayFull(p).slice(0, 3)})` : h.date));
      if (h.notes) infoDiv.appendChild(makeEl("div", "holiday-sub", h.notes));
      row.append(infoDiv, makeEl("span", badgeClass(h.type), h.type));
      row.addEventListener("click", () => {
        if (p) {
          state.calSelectedIso = toIsoDate(p);
          renderCalendar();
        }
      });
      listWrap.appendChild(row);
    });
  }
}

/* ============ STANDARD CALCULATOR ============ */
function renderStdCalc() {
  $("std-expression").textContent = state.stdCalc.expression || "\u00A0";
  const disp = $("std-display");
  disp.textContent = state.stdCalc.display;
  disp.classList.toggle("is-error", state.stdCalc.isError);
}

/* ============ ADMIN PANEL ============ */
function showAdminMessage(msg, isError = false) {
  const okEl = $("admin-status-msg");
  const errEl = $("admin-error-msg");
  okEl.classList.add("hidden");
  errEl.classList.add("hidden");
  if (!msg) return;
  const target = isError ? errEl : okEl;
  target.textContent = msg;
  target.classList.remove("hidden");
}

function renderAdminView() {
  const gate = $("admin-gate");
  const consoleEl = $("admin-console");
  const signoutTop = $("btn-admin-signout");
  const gateSignout = $("btn-gate-signout");
  const googleBtn = $("btn-google-signin");
  const cfgNote = $("admin-config-note");

  $("admin-topbar-sub").textContent = state.isVerifiedAdmin ? "Owner Verified • Cloud Write" : "Secure Owner Login";
  signoutTop.classList.toggle("hidden", !state.currentUser);
  cfgNote.classList.toggle("hidden", state.firebaseEnabled);

  if (!state.isVerifiedAdmin) {
    gate.classList.remove("hidden");
    consoleEl.classList.add("hidden");
    if (!state.currentUser) {
      $("admin-gate-title").textContent = "Owner Admin Access";
      $("admin-gate-desc").textContent =
        "Public calculator and calendar tools remain completely free without login. Sign in with the verified owner Google account to manage official GH/RH holidays, rules, and backups.";
      googleBtn.classList.remove("hidden");
      googleBtn.disabled = !state.firebaseEnabled;
      gateSignout.classList.add("hidden");
    } else {
      $("admin-gate-title").textContent = "Unauthorized Account";
      $("admin-gate-desc").textContent =
        "Only the verified owner account can modify shared cloud data. Please sign out and switch to the owner account.";
      googleBtn.classList.add("hidden");
      gateSignout.classList.remove("hidden");
    }
    return;
  }

  gate.classList.add("hidden");
  consoleEl.classList.remove("hidden");
  renderAdminHolidays();
  renderAdminRules();
  renderAdminBackups();
  renderAdminSystem();
}

function renderAdminHolidays() {
  const q = ($("admin-holiday-search").value || "").trim().toLowerCase();
  const list = q
    ? state.holidays.filter((h) => h.name.toLowerCase().includes(q) || h.date.includes(q) || h.type.toLowerCase().includes(q))
    : state.holidays;

  $("admin-holiday-count").textContent = `${list.length} holidays shown`;
  const wrap = $("admin-holiday-list");
  wrap.replaceChildren();
  list.forEach((item) => {
    const card = makeEl("div", "admin-item-card");
    const info = makeEl("div", "admin-item-info");
    info.appendChild(makeEl("div", "holiday-list-name", item.name));
    info.appendChild(makeEl("div", "holiday-list-meta", `${item.date} • ${item.type}`));

    const actions = makeEl("div", "admin-item-actions");
    actions.appendChild(makeEl("span", badgeClass(item.type), item.type));

    const editBtn = makeEl("button", "icon-action-btn", "✏️");
    editBtn.type = "button";
    editBtn.setAttribute("aria-label", `Edit ${item.name}`);
    editBtn.addEventListener("click", () => openHolidayModal(item, false));

    const delBtn = makeEl("button", "icon-action-btn", "🗑️");
    delBtn.type = "button";
    delBtn.setAttribute("aria-label", `Delete ${item.name}`);
    delBtn.addEventListener("click", async () => {
      try {
        await deleteHolidayCloud(item.id);
        state.holidays = state.holidays.filter((h) => h.id !== item.id);
        saveCache();
        showAdminMessage("Holiday deleted from cloud.");
        renderAdminHolidays();
      } catch (e) {
        showAdminMessage(e.message || "Failed to delete holiday.", true);
      }
    });

    actions.append(editBtn, delBtn);
    card.append(info, actions);
    wrap.appendChild(card);
  });
}

function renderRuleToggles(containerId, fields) {
  const wrap = $(containerId);
  wrap.replaceChildren();
  for (const [key, label] of fields) {
    const row = makeEl("label", "rule-row");
    row.appendChild(makeEl("span", "", label));
    const cb = document.createElement("input");
    cb.type = "checkbox";
    cb.checked = Boolean(state.draftRules[key]);
    cb.addEventListener("change", () => {
      state.draftRules[key] = cb.checked;
    });
    row.appendChild(cb);
    wrap.appendChild(row);
  }
}

function renderAdminRules() {
  if (!state.draftRules) state.draftRules = { ...state.rules };
  $("rule-quota-val").textContent = String(state.draftRules.rhAnnualQuota);
  renderRuleToggles("rules-cl-list", [
    ["saturdayDepartureStartsMonday", "Saturday departure starts Monday"],
    ["skipSundayOnClStart", "Skip prefix Sunday on CL start"],
    ["skipGhOnClStart", "Skip prefix GH on CL start"],
    ["skipRhOnClStart", "Skip prefix RH on CL start"],
    ["clSundayNotDeducted", "Sundays not deducted in CL"],
    ["clGhNotDeducted", "GH not deducted in CL"],
    ["clAutoUseRh", "Auto-use RH quota during CL"]
  ]);
  renderRuleToggles("rules-el-list", [
    ["elSundayCounts", "Sundays inside EL count as EL"],
    ["excludeSundayBeforeEl", "Exclude Sunday before EL starts"],
    ["excludeSundayAfterEl", "Exclude Sunday after EL ends"],
    ["elGhCounts", "GH inside EL counts as EL"],
    ["elRhCounts", "RH inside EL counts as EL"]
  ]);
  renderRuleToggles("rules-join-list", [
    ["saturdayEndJoinsMonday", "Saturday end joins Monday"],
    ["joinSkipSunday", "Joining skips Sunday"],
    ["joinSkipMondayGh", "Monday GH shifts joining to Tuesday"],
    ["joinSkipAnyGh", "Any GH shifts joining day"]
  ]);
  $("rule-welcome").value = state.draftRules.welcomeMessage || "";
  $("rule-official-note").value = state.draftRules.officialNote || "";
}

function renderAdminBackups() {
  $("backup-label-input").value = $("backup-label-input").value || `Backup ${todayIso()}`;
  $("backup-list-heading").textContent = `Saved Cloud Snapshots (${state.backups.length})`;
  const wrap = $("admin-backup-list");
  wrap.replaceChildren();
  for (const b of state.backups) {
    const card = makeEl("div", "admin-item-card");
    const info = makeEl("div", "admin-item-info");
    info.appendChild(makeEl("div", "holiday-list-name", b.label || "Snapshot"));
    info.appendChild(makeEl("div", "holiday-list-meta", `${b.holidayCount || 0} holidays • Owner Snapshot`));

    const actions = makeEl("div", "admin-item-actions");
    const restoreBtn = makeEl("button", "icon-action-btn", "♻️");
    restoreBtn.type = "button";
    restoreBtn.setAttribute("aria-label", "Restore backup");
    restoreBtn.addEventListener("click", () => handleRestoreJson(b.payloadJson));

    const delBtn = makeEl("button", "icon-action-btn", "🗑️");
    delBtn.type = "button";
    delBtn.setAttribute("aria-label", "Delete backup");
    delBtn.addEventListener("click", async () => {
      try {
        await deleteCloudBackup(b.id);
        showAdminMessage("Cloud backup deleted.");
      } catch (e) {
        showAdminMessage(e.message || "Delete failed.", true);
      }
    });

    actions.append(restoreBtn, delBtn);
    card.append(info, actions);
    wrap.appendChild(card);
  }
}

function renderAdminSystem() {
  const gh = state.holidays.filter((h) => h.type === "GH").length;
  const rh = state.holidays.filter((h) => h.type === "RH").length;
  const overlaps = [...buildHolidayIndex(state.holidays).values()].filter((v) => v.hasOverlap).length;
  const rows = [
    ["App Name", "BSF LEAVE CALC"],
    ["Author Credit", "CT/GD SAIYEDIL MOLLA"],
    ["Signed-in Admin", state.currentUser ? "Verified Owner" : "—"],
    ["Access Policy", "Owner Account Only"],
    ["Sync Status", state.syncText || "Ready"],
    ["Total Holidays", String(state.holidays.length)],
    ["GH / RH / Overlaps", `${gh} GH • ${rh} RH • ${overlaps} Overlap`],
    ["Annual RH Quota", `${state.rules.rhAnnualQuota} per year`],
    ["Security Mode", "Public Read / Verified Owner Write"]
  ];
  const grid = $("admin-system-rows");
  grid.replaceChildren();
  for (const [k, v] of rows) {
    const r = makeEl("div", "sys-row");
    r.append(makeEl("span", "", k), makeEl("strong", "", v));
    grid.appendChild(r);
  }
}

function openHolidayModal(item, isNew) {
  state.editingIsNew = isNew;
  state.editingHolidayId = isNew ? "" : item.id;
  state.editingType = item.type === "RH" ? "RH" : "GH";
  $("holiday-modal-title").textContent = isNew ? "Add Official Holiday" : "Edit Holiday";
  $("edit-hol-name").value = item.name || "";
  $("edit-hol-date").value = item.date || "2027-01-01";
  $("edit-hol-notes").value = item.notes || "";
  $("edit-hol-error").classList.add("hidden");
  $("edit-type-gh").classList.toggle("selected", state.editingType === "GH");
  $("edit-type-rh").classList.toggle("selected", state.editingType === "RH");
  $("holiday-modal").classList.remove("hidden");
}

async function handleRestoreJson(raw) {
  try {
    const parsed = parseBackupJson(raw);
    const count = await restoreBackupToCloud(parsed);
    state.holidays = parsed.holidays;
    state.rules = parsed.settings;
    state.draftRules = { ...parsed.settings };
    saveCache();
    showAdminMessage(`Restored ${count} holidays & rules cleanly.`);
    renderAdminView();
  } catch (e) {
    showAdminMessage(e.message || "Restore failed.", true);
  }
}

/* ============ PWA INSTALL PROMPT ============ */
function setupPwaInstall() {
  if ("serviceWorker" in navigator) {
    navigator.serviceWorker.register("./sw.js").catch(() => {});
  }

  const banner = $("install-banner");
  const isStandalone =
    window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone === true;

  if (!isStandalone) {
    window.addEventListener("beforeinstallprompt", (e) => {
      e.preventDefault();
      state.deferredInstallPrompt = e;
      $("install-banner-sub").textContent = "Add to your home screen for quick offline access.";
      $("install-btn").classList.remove("hidden");
      banner.classList.remove("hidden");
    });

    const isIos = /iphone|ipad|ipod/i.test(navigator.userAgent);
    if (isIos) {
      $("install-banner-sub").textContent = "Tap Share (↑) then \"Add to Home Screen\".";
      $("install-btn").classList.add("hidden");
      banner.classList.remove("hidden");
    }
  }

  $("install-btn").addEventListener("click", async () => {
    if (!state.deferredInstallPrompt) return;
    state.deferredInstallPrompt.prompt();
    await state.deferredInstallPrompt.userChoice;
    state.deferredInstallPrompt = null;
    banner.classList.add("hidden");
  });

  $("install-dismiss").addEventListener("click", () => banner.classList.add("hidden"));
}

/* ============ EVENT WIRING ============ */
function bindEvents() {
  document.querySelectorAll("[data-nav]").forEach((btn) => {
    btn.addEventListener("click", () => navigate(btn.dataset.nav));
  });

  window.addEventListener("hashchange", () => {
    const h = location.hash.replace("#", "") || "home";
    navigate(h, false);
  });

  // Sync pill & calendar refresh
  const handleRefresh = async () => {
    if (!state.firebaseEnabled) {
      updateSyncUI(false, `Offline Cache • ${state.holidays.length} Holidays • RH: ${state.rules.rhAnnualQuota}`);
      return;
    }
    updateSyncUI(false, "Syncing calendar…");
    try {
      const res = await refreshPublicOnce();
      if (res?.holidays?.length) state.holidays = res.holidays;
      if (res?.settings) state.rules = res.settings;
      saveCache();
      updateSyncUI(true, `Synced • ${state.holidays.length} Holidays • RH: ${state.rules.rhAnnualQuota}`);
      if (state.screen === "calendar") renderCalendar();
    } catch {
      updateSyncUI(false, `Offline Cache • ${state.holidays.length} Holidays • RH: ${state.rules.rhAnnualQuota}`);
    }
  };
  $("sync-status-pill").addEventListener("click", handleRefresh);
  $("btn-cal-sync").addEventListener("click", handleRefresh);

  // Leave Calculator controls
  document.querySelectorAll("[data-leave-type]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.leaveType = btn.dataset.leaveType;
      $("btn-type-cl").classList.toggle("selected", state.leaveType === "CL");
      $("btn-type-el").classList.toggle("selected", state.leaveType === "EL");
    });
  });

  $("days-dec").addEventListener("click", () => {
    const cur = parseInt($("input-days").value, 10) || 1;
    $("input-days").value = String(Math.max(1, cur - 1));
  });
  $("days-inc").addEventListener("click", () => {
    const cur = parseInt($("input-days").value, 10) || 1;
    $("input-days").value = String(Math.min(365, cur + 1));
  });

  $("input-departure").addEventListener("change", () => {
    const dep = $("input-departure").value;
    if ($("input-manual-start").value < dep) {
      $("input-manual-start").value = dep;
    }
    syncCalculatorMeta();
  });

  $("rh-dec").addEventListener("click", () => {
    state.previouslyUsedRh = Math.max(0, state.previouslyUsedRh - 1);
    syncCalculatorMeta();
  });
  $("rh-inc").addEventListener("click", () => {
    state.previouslyUsedRh = Math.min(state.rules.rhAnnualQuota, state.previouslyUsedRh + 1);
    syncCalculatorMeta();
  });

  document.querySelectorAll("[data-mode]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.mode = btn.dataset.mode;
      $("btn-mode-auto").classList.toggle("selected", state.mode === "AUTO");
      $("btn-mode-manual").classList.toggle("selected", state.mode === "MANUAL");
      $("manual-start-wrap").classList.toggle("hidden", state.mode !== "MANUAL");
    });
  });

  $("leave-form").addEventListener("submit", (e) => {
    e.preventDefault();
    runCalculation();
  });

  $("btn-download-pdf").addEventListener("click", () => {
    if (state.lastResult) buildAndPrintReport(state.lastResult, state.rules.officialNote);
  });
  $("btn-print-report").addEventListener("click", () => {
    if (state.lastResult) buildAndPrintReport(state.lastResult, state.rules.officialNote);
  });

  // Holiday Calendar controls
  document.querySelectorAll("[data-cal-filter]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.calFilter = btn.dataset.calFilter;
      document.querySelectorAll("[data-cal-filter]").forEach((b) => b.classList.toggle("selected", b === btn));
      renderCalendar();
    });
  });
  $("cal-year-prev").addEventListener("click", () => { state.calYear = Math.max(2020, state.calYear - 1); renderCalendar(); });
  $("cal-year-next").addEventListener("click", () => { state.calYear = Math.min(2050, state.calYear + 1); renderCalendar(); });
  $("cal-year-reset").addEventListener("click", () => { state.calYear = 2027; renderCalendar(); });
  $("cal-month-prev").addEventListener("click", () => {
    if (state.calMonth === 1) { state.calMonth = 12; state.calYear = Math.max(2020, state.calYear - 1); }
    else state.calMonth--;
    renderCalendar();
  });
  $("cal-month-next").addEventListener("click", () => {
    if (state.calMonth === 12) { state.calMonth = 1; state.calYear = Math.min(2050, state.calYear + 1); }
    else state.calMonth++;
    renderCalendar();
  });

  // Standard Calculator controls
  $("std-keypad").addEventListener("click", (e) => {
    const btn = e.target.closest("button");
    if (!btn) return;
    if (btn.dataset.digit !== undefined) {
      state.stdCalc = inputDigit(state.stdCalc, btn.dataset.digit);
    } else {
      const k = btn.dataset.key;
      if (k === "AC") state.stdCalc = clearCalc();
      else if (k === "DEL") state.stdCalc = deleteLast(state.stdCalc);
      else if (k === "%") state.stdCalc = applyPercent(state.stdCalc);
      else if (k === "SIGN") state.stdCalc = toggleSign(state.stdCalc);
      else if (k === "DOT") state.stdCalc = inputDecimal(state.stdCalc);
      else if (k === "EQ") state.stdCalc = evaluateCalc(state.stdCalc);
      else if (["ADD", "SUBTRACT", "MULTIPLY", "DIVIDE"].includes(k)) {
        state.stdCalc = inputOperator(state.stdCalc, k);
      }
    }
    renderStdCalc();
  });

  // Admin auth
  $("btn-google-signin").addEventListener("click", async () => {
    $("admin-auth-alert").classList.add("hidden");
    try {
      await signInAdminWithGoogle();
    } catch (e) {
      $("admin-auth-alert").textContent = e.message || "Sign-in failed.";
      $("admin-auth-alert").classList.remove("hidden");
    }
  });
  const doSignOut = async () => {
    await signOutAdmin();
    state.isVerifiedAdmin = false;
    state.currentUser = null;
    if (state.unsubBackups) { state.unsubBackups(); state.unsubBackups = null; }
    state.backups = [];
    renderAdminView();
  };
  $("btn-admin-signout").addEventListener("click", doSignOut);
  $("btn-gate-signout").addEventListener("click", doSignOut);

  // Admin tabs
  document.querySelectorAll("[data-admin-tab]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const t = btn.dataset.adminTab;
      document.querySelectorAll("[data-admin-tab]").forEach((b) => b.classList.toggle("active", b === btn));
      document.querySelectorAll(".admin-tab-panel").forEach((p) => p.classList.toggle("active", p.id === `admin-tab-${t}`));
    });
  });

  $("admin-holiday-search").addEventListener("input", renderAdminHolidays);
  $("btn-add-holiday").addEventListener("click", () => {
    openHolidayModal({ name: "", date: "2027-01-01", type: "GH", notes: "" }, true);
  });
  $("btn-seed-2027").addEventListener("click", async () => {
    try {
      const n = await seed2027ToCloud();
      state.holidays = [...SEED_HOLIDAYS_2027];
      saveCache();
      showAdminMessage(`Published ${n} official 2027 holidays to cloud.`);
      renderAdminHolidays();
    } catch (e) {
      showAdminMessage(e.message || "Seed failed.", true);
    }
  });

  // Holiday modal
  document.querySelectorAll("[data-edit-type]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.editingType = btn.dataset.editType;
      $("edit-type-gh").classList.toggle("selected", state.editingType === "GH");
      $("edit-type-rh").classList.toggle("selected", state.editingType === "RH");
    });
  });
  $("btn-hol-cancel").addEventListener("click", () => $("holiday-modal").classList.add("hidden"));
  $("btn-hol-save").addEventListener("click", async () => {
    const err = $("edit-hol-error");
    err.classList.add("hidden");
    try {
      const saved = await upsertHolidayCloud(
        {
          id: state.editingHolidayId,
          name: $("edit-hol-name").value,
          date: $("edit-hol-date").value,
          type: state.editingType,
          notes: $("edit-hol-notes").value
        },
        state.editingIsNew
      );
      if (state.editingIsNew) state.holidays.push(saved);
      else state.holidays = state.holidays.map((h) => (h.id === saved.id ? saved : h));
      state.holidays.sort((a, b) => a.date.localeCompare(b.date) || a.type.localeCompare(b.type) || a.name.localeCompare(b.name));
      saveCache();
      $("holiday-modal").classList.add("hidden");
      showAdminMessage(state.editingIsNew ? "Holiday added & synced." : "Holiday updated & synced.");
      renderAdminHolidays();
    } catch (e) {
      err.textContent = e.message || "Failed to save holiday.";
      err.classList.remove("hidden");
    }
  });

  // Rules controls
  $("rule-quota-dec").addEventListener("click", () => {
    if (!state.draftRules) state.draftRules = { ...state.rules };
    state.draftRules.rhAnnualQuota = Math.max(0, state.draftRules.rhAnnualQuota - 1);
    $("rule-quota-val").textContent = String(state.draftRules.rhAnnualQuota);
  });
  $("rule-quota-inc").addEventListener("click", () => {
    if (!state.draftRules) state.draftRules = { ...state.rules };
    state.draftRules.rhAnnualQuota = Math.min(10, state.draftRules.rhAnnualQuota + 1);
    $("rule-quota-val").textContent = String(state.draftRules.rhAnnualQuota);
  });
  $("btn-save-rules").addEventListener("click", async () => {
    try {
      if (!state.draftRules) state.draftRules = { ...state.rules };
      state.draftRules.welcomeMessage = $("rule-welcome").value.trim() || DEFAULT_RULES.welcomeMessage;
      state.draftRules.officialNote = $("rule-official-note").value.trim();
      await saveSettingsCloud(state.draftRules);
      state.rules = { ...state.draftRules };
      saveCache();
      updateSyncUI(true, `Synced • ${state.holidays.length} Holidays • RH: ${state.rules.rhAnnualQuota}`);
      showAdminMessage("Calculation rules saved & synced globally.");
    } catch (e) {
      showAdminMessage(e.message || "Failed to save rules.", true);
    }
  });

  // Backups
  $("btn-create-backup").addEventListener("click", async () => {
    try {
      const json = exportBackupJson(state.holidays, state.rules);
      await createCloudBackup($("backup-label-input").value, state.holidays.length, json);
      showAdminMessage("Cloud backup snapshot created.");
    } catch (e) {
      showAdminMessage(e.message || "Backup failed.", true);
    }
  });
  $("btn-export-json").addEventListener("click", () => {
    downloadTextFile(`bsf_leave_backup_${todayIso()}.json`, exportBackupJson(state.holidays, state.rules));
  });
  $("input-import-json").addEventListener("change", async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const raw = await file.text();
    await handleRestoreJson(raw);
    e.target.value = "";
  });
}

/* ============ BOOTSTRAP ============ */
async function init() {
  bindEvents();
  setupPwaInstall();
  updateSyncUI(false, `Offline Cache • ${state.holidays.length} Holidays • RH: ${state.rules.rhAnnualQuota}`);
  renderStdCalc();

  const initialHash = location.hash.replace("#", "");
  if (initialHash) navigate(initialHash, false);

  try {
    const fb = await initFirebaseIfConfigured();
    state.firebaseEnabled = fb.enabled;
    if (fb.enabled) {
      subscribePublicData({
        onHolidays: (items) => {
          state.holidays = items;
          saveCache();
          if (state.screen === "calendar") renderCalendar();
          if (state.screen === "admin" && state.isVerifiedAdmin) renderAdminHolidays();
        },
        onSettings: (cfg) => {
          state.rules = cfg;
          saveCache();
          updateSyncUI(true, `Synced • ${state.holidays.length} Holidays • RH: ${state.rules.rhAnnualQuota}`);
        },
        onSyncStatus: ({ synced, text }) => updateSyncUI(synced, `${text} • RH: ${state.rules.rhAnnualQuota}`)
      });

      onAdminAuthChange(async (user) => {
        state.currentUser = user;
        if (state.unsubBackups) { state.unsubBackups(); state.unsubBackups = null; }
        if (user) {
          state.isVerifiedAdmin = await probeAdminAuthorization();
          if (state.isVerifiedAdmin) {
            state.unsubBackups = subscribeBackups(
              (list) => { state.backups = list; if (state.screen === "admin") renderAdminBackups(); },
              (err) => showAdminMessage(err.message || "Failed to load backups.", true)
            );
          }
        } else {
          state.isVerifiedAdmin = false;
          state.backups = [];
        }
        if (state.screen === "admin") renderAdminView();
      });
    }
  } catch {
    updateSyncUI(false, `Offline Cache • ${state.holidays.length} Holidays • RH: ${state.rules.rhAnnualQuota}`);
  }
}

init();
