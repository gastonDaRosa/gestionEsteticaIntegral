import { useState } from 'react';
import { addDays, dateParts } from '../../../utils/dates.js';
import { statusTone } from '../bookingUtils.js';
import { bookingTiming, dayKey, range, statusText, time } from '../staffAgendaUtils.js';

const countLabel = (count) => (count === 0 ? 'sin turnos' : count === 1 ? '1 turno' : `${count} turnos`);

/**
 * Semana de la agenda. En la computadora se ven los 7 días; en el celular y la tableta, un día por vez,
 * elegido en la tira de arriba, que muestra cuántos turnos tiene cada día.
 * initialDay (AAAA-MM-DD) elige el día que se abre, por ejemplo el de una reserva recién registrada.
 */
export default function StaffAgendaWeek({ snapshot, now, onSelect, showProfessional, showAvailability, initialDay }) {
  const today = dayKey(now);
  const days = Array.from({ length: 7 }, (_, index) => addDays(snapshot.from, index));
  const [focusDay, setFocusDay] = useState(initialDay ?? null);
  const countFor = (day) => snapshot.bookings.filter(({ booking }) => dayKey(booking.startsAt) === day).length;
  const shownDay = (days.includes(focusDay) && focusDay) || (days.includes(today) && today)
    || days.find((day) => countFor(day) > 0) || days[0];
  return <>
  <div className="agenda-day-strip" role="group" aria-label="Elegir día">
    {days.map((day) => {
      const { weekday, weekdayLong, day: number } = dateParts(day);
      const count = countFor(day);
      const special = snapshot.specialDays.includes(day);
      const classes = [day === today && 'is-today', special && 'is-special'].filter(Boolean).join(' ');
      return <button key={day} type="button" aria-pressed={day === shownDay}
        className={classes || undefined}
        aria-label={`${weekdayLong} ${number}${special ? ', Jornada especial' : ''}, ${countLabel(count)}`}
        onClick={() => setFocusDay(day)}>
        {special && <b className="agenda-day-strip__special" aria-hidden="true">JE</b>}
        <span>{weekday}</span>
        <strong>{number}</strong>
        <small aria-hidden="true" className={count > 0 ? undefined : 'is-empty'}>{count}</small>
      </button>;
    })}
  </div>
  <ol className="week-grid" aria-label="Semana">
    {days.map((day) => {
      const entries = snapshot.bookings.filter(({ booking }) => dayKey(booking.startsAt) === day);
      const slots = snapshot.slots.filter((slot) => dayKey(slot.startsAt) === day);
      const available = showAvailability ? slots.filter((slot) => slot.type === 'AVAILABLE') : [];
      const blocked = slots.filter((slot) => slot.type === 'BLOCKED');
      const special = snapshot.specialDays.includes(day);
      const { weekdayLong, day: dayNumber } = dateParts(day);
      return <li key={day} className={`week-day${day === today ? ' week-day--today' : ''}${special ? ' week-day--special' : ''}${
        day === shownDay ? ' week-day--focus' : ''}`}>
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
          const timing = bookingTiming(entry, now);
          const past = booking.endsAt && booking.endsAt <= now;
          return <li key={booking.bookingId}>
            <button type="button" className={`agenda-slot agenda-slot--${statusTone({ status: entry.status })}${past ? ' agenda-slot--past' : ''}`}
              onClick={() => onSelect(entry)}>
              <strong>{time(booking.startsAt)} {booking.clientName}</strong>
              <span>{booking.serviceName}{showProfessional ? ` · ${booking.professionalName}` : ''}</span>
              <span>{statusText(entry)}</span>
              {timing && <span className="agenda-slot__timing">{timing}</span>}
            </button>
          </li>;
        })}</ul>}
        {blocked.length > 0 && <ul>{blocked.map((slot, index) => <li key={index} className="agenda-slot agenda-slot--blocked">
          <strong>Bloqueo · {slot.endsAt.startsWith(day) ? range(slot)
            : time(slot.startsAt) === '00:00' ? 'Todo el día' : `${time(slot.startsAt)} a fin del día`}</strong>
          <span>{slot.description}{slot.professionalName ? ` · ${slot.professionalName}` : ''}</span>
        </li>)}</ul>}
        {showAvailability && (available.length > 0
          ? <ul aria-label="Horarios disponibles">{available.map((slot, index) => (
            <li key={index} className="agenda-slot agenda-slot--available">
              <strong>Disponible · {range(slot)}</strong>
              <span>{slot.description}{showProfessional ? ` · ${slot.professionalName}` : ''}</span>
            </li>
          ))}</ul>
          : <p className="week-day__empty">Sin horarios disponibles</p>)}
      </li>;
    })}
  </ol>
  </>;
}
