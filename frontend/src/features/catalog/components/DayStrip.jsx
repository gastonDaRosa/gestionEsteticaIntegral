import { dateParts } from '../../../utils/dates.js';
import '../../../styles/schedule-picker.css';
import Icon from '../../../components/ui/Icon.jsx';

function dayDescription(date, day, count) {
  const { weekdayLong, day: number, monthLong } = dateParts(date);
  const base = `${weekdayLong} ${number} de ${monthLong}`;
  if (!day || day.status === 'loading') return `${base}, consultando`;
  if (day.status === 'error') return `${base}, no se pudo consultar`;
  return count ? `${base}, ${count} ${count === 1 ? 'horario' : 'horarios'}` : `${base}, sin horarios`;
}

/**
 * Tira de días con un punto en los que tienen lugar.
 * countFor(date) devuelve cuántos horarios hay para el profesional elegido.
 */
export default function DayStrip({ dates, days, selected, onSelect, countFor, onPrevious, onNext,
  canGoBack, canGoForward }) {
  const { monthLong } = dateParts(selected || dates[0]);
  return (
    <div className="day-strip">
      <div className="day-strip__header">
        <span className="section-label">{monthLong}</span>
        <div className="day-strip__pager">
          <button type="button" className="icon-button" onClick={onPrevious} disabled={!canGoBack}
            aria-label="Días anteriores"><Icon name="chevronLeft" size={18} /></button>
          <button type="button" className="icon-button" onClick={onNext} disabled={!canGoForward}
            aria-label="Días siguientes"><Icon name="chevronRight" size={18} /></button>
        </div>
      </div>
      <div className="day-strip__days" role="group" aria-label="Días">
        {dates.map((date) => {
          const day = days[date];
          const count = day?.status === 'ready' ? countFor(date) : 0;
          const { weekday, day: number } = dateParts(date);
          const empty = day?.status === 'ready' && count === 0;
          return (
            <button key={date} type="button" aria-pressed={date === selected}
              className={`day${empty ? ' day--empty' : ''}${count ? ' day--available' : ''}`}
              aria-label={dayDescription(date, day, count)} onClick={() => onSelect(date)}>
              <span className="day__weekday" aria-hidden="true">{weekday}</span>
              <span className="day__number" aria-hidden="true">{number}</span>
              <span className="day__dot" aria-hidden="true" />
            </button>
          );
        })}
      </div>
    </div>
  );
}
