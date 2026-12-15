import { useId } from 'react'

// Labelled pill select. options: [{ value, label }]. `disabled` while its options are loading.
export default function SelectField({ label, value, options, onChange, minWidth = 140, disabled = false }) {
  const id = useId()
  return (
    <div className="field">
      <label htmlFor={id} className="field__label">
        {label}
      </label>
      <select
        id={id}
        className="field__control"
        value={value}
        onChange={(event) => onChange(event.target.value)}
        style={{ minWidth }}
        disabled={disabled}
      >
        {options.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </select>
    </div>
  )
}
