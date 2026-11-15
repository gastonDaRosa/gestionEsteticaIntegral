// Grupo de filtros de selección única. Cada botón informa si está activo con aria-pressed.
export default function FilterChips({ label, options, value, onChange }) {
  return (
    <div className="filter-chips" role="group" aria-label={label}>
      {options.map((option) => (
        <button
          key={option.value}
          type="button"
          className="filter-chip"
          aria-pressed={option.value === value}
          onClick={() => onChange(option.value)}
        >
          {option.label}
          {option.count !== undefined && <span className="filter-chip__count">{option.count}</span>}
        </button>
      ))}
    </div>
  );
}
