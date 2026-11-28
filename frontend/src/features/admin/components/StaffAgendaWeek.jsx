import { addDays, dateParts } from '../../../utils/dates.js';
import { statusTone } from '../bookingUtils.js';
import { dayKey, range, statusText, time } from '../staffAgendaUtils.js';

export default function StaffAgendaWeek({ snapshot, today, onSelect, showProfessional }) {
  const days = Array.from({ length: 7 }, (_, index) => addDays(snapshot.from, index));
  return <ol className="week-grid" aria-label="Semana">
    {days.map((day) => {
      const entries = snapshot.bookings.filter(({ booking }) => dayKey(booking.startsAt) === day);
      const slots = snapshot.slots.filter((slot) => dayKey(slot.startsAt) === day);
      const available = slots.filter((slot) => slot.type === 'AVAILABLE');
      const blocked = slots.filter((slot) => slot.type === 'BLOCKED');
      const special = snapshot.specialDays.includes(day);
      const { weekdayLong, day: dayNumber } = dateParts(day);
      return <li key={day} className={`week-day${day === today ? ' week-day--today' : ''}${special ? ' week-day--special' : ''}`}>
        <h3>{weekdayLong} {dayNumber}
          {(day === today || special) && <span className="week-day__tags">
            {day === today && <span className="week-day__today">Hoy</span>}
            {special && <span className="week-day__special" title="Jornada Especial">
              <span aria-hidden="true">JE</span><span className="sr-only">Jornada Especial</span>
            </span>}
          </span>}
        </h3>
        {entries.length === 0 && <p className="week-day__empty">Sin turnos</p>}
        {entries.length > 0 && <ul>{entries.map((entry) => {
          const { booking } = entry;
          return <li key={booking.bookingId}>
            <button type="button" className={`agenda-slot agenda-slot--${statusTone({ status: entry.status })}`}
              onClick={() => onSelect(entry)}>
              <strong>{time(booking.startsAt)} {booking.clientName}</strong>
              <span>{booking.serviceName}{showProfessional ? ` · ${booking.professionalName}` : ''}</span>
              <span>{statusText(entry)}</span>
            </button>
          </li>;
        })}</ul>}
        {blocked.length > 0 && <ul>{blocked.map((slot, index) => <li key={index} className="agenda-slot agenda-slot--blocked">
          <strong>Bloqueo · {slot.endsAt.startsWith(day) ? range(slot)
            : time(slot.startsAt) === '00:00' ? 'Todo el día' : `${time(slot.startsAt)} a fin del día`}</strong>
          <span>{slot.description}{slot.professionalName ? ` · ${slot.professionalName}` : ''}</span>
        </li>)}</ul>}
        {available.length > 0 && <details className="agenda-availability">
          <summary>Disponibilidad ({available.length})</summary>
          <ul>{available.map((slot, index) => <li key={index} className="agenda-slot agenda-slot--available">
            <strong>{range(slot)}</strong>
            <span>{slot.description}{showProfessional ? ` · ${slot.professionalName}` : ''}</span>
          </li>)}</ul>
        </details>}
      </li>;
    })}
  </ol>;
}
