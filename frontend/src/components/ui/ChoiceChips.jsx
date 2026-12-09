/** Fila de opciones excluyentes en forma de chips (por ejemplo, profesional o pestañas). */
export default function ChoiceChips({ label, options, value, onChange, disabled = false }) {
  return (
    <div className="client-chips" role="group" aria-label={label}>
      {options.map((option) => (
        <button key={option.value} type="button" className="client-chip"
          aria-pressed={option.value === value} disabled={disabled}
          onClick={() => onChange(option.value)}>
          {option.label}
        </button>
      ))}
    </div>
  );
}
