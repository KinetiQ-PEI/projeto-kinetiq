import { useId } from 'react'
import SelectField from '../SelectField.jsx'
import { BIKE_STATUS, BIKE_STATUS_ORDER } from '../../data/bikeStatus.js'
import './BikeFilters.css'

const STATE_OPTIONS = [
  { value: '', label: 'All states' },
  ...BIKE_STATUS_ORDER.map((key) => ({ value: key, label: BIKE_STATUS[key].label })),
]

// Search by bike ID, filter by state and zone. `filters` = { q, state, zone }.
export default function BikeFilters({ filters, zones, onChange }) {
  const searchId = useId()

  return (
    <div role="search" aria-label="Filter bikes" className="bike-filters">
      <div className="field bike-filters__search">
        <label htmlFor={searchId} className="field__label">
          Search
        </label>
        <input
          id={searchId}
          type="search"
          className="field__control"
          placeholder="Bike ID, e.g. MB-2026-042"
          value={filters.q}
          onChange={(event) => onChange('q', event.target.value)}
        />
      </div>
      <SelectField label="State" value={filters.state} options={STATE_OPTIONS} onChange={(v) => onChange('state', v)} />
      <SelectField
        label="Zone"
        value={filters.zone}
        minWidth={160}
        options={[{ value: '', label: 'All zones' }, ...zones.map((z) => ({ value: z.code, label: z.name }))]}
        onChange={(v) => onChange('zone', v)}
      />
    </div>
  )
}
