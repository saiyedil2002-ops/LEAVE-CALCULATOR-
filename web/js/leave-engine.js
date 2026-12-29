/**
 * Pure, deterministic CL/EL leave calculation engine matching the Android app 1:1.
 * Timezone-safe proleptic Gregorian ISO date helpers (YYYY-MM-DD).
 */

const MONTH_SHORT = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
const MONTH_FULL = [
  "January", "February", "March", "April", "May", "June",
  "July", "August", "September", "October", "November", "December"
];
const DAY_SHORT = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
const DAY_FULL = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"];

export function isLeapYear(year) {
  return (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;
}

export function daysInMonth(year, month) {
  if (month === 2) return isLeapYear(year) ? 29 : 28;
  if ([4, 6, 9, 11].includes(month)) return 30;
  return 31;
}

export function monthShortName(month) {
  return MONTH_SHORT[Math.max(0, Math.min(11, month - 1))];
}

export function monthFullName(month) {
  return MONTH_FULL[Math.max(0, Math.min(11, month - 1))];
}

export function parseIsoDate(iso) {
  if (typeof iso !== "string") return null;
  const m = iso.trim().match(/^(\d{4})-(\d{2})-(\d{2})$/);
  if (!m) return null;
  const year = Number(m[1]);
  const month = Number(m[2]);
  const day = Number(m[3]);
  if (year < 1900 || year > 2200) return null;
  if (month < 1 || month > 12) return null;
  if (day < 1 || day > daysInMonth(year, month)) return null;
  return { year, month, day };
}

export function toIsoDate(d) {
  return `${String(d.year).padStart(4, "0")}-${String(d.month).padStart(2, "0")}-${String(d.day).padStart(2, "0")}`;
}

export function toEpochDay(d) {
  return Math.floor(Date.UTC(d.year, d.month - 1, d.day) / 86400000);
}

export function fromEpochDay(epochDay) {
  const dt = new Date(epochDay * 86400000);
  return { year: dt.getUTCFullYear(), month: dt.getUTCMonth() + 1, day: dt.getUTCDate() };
}

export function addDays(d, delta) {
  return fromEpochDay(toEpochDay(d) + delta);
}

export function daysBetween(a, b) {
  return toEpochDay(b) - toEpochDay(a);
}

export function dayOfWeekIndex(d) {
  // 0 = Sun, 1 = Mon, ... 6 = Sat
  return new Date(Date.UTC(d.year, d.month - 1, d.day)).getUTCDay();
}

export function dayShort(d) {
  return DAY_SHORT[dayOfWeekIndex(d)];
}

export function dayFull(d) {
  return DAY_FULL[dayOfWeekIndex(d)];
}

export function isSunday(d) {
  return dayOfWeekIndex(d) === 0;
}

export function isSaturday(d) {
  return dayOfWeekIndex(d) === 6;
}

export function isMonday(d) {
  return dayOfWeekIndex(d) === 1;
}

export function formatDisplayDate(d) {
  return `${String(d.day).padStart(2, "0")} ${monthShortName(d.month)} ${String(d.year).padStart(4, "0")}`;
}

export function formatShortDate(d) {
  return `${String(d.day).padStart(2, "0")} ${monthShortName(d.month)}`;
}

export function todayIso() {
  const now = new Date();
  return toIsoDate({ year: now.getFullYear(), month: now.getMonth() + 1, day: now.getDate() });
}

export function buildHolidayIndex(holidays) {
  const map = new Map();
  for (const h of holidays) {
    const parsed = parseIsoDate(h.date);
    if (!parsed) continue;
    const key = toIsoDate(parsed);
    let entry = map.get(key);
    if (!entry) {
      entry = { ghNames: [], rhNames: [] };
      map.set(key, entry);
    }
    if (String(h.type).toUpperCase() === "GH") {
      entry.ghNames.push(h.name);
    } else {
      entry.rhNames.push(h.name);
    }
  }
  const result = new Map();
  for (const [key, val] of map.entries()) {
    const hasGh = val.ghNames.length > 0;
    const hasRh = val.rhNames.length > 0;
    const hasOverlap = hasGh && hasRh;
    const badgeLabel = hasOverlap ? "GH + RH" : hasGh ? "GH" : hasRh ? "RH" : "—";
    const parts = [];
    if (hasGh) parts.push(...val.ghNames.map((n) => `${n} (GH)`));
    if (hasRh) parts.push(...val.rhNames.map((n) => `${n} (RH)`));
    result.set(key, {
      ghNames: val.ghNames,
      rhNames: val.rhNames,
      hasGh,
      hasRh,
      hasOverlap,
      badgeLabel,
      combinedNames: parts.join(" • ")
    });
  }
  return result;
}

const EMPTY_DAY_INFO = {
  ghNames: [],
  rhNames: [],
  hasGh: false,
  hasRh: false,
  hasOverlap: false,
  badgeLabel: "—",
  combinedNames: ""
};

export function calculateLeave(request, holidays, config) {
  const requestedDays = Number(request.requestedDays);
  if (!Number.isInteger(requestedDays) || requestedDays < 1 || requestedDays > 365) {
    throw new Error("Enter valid leave days between 1 and 365.");
  }
  const previouslyUsedRh = Number(request.previouslyUsedRh);
  if (!Number.isInteger(previouslyUsedRh) || previouslyUsedRh < 0 || previouslyUsedRh > config.rhAnnualQuota) {
    throw new Error(`Previously used RH must be between 0 and ${config.rhAnnualQuota}.`);
  }
  const departure = parseIsoDate(request.departureDate);
  if (!departure) throw new Error("Select a valid departure date.");

  const leaveType = request.leaveType === "EL" ? "EL" : "CL";
  const mode = request.mode === "MANUAL" ? "MANUAL" : "AUTO";
  const manualStart = mode === "MANUAL" && request.manualEffectiveStartDate
    ? parseIsoDate(request.manualEffectiveStartDate)
    : null;
  if (mode === "MANUAL" && request.manualEffectiveStartDate && !manualStart) {
    throw new Error("Select a valid manual effective start date.");
  }
  if (manualStart && toEpochDay(manualStart) < toEpochDay(departure)) {
    throw new Error("Effective start date cannot be before departure date.");
  }

  const manualSelectedRh = new Set(request.manualSelectedRhDates || []);
  const holidayMap = buildHolidayIndex(holidays);
  const explanations = [];
  const ledger = [];

  const depInfo = holidayMap.get(toIsoDate(departure)) || EMPTY_DAY_INFO;
  ledger.push({
    date: departure,
    iso: toIsoDate(departure),
    dayShort: dayShort(departure),
    holidayTypeLabel: depInfo.badgeLabel,
    holidayNames: depInfo.combinedNames,
    status: "Departure Date",
    leaveDeduction: 0,
    runningBalance: requestedDays,
    category: "DEPARTURE"
  });

  const rhUsedByYear = new Map();
  rhUsedByYear.set(departure.year, previouslyUsedRh);

  const rhRemainingForYear = (yr) => Math.max(0, config.rhAnnualQuota - (rhUsedByYear.get(yr) || 0));
  const consumeRhForYear = (yr) => rhUsedByYear.set(yr, (rhUsedByYear.get(yr) || 0) + 1);

  let totalRhUsed = 0;
  const availableRhInWindow = [];
  const seenRhDates = new Set();

  // --- 1. Effective Start Date (Departure Rules) ---
  let cursor;
  if (mode === "MANUAL" && manualStart) {
    cursor = manualStart;
    explanations.push(
      `Manual mode: Effective leave start date set directly to ${formatDisplayDate(cursor)} (${dayFull(cursor)}).`
    );
  } else {
    if (isSaturday(departure) && config.saturdayDepartureStartsMonday) {
      const skippedSun = addDays(departure, 1);
      const sunInfo = holidayMap.get(toIsoDate(skippedSun)) || EMPTY_DAY_INFO;
      ledger.push({
        date: skippedSun,
        iso: toIsoDate(skippedSun),
        dayShort: dayShort(skippedSun),
        holidayTypeLabel: sunInfo.badgeLabel,
        holidayNames: sunInfo.combinedNames,
        status: "Sunday (Prefix Excluded)",
        leaveDeduction: 0,
        runningBalance: requestedDays,
        category: "PREFIX_SKIP"
      });
      cursor = addDays(departure, 2);
      explanations.push(
        `Departure is Saturday (${formatDisplayDate(departure)}); effective leave count moves to Monday (${formatDisplayDate(cursor)}) skipping Sunday.`
      );
    } else {
      cursor = addDays(departure, config.defaultStartOffsetDays);
      const note = config.defaultStartOffsetDays === 0
        ? "same day as departure"
        : config.defaultStartOffsetDays === 1
          ? "day after departure"
          : `${config.defaultStartOffsetDays} days after departure`;
      explanations.push(`Initial candidate start date is ${formatDisplayDate(cursor)} (${note}).`);
    }

    let prefixGuard = 0;
    while (prefixGuard < 30) {
      prefixGuard++;
      const cIso = toIsoDate(cursor);
      const info = holidayMap.get(cIso) || EMPTY_DAY_INFO;
      const shouldSkipSun = leaveType === "CL"
        ? isSunday(cursor) && config.skipSundayOnClStart
        : isSunday(cursor) && config.excludeSundayBeforeEl;
      const shouldSkipGh = leaveType === "CL" && info.hasGh && config.skipGhOnClStart;
      const shouldSkipRhPrefix = leaveType === "CL" &&
        !isSunday(cursor) && !info.hasGh && info.hasRh &&
        config.skipRhOnClStart && config.clAutoUseRh &&
        rhRemainingForYear(cursor.year) > 0;

      if (shouldSkipSun) {
        ledger.push({
          date: cursor,
          iso: cIso,
          dayShort: dayShort(cursor),
          holidayTypeLabel: info.badgeLabel,
          holidayNames: info.combinedNames,
          status: leaveType === "EL" ? "Sunday Before EL (Excluded)" : "Sunday (Prefix Excluded)",
          leaveDeduction: 0,
          runningBalance: requestedDays,
          category: "PREFIX_SKIP"
        });
        explanations.push(`Skipped prefix Sunday ${formatDisplayDate(cursor)} before effective start.`);
        cursor = addDays(cursor, 1);
      } else if (shouldSkipGh) {
        ledger.push({
          date: cursor,
          iso: cIso,
          dayShort: dayShort(cursor),
          holidayTypeLabel: info.badgeLabel,
          holidayNames: info.combinedNames,
          status: "GH (Prefix Excluded)",
          leaveDeduction: 0,
          runningBalance: requestedDays,
          category: "PREFIX_SKIP"
        });
        explanations.push(`Skipped prefix GH (${info.ghNames.join(", ")}) on ${formatDisplayDate(cursor)}.`);
        cursor = addDays(cursor, 1);
      } else if (shouldSkipRhPrefix) {
        consumeRhForYear(cursor.year);
        totalRhUsed++;
        seenRhDates.add(cIso);
        holidays
          .filter((h) => h.date === cIso && String(h.type).toUpperCase() === "RH")
          .forEach((h) => availableRhInWindow.push(h));
        ledger.push({
          date: cursor,
          iso: cIso,
          dayShort: dayShort(cursor),
          holidayTypeLabel: info.badgeLabel,
          holidayNames: info.combinedNames,
          status: "RH Used (Prefix)",
          leaveDeduction: 0,
          runningBalance: requestedDays,
          category: "RH_USED"
        });
        explanations.push(
          `Applied RH quota for prefix RH (${info.rhNames.join(", ")}) on ${formatDisplayDate(cursor)} (0 CL deducted; ${rhRemainingForYear(cursor.year)} RH left in ${cursor.year}).`
        );
        cursor = addDays(cursor, 1);
      } else {
        break;
      }
    }
  }

  const effectiveStart = cursor;
  explanations.push(
    `Effective ${leaveType} start date: ${formatDisplayDate(effectiveStart)} (${dayFull(effectiveStart)}).`
  );

  // --- 2. Core Day-by-Day Leave Deduction Loop ---
  let remainingToDeduct = requestedDays;
  let actualDeducted = 0;
  let sundayCount = 0;
  let ghCount = 0;
  let current = effectiveStart;
  let leaveEnd = effectiveStart;
  let crossedYearBoundary = false;
  let guard = 0;

  while (remainingToDeduct > 0 && guard < 1000) {
    guard++;
    if (current.year !== departure.year && !crossedYearBoundary) {
      crossedYearBoundary = true;
      explanations.push(
        `Year changed to ${current.year}: RH annual quota resets to ${config.rhAnnualQuota} for ${current.year}.`
      );
    }

    const cIso = toIsoDate(current);
    const info = holidayMap.get(cIso) || EMPTY_DAY_INFO;
    if (isSunday(current)) sundayCount++;
    if (info.hasGh) ghCount++;

    const isRhEligibleForCl =
      leaveType === "CL" &&
      info.hasRh &&
      !(isSunday(current) && config.clSundayNotDeducted) &&
      !(info.hasGh && config.clGhNotDeducted);
    if (isRhEligibleForCl && !seenRhDates.has(cIso)) {
      seenRhDates.add(cIso);
      holidays
        .filter((h) => h.date === cIso && String(h.type).toUpperCase() === "RH")
        .forEach((h) => availableRhInWindow.push(h));
    }

    let row;
    if (leaveType === "CL") {
      if (isSunday(current) && config.clSundayNotDeducted) {
        row = {
          date: current, iso: cIso, dayShort: dayShort(current),
          holidayTypeLabel: info.badgeLabel, holidayNames: info.combinedNames,
          status: "Sunday (Not Deducted)", leaveDeduction: 0, runningBalance: remainingToDeduct,
          category: "SUNDAY_EXCLUDED"
        };
      } else if (info.hasGh && config.clGhNotDeducted) {
        row = {
          date: current, iso: cIso, dayShort: dayShort(current),
          holidayTypeLabel: info.badgeLabel, holidayNames: info.combinedNames,
          status: info.hasOverlap ? "GH+RH (GH Excluded)" : "GH (Not Deducted)",
          leaveDeduction: 0, runningBalance: remainingToDeduct, category: "GH_EXCLUDED"
        };
      } else if (info.hasRh) {
        const rem = rhRemainingForYear(current.year);
        const useRh = mode === "AUTO"
          ? config.clAutoUseRh && rem > 0
          : manualSelectedRh.has(cIso) && rem > 0;
        if (useRh) {
          consumeRhForYear(current.year);
          totalRhUsed++;
          row = {
            date: current, iso: cIso, dayShort: dayShort(current),
            holidayTypeLabel: info.badgeLabel, holidayNames: info.combinedNames,
            status: mode === "MANUAL" ? "RH Used (Selected)" : "RH Used (Auto)",
            leaveDeduction: 0, runningBalance: remainingToDeduct, category: "RH_USED"
          };
        } else {
          row = {
            date: current, iso: cIso, dayShort: dayShort(current),
            holidayTypeLabel: info.badgeLabel, holidayNames: info.combinedNames,
            status: rem <= 0 ? "CL (RH Quota Exhausted)" : "CL (RH Skipped)",
            leaveDeduction: 1, runningBalance: remainingToDeduct - 1, category: "LEAVE_DEDUCTED"
          };
        }
      } else {
        row = {
          date: current, iso: cIso, dayShort: dayShort(current),
          holidayTypeLabel: "—", holidayNames: "",
          status: "CL Deducted", leaveDeduction: 1, runningBalance: remainingToDeduct - 1,
          category: "LEAVE_DEDUCTED"
        };
      }
    } else {
      // EL
      if (isSunday(current) && !config.elSundayCounts) {
        row = {
          date: current, iso: cIso, dayShort: dayShort(current),
          holidayTypeLabel: info.badgeLabel, holidayNames: info.combinedNames,
          status: "Sunday (Excluded)", leaveDeduction: 0, runningBalance: remainingToDeduct,
          category: "SUNDAY_EXCLUDED"
        };
      } else if (info.hasGh && !config.elGhCounts) {
        row = {
          date: current, iso: cIso, dayShort: dayShort(current),
          holidayTypeLabel: info.badgeLabel, holidayNames: info.combinedNames,
          status: "GH (Excluded)", leaveDeduction: 0, runningBalance: remainingToDeduct,
          category: "GH_EXCLUDED"
        };
      } else if (info.hasRh && !config.elRhCounts) {
        row = {
          date: current, iso: cIso, dayShort: dayShort(current),
          holidayTypeLabel: info.badgeLabel, holidayNames: info.combinedNames,
          status: "RH (Excluded)", leaveDeduction: 0, runningBalance: remainingToDeduct,
          category: "RH_USED"
        };
      } else {
        let label = "EL Deducted";
        if (isSunday(current) && info.hasGh) label = "EL (Sun + GH)";
        else if (isSunday(current) && info.hasRh) label = "EL (Sun + RH)";
        else if (info.hasOverlap) label = "EL (GH + RH)";
        else if (isSunday(current)) label = "EL (Sunday)";
        else if (info.hasGh) label = "EL (GH)";
        else if (info.hasRh) label = "EL (RH)";
        row = {
          date: current, iso: cIso, dayShort: dayShort(current),
          holidayTypeLabel: info.badgeLabel, holidayNames: info.combinedNames,
          status: label, leaveDeduction: 1, runningBalance: remainingToDeduct - 1,
          category: "LEAVE_DEDUCTED"
        };
      }
    }

    if (row.leaveDeduction > 0) {
      remainingToDeduct -= row.leaveDeduction;
      actualDeducted += row.leaveDeduction;
    }
    ledger.push(row);
    leaveEnd = current;
    current = addDays(current, 1);
  }

  // --- 3. Joining Date Rules ---
  let joining = addDays(leaveEnd, 1);
  if (isSaturday(leaveEnd) && config.saturdayEndJoinsMonday) {
    const nextSun = addDays(leaveEnd, 1);
    const sunIso = toIsoDate(nextSun);
    const sunInfo = holidayMap.get(sunIso) || EMPTY_DAY_INFO;
    ledger.push({
      date: nextSun,
      iso: sunIso,
      dayShort: dayShort(nextSun),
      holidayTypeLabel: sunInfo.badgeLabel,
      holidayNames: sunInfo.combinedNames,
      status: leaveType === "EL" ? "Sunday After EL (Excluded)" : "Sunday (Suffix Excluded)",
      leaveDeduction: 0,
      runningBalance: 0,
      category: "SUFFIX_SKIP"
    });
    explanations.push(`Leave ends Saturday (${formatDisplayDate(leaveEnd)}); Sunday excluded so normal joining moves to Monday.`);
    joining = addDays(nextSun, 1);
  }

  let joinGuard = 0;
  while (joinGuard < 30) {
    joinGuard++;
    const jIso = toIsoDate(joining);
    const info = holidayMap.get(jIso) || EMPTY_DAY_INFO;
    const skipSun = isSunday(joining) && (leaveType === "EL" ? config.excludeSundayAfterEl : config.joinSkipSunday);
    const skipGh = info.hasGh && ((isMonday(joining) && config.joinSkipMondayGh) || config.joinSkipAnyGh);

    if (skipSun) {
      ledger.push({
        date: joining, iso: jIso, dayShort: dayShort(joining),
        holidayTypeLabel: info.badgeLabel, holidayNames: info.combinedNames,
        status: leaveType === "EL" ? "Sunday After EL (Excluded)" : "Sunday (Suffix Excluded)",
        leaveDeduction: 0, runningBalance: 0, category: "SUFFIX_SKIP"
      });
      explanations.push(`Sunday immediately after leave (${formatDisplayDate(joining)}) excluded; joining shifted to next day.`);
      joining = addDays(joining, 1);
    } else if (skipGh) {
      ledger.push({
        date: joining, iso: jIso, dayShort: dayShort(joining),
        holidayTypeLabel: info.badgeLabel, holidayNames: info.combinedNames,
        status: "GH (Joining Deferred)",
        leaveDeduction: 0, runningBalance: 0, category: "SUFFIX_SKIP"
      });
      explanations.push(
        `Joining date ${formatDisplayDate(joining)} (${dayFull(joining)}) is GH (${info.ghNames.join(", ")}); joining deferred to next day.`
      );
      joining = addDays(joining, 1);
    } else {
      break;
    }
  }

  const jIso = toIsoDate(joining);
  const joiningInfo = holidayMap.get(jIso) || EMPTY_DAY_INFO;
  ledger.push({
    date: joining, iso: jIso, dayShort: dayShort(joining),
    holidayTypeLabel: joiningInfo.badgeLabel, holidayNames: joiningInfo.combinedNames,
    status: "Joining (Morning)", leaveDeduction: 0, runningBalance: 0, category: "JOINING"
  });
  explanations.push(`Final joining date: ${formatDisplayDate(joining)} (${dayFull(joining)}) morning.`);

  const totalCalendarDays = Math.max(1, daysBetween(effectiveStart, leaveEnd) + 1);
  const endYearRhRemaining = rhRemainingForYear(leaveEnd.year);

  if (leaveType === "CL") {
    explanations.push(
      `CL summary: ${actualDeducted} deducted, ${sundayCount} Sunday(s), ${ghCount} GH day(s), ${totalRhUsed} RH used, ${endYearRhRemaining} RH remaining for ${leaveEnd.year}.`
    );
  } else {
    const counted = [];
    const excluded = [];
    if (config.elSundayCounts) counted.push("Sundays"); else excluded.push("Sundays");
    if (config.elGhCounts) counted.push("GH"); else excluded.push("GH");
    if (config.elRhCounts) counted.push("RH"); else excluded.push("RH");
    const summaryParts = [];
    if (counted.length) summaryParts.push(`${counted.join(", ")} inside EL count as EL`);
    if (excluded.length) summaryParts.push(`${excluded.join(", ")} excluded`);
    explanations.push(
      `EL summary: ${summaryParts.join("; ") || "Standard deduction applied"} (${actualDeducted} deducted). EL does not automatically consume RH quota (${endYearRhRemaining} RH remaining for ${leaveEnd.year}).`
    );
  }

  availableRhInWindow.sort((a, b) => a.date.localeCompare(b.date));

  return {
    departureDate: departure,
    effectiveStartDate: effectiveStart,
    leaveEndDate: leaveEnd,
    joiningDate: joining,
    leaveType,
    mode,
    requestedDays,
    actualDeductedDays: actualDeducted,
    totalCalendarDays,
    sundayCount,
    ghCount,
    rhUsed: totalRhUsed,
    rhRemaining: endYearRhRemaining,
    previouslyUsedRh,
    rhQuota: config.rhAnnualQuota,
    crossedYearBoundary,
    explanations,
    ledger,
    availableRhInWindow
  };
}
