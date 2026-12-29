/**
 * Official A4 printable/PDF report generator (XSS-safe DOM builder)
 * and JSON backup serializer/validator.
 */
import { formatDisplayDate, dayFull, parseIsoDate, toIsoDate, todayIso } from "./leave-engine.js";
import { DEFAULT_RULES } from "../data/seed-holidays-2027.js";

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined && text !== null) node.textContent = String(text);
  return node;
}

export function buildAndPrintReport(result, officialNote) {
  const container = document.getElementById("print-report");
  if (!container || !result) return;
  container.replaceChildren();

  const header = el("div", "pdf-header");
  const logo = document.createElement("img");
  logo.src = "./assets/bsf-crest.jpg";
  logo.alt = "BSF Leave Calc Emblem";
  logo.className = "pdf-logo";

  const titleWrap = el("div");
  titleWrap.appendChild(el("h1", "", "BSF LEAVE CALC"));
  titleWrap.appendChild(
    el("div", "pdf-sub", `OFFICIAL ${result.leaveType === "CL" ? "CASUAL LEAVE" : "EARNED LEAVE"} (${result.mode === "MANUAL" ? "MANUAL" : "AUTOMATIC"}) REPORT`)
  );
  titleWrap.appendChild(
    el("div", "pdf-meta", `Generated: ${formatDisplayDate(parseIsoDate(todayIso()))}   |   Created by CT/GD SAIYEDIL MOLLA`)
  );
  header.append(logo, titleWrap);
  container.appendChild(header);

  const summary = el("div", "pdf-summary-grid");
  const items = [
    ["LEAVE TYPE", `${result.leaveType} (${result.mode === "MANUAL" ? "Manual" : "Automatic"})`, false],
    ["DEPARTURE DATE", formatDisplayDate(result.departureDate), false],
    ["EFFECTIVE START", formatDisplayDate(result.effectiveStartDate), false],
    ["LEAVE END DATE", formatDisplayDate(result.leaveEndDate), false],
    ["FINAL JOINING", `${formatDisplayDate(result.joiningDate)} (${dayFull(result.joiningDate)})`, true],
    ["REQUESTED DAYS", `${result.requestedDays} day(s)`, false],
    ["ACTUAL DEDUCTED", `${result.actualDeductedDays} day(s)`, true],
    ["TOTAL CALENDAR", `${result.totalCalendarDays} day(s)`, false],
    ["SUNDAYS IN LEAVE", `${result.sundayCount}`, false],
    ["GH IN LEAVE", `${result.ghCount}`, false],
    ["RH USED", `${result.rhUsed} (prev: ${result.previouslyUsedRh})`, false],
    ["RH REMAINING", `${result.rhRemaining} / ${result.rhQuota}`, false]
  ];
  for (const [label, value, highlight] of items) {
    const cell = el("div", highlight ? "pdf-cell highlight" : "pdf-cell");
    cell.appendChild(el("span", "", label));
    cell.appendChild(el("strong", "", value));
    summary.appendChild(cell);
  }
  container.appendChild(summary);

  container.appendChild(el("div", "pdf-section-title", "Calculation Explanation"));
  const expList = el("ul", "pdf-explanations");
  for (const line of result.explanations) {
    expList.appendChild(el("li", "", line));
  }
  container.appendChild(expList);

  container.appendChild(el("div", "pdf-section-title", "Day-by-Day Leave Ledger"));
  const table = el("table", "pdf-table");
  const thead = document.createElement("thead");
  const headRow = document.createElement("tr");
  ["DATE", "DAY", "HOLIDAY", "STATUS", "DEDUCT", "BALANCE"].forEach((h) => headRow.appendChild(el("th", "", h)));
  thead.appendChild(headRow);
  table.appendChild(thead);

  const tbody = document.createElement("tbody");
  for (const row of result.ledger) {
    const tr = document.createElement("tr");
    tr.appendChild(el("td", "", formatDisplayDate(row.date)));
    tr.appendChild(el("td", "", row.dayShort));
    tr.appendChild(el("td", "", row.holidayTypeLabel));
    tr.appendChild(el("td", "", row.holidayNames ? `${row.status} (${row.holidayNames})` : row.status));
    tr.appendChild(el("td", "", row.leaveDeduction > 0 ? `-${row.leaveDeduction}` : "0"));
    tr.appendChild(el("td", "", `${row.runningBalance} left`));
    tbody.appendChild(tr);
  }
  table.appendChild(tbody);
  container.appendChild(table);

  const footer = el("div", "pdf-footer");
  footer.appendChild(el("span", "", officialNote || DEFAULT_RULES.officialNote));
  footer.appendChild(el("span", "", "Created by CT/GD SAIYEDIL MOLLA"));
  container.appendChild(footer);

  window.print();
}

export function exportBackupJson(holidays, settings) {
  return JSON.stringify(
    {
      version: 1,
      exportedAt: todayIso(),
      holidays: holidays.map((h) => ({
        id: h.id,
        name: h.name,
        date: h.date,
        type: h.type,
        year: h.year,
        notes: h.notes || ""
      })),
      settings: { ...DEFAULT_RULES, ...settings }
    },
    null,
    2
  );
}

export function parseBackupJson(raw) {
  const parsed = JSON.parse(raw);
  if (!Array.isArray(parsed.holidays)) {
    throw new Error("Backup JSON is missing a valid holidays array.");
  }
  const holidays = parsed.holidays.map((o, idx) => {
    const dateObj = parseIsoDate(o.date);
    if (!dateObj) throw new Error(`Invalid holiday date "${o.date}" at index ${idx}.`);
    const name = String(o.name || "").trim();
    if (!name) throw new Error(`Holiday name cannot be empty at index ${idx}.`);
    const iso = toIsoDate(dateObj);
    return {
      id: String(o.id || `imp_${idx}_${iso.replace(/-/g, "_")}`),
      name,
      date: iso,
      type: String(o.type).toUpperCase() === "GH" ? "GH" : "RH",
      year: Number(o.year) || dateObj.year,
      notes: String(o.notes || "")
    };
  });
  const settings = { ...DEFAULT_RULES, ...(parsed.settings || {}) };
  return { holidays, settings };
}

export function downloadTextFile(filename, content, mimeType = "application/json") {
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
