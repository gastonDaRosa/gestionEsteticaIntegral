/**
 * Pestañas del panel (patrón tablist de WAI-ARIA). Tab entra solo a la elegida; las flechas,
 * Inicio y Fin mueven el foco entre pestañas, y Enter, Espacio o un clic la eligen. Elegir no
 * sigue al foco porque en algunas pantallas cambia la dirección (?ver=).
 *
 * Cada pestaña tiene id `${idPrefix}-tab-${value}`; su panel debe usar
 * role="tabpanel" y aria-labelledby con ese id.
 */
export default function TabList({ label, idPrefix, tabs, value, onChange }) {
  function move(event) {
    const buttons = [...event.currentTarget.querySelectorAll('[role="tab"]')];
    const current = buttons.indexOf(document.activeElement);
    if (current < 0) return;
    const next = { ArrowRight: current + 1, ArrowLeft: current - 1, Home: 0, End: buttons.length - 1 }[event.key];
    if (next === undefined) return;
    event.preventDefault();
    buttons[(next + buttons.length) % buttons.length].focus();
  }

  return <div className="segmented admin-tabs" role="tablist" aria-label={label} onKeyDown={move}>
    {tabs.map((tab) => <button key={tab.value} type="button" role="tab" id={`${idPrefix}-tab-${tab.value}`}
      aria-selected={value === tab.value} tabIndex={value === tab.value ? 0 : -1}
      onClick={() => onChange(tab.value)}>
      {tab.label}
      {tab.count !== undefined && tab.count !== null && <span className="filter-chip__count">{tab.count}</span>}
    </button>)}
  </div>;
}
