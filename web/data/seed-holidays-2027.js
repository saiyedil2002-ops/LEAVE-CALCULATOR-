/**
 * Official Central Government Holidays 2027 (DoPT O.M. F.No. 12/2/2023-JCA).
 * Preserves GH/RH overlap dates accurately (2027-04-15 and 2027-08-15).
 */
export const DEFAULT_RULES = {
  rhAnnualQuota: 2,
  saturdayDepartureStartsMonday: true,
  defaultStartOffsetDays: 1,
  skipSundayOnClStart: true,
  skipGhOnClStart: true,
  skipRhOnClStart: true,
  clSundayNotDeducted: true,
  clGhNotDeducted: true,
  clAutoUseRh: true,
  elSundayCounts: true,
  excludeSundayBeforeEl: true,
  excludeSundayAfterEl: true,
  elGhCounts: true,
  elRhCounts: true,
  saturdayEndJoinsMonday: true,
  joinSkipSunday: true,
  joinSkipMondayGh: true,
  joinSkipAnyGh: false,
  welcomeMessage:
    "Accurate CL & EL leave calculations, official GH/RH holiday synchronization, day-by-day ledger, and print-ready reports.",
  officialNote:
    "Lunar-dependent holiday dates (*) are subject to official notification. Always verify final leave orders with office records."
};

export const SEED_HOLIDAYS_2027 = [
  // --- 17 Gazetted Holidays (GH) ---
  { id: "gh_2027_01_26_1", name: "Republic Day", date: "2027-01-26", type: "GH", year: 2027, notes: "National Holiday" },
  { id: "gh_2027_03_10_1", name: "Id-ul-Fitr*", date: "2027-03-10", type: "GH", year: 2027, notes: "Subject to visibility of moon" },
  { id: "gh_2027_03_23_1", name: "Holi", date: "2027-03-23", type: "GH", year: 2027, notes: "" },
  { id: "gh_2027_03_26_1", name: "Good Friday", date: "2027-03-26", type: "GH", year: 2027, notes: "" },
  { id: "gh_2027_04_15_1", name: "Ram Navami", date: "2027-04-15", type: "GH", year: 2027, notes: "" },
  { id: "gh_2027_04_19_1", name: "Mahavir Jayanti", date: "2027-04-19", type: "GH", year: 2027, notes: "" },
  { id: "gh_2027_05_17_1", name: "Id-ul-Zuha (Bakrid)*", date: "2027-05-17", type: "GH", year: 2027, notes: "Subject to visibility of moon" },
  { id: "gh_2027_05_20_1", name: "Buddha Purnima", date: "2027-05-20", type: "GH", year: 2027, notes: "" },
  { id: "gh_2027_06_16_1", name: "Muharram*", date: "2027-06-16", type: "GH", year: 2027, notes: "Subject to visibility of moon" },
  { id: "gh_2027_08_15_1", name: "Independence Day", date: "2027-08-15", type: "GH", year: 2027, notes: "National Holiday (Sunday)" },
  { id: "gh_2027_08_15_2", name: "Milad-un-Nabi (Id-e-Milad)*", date: "2027-08-15", type: "GH", year: 2027, notes: "Subject to visibility of moon" },
  { id: "gh_2027_08_25_1", name: "Janmashtami (Vaishnav)", date: "2027-08-25", type: "GH", year: 2027, notes: "" },
  { id: "gh_2027_10_02_1", name: "Mahatma Gandhi's Birthday", date: "2027-10-02", type: "GH", year: 2027, notes: "National Holiday (Saturday)" },
  { id: "gh_2027_10_09_1", name: "Dussehra (Vijaya Dashmi)", date: "2027-10-09", type: "GH", year: 2027, notes: "Saturday" },
  { id: "gh_2027_10_29_1", name: "Diwali (Deepavali)", date: "2027-10-29", type: "GH", year: 2027, notes: "" },
  { id: "gh_2027_11_14_1", name: "Guru Nanak's Birthday", date: "2027-11-14", type: "GH", year: 2027, notes: "Sunday" },
  { id: "gh_2027_12_25_1", name: "Christmas Day", date: "2027-12-25", type: "GH", year: 2027, notes: "Saturday" },

  // --- 31 Restricted Holidays (RH) ---
  { id: "rh_2027_01_01_1", name: "New Year's Day", date: "2027-01-01", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_01_14_1", name: "Makar Sankranti / Magha Bihu", date: "2027-01-14", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_01_15_1", name: "Pongal / Guru Gobind Singh's Birthday", date: "2027-01-15", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_02_11_1", name: "Sri Panchami / Basant Panchami", date: "2027-02-11", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_02_19_1", name: "Shivaji Jayanti", date: "2027-02-19", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_02_20_1", name: "Guru Ravidas's Birthday", date: "2027-02-20", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_03_02_1", name: "Swami Dayananda Saraswati's Birthday", date: "2027-03-02", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_03_05_1", name: "Jamat-Ul-Vida", date: "2027-03-05", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_03_06_1", name: "Maha Shivratri", date: "2027-03-06", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_03_22_1", name: "Holika Dahan / Dolyatra", date: "2027-03-22", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_03_28_1", name: "Easter Sunday", date: "2027-03-28", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_04_07_1", name: "Chaitra Sukladi / Gudi Padava / Ugadi / Cheti Chand", date: "2027-04-07", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_04_14_1", name: "Vaisakhi / Vishu / Meshadi", date: "2027-04-14", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_04_15_1", name: "Vaisakhadi (Bengal) / Bahag Bihu (Assam)", date: "2027-04-15", type: "RH", year: 2027, notes: "Overlaps with GH Ram Navami" },
  { id: "rh_2027_05_09_1", name: "Guru Rabindranath Tagore's Birthday", date: "2027-05-09", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_07_05_1", name: "Rath Yatra", date: "2027-07-05", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_08_15_1", name: "Parsi New Year's Day / Navroz", date: "2027-08-15", type: "RH", year: 2027, notes: "Overlaps with GH Independence Day" },
  { id: "rh_2027_08_17_1", name: "Raksha Bandhan", date: "2027-08-17", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_09_04_1", name: "Ganesh Chaturthi / Vinayak Chaturthi", date: "2027-09-04", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_09_12_1", name: "Onam or Thiru Onam Day", date: "2027-09-12", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_10_06_1", name: "Dussehra (Saptami)", date: "2027-10-06", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_10_07_1", name: "Dussehra (Mahashtami)", date: "2027-10-07", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_10_08_1", name: "Dussehra (Mahanavmi)", date: "2027-10-08", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_10_15_1", name: "Maharishi Valmiki's Birthday", date: "2027-10-15", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_10_20_1", name: "Karaka Chaturthi (Karwa Chauth)", date: "2027-10-20", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_11_12_1", name: "Naraka Chaturdasi", date: "2027-11-12", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_11_13_1", name: "Govardhan Puja", date: "2027-11-13", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_11_15_1", name: "Bhai Dooj", date: "2027-11-15", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_11_19_1", name: "Pratihar Shashthi (Chhath Puja)", date: "2027-11-19", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_11_24_1", name: "Guru Teg Bahadur's Martyrdom Day", date: "2027-11-24", type: "RH", year: 2027, notes: "" },
  { id: "rh_2027_12_24_1", name: "Christmas Eve", date: "2027-12-24", type: "RH", year: 2027, notes: "" }
];
