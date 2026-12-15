// Fake data for the Reports page (RF13, RF15, RF18, RF19; UC08–UC10).
// Same period as the Overview's CO₂ KPI ("October"), and the CO₂ total IS the Overview's figure, so both
// pages agree. Trips and utilization are monthly figures, unlike the live ones on the Overview.
import { kpis } from './overview.js'

// Trips started per weekday and hour (06:00–20:00), October. Sum: 958 of the 960 trips of the month.
const WEEKDAY = [2, 8, 22, 20, 9, 7, 10, 11, 8, 7, 9, 19, 21, 10, 5]
const WEEKEND = [0, 1, 2, 3, 4, 5, 6, 7, 8, 7, 6, 4, 3, 2, 1]
// Small changes per day (they cancel out, so the sum stays the same).
const vary = (row, changes) => row.map((n, i) => n + (changes[i] ?? 0))

export const report = {
  period: kpis.co2Period,
  kpis: {
    trips: 960,
    distanceKm: 4130,
    co2SavedKg: kpis.co2SavedKg,
    avgUtilizationPct: 18, // daily average of in-use ÷ active bikes
    turnaroundMinutes: 22,
  },
  heatmap: {
    firstHour: 6,
    rows: [
      { day: 'Mon', trips: vary(WEEKDAY, { 2: +1, 12: +1 }) },
      { day: 'Tue', trips: WEEKDAY },
      { day: 'Wed', trips: vary(WEEKDAY, { 7: +1, 13: -1 }) },
      { day: 'Thu', trips: WEEKDAY },
      { day: 'Fri', trips: vary(WEEKDAY, { 2: -1, 12: -1 }) },
      { day: 'Sat', trips: WEEKEND },
      { day: 'Sun', trips: WEEKEND },
    ],
  },
  // Sums to co2SavedKg (412 kg).
  co2ByDepartment: [
    { department: 'Engineering', kg: 134 },
    { department: 'Research', kg: 104 },
    { department: 'Logistics', kg: 84 },
    { department: 'Facilities', kg: 52 },
    { department: 'Sustainability', kg: 38 },
  ],
  // Groups of bikes with the same kind of anomaly (ML module).
  mlPatterns: [
    { pattern: 'Battery capacity dropping faster', model: 'City rev. B', bikes: 6, action: 'Check battery batch from supplier' },
    { pattern: 'Brake pad wear above average', model: 'Cargo rev. A', bikes: 2, action: 'Shorten service interval' },
    { pattern: 'Frequent signal loss', model: 'All models', bikes: 4, action: 'Weak coverage near Sports Hall' },
  ],
}
