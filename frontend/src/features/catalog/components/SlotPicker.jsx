import { groupByPeriod, slotKey, slotTime } from '../../booking/availability.js';
import '../../../styles/schedule-picker.css';

/** Horarios agrupados en Mañana / Tarde / Noche. */
export default function SlotPicker({ slots, selectedKey, onSelect, disabled = false, showProfessional = false }) {
  return (
    <div className="slot-picker">
      {groupByPeriod(slots).map((group) => (
        <div key={group.id} className="slot-group" role="group" aria-labelledby={'slots-' + group.id}>
          <span className="section-label" id={'slots-' + group.id}>{group.label}</span>
          <div className="slot-grid">
            {group.slots.map((slot) => {
              const key = slotKey(slot);
              return (
                <button key={key} type="button" className="slot" disabled={disabled}
                  aria-pressed={key === selectedKey} onClick={() => onSelect(slot)}>
                  {slotTime(slot)}
                  {showProfessional && <small>{slot.professionalName}</small>}
                </button>
              );
            })}
          </div>
        </div>
      ))}
    </div>
  );
}
