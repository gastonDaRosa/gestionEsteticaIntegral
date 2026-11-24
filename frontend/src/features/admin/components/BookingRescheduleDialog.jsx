import { useCallback, useState } from 'react';
import { getRescheduleOptions, rescheduleStaffBooking } from '../../../api/bookingsApi.js';
import useApi from '../../../hooks/useApi.js';
import { businessDate, formatTime, longAppointment } from '../../../utils/dates.js';
import Dialog from './Dialog.jsx';

export default function BookingRescheduleDialog({ item, onClose, onSaved }) {
  const today = businessDate();
  const [date, setDate] = useState(() => item.startsAt.slice(0, 10) >= today
    ? item.startsAt.slice(0, 10) : today);
  const [selection, setSelection] = useState('');
  const [summary, setSummary] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const loadOptions = useCallback((signal) => getRescheduleOptions(item.bookingId, date, signal), [item.bookingId, date]);
  const options = useApi(loadOptions, { enabled: Boolean(date) });

  async function review() {
    if (busy || !selection) return;
    setBusy(true);
    setError('');
    try {
      const latest = await getRescheduleOptions(item.bookingId, date);
      options.setData(latest);
      if (!latest.starts.includes(selection)) {
        setSelection('');
        setError('El horario ya no está disponible o está restringido. Elegí otro horario.');
        return;
      }
      setSummary({ expectedStartsAt: latest.booking.startsAt, startsAt: selection });
    } catch (cause) {
      setError(cause.message);
      setSelection('');
      options.reload();
    } finally { setBusy(false); }
  }

  async function confirm() {
    if (busy || !summary) return;
    setBusy(true);
    setError('');
    try {
      onSaved(await rescheduleStaffBooking(item.bookingId, summary.expectedStartsAt, summary.startsAt));
    } catch (cause) {
      setError(cause.message);
      setSummary(null);
      setSelection('');
      options.reload();
    } finally { setBusy(false); }
  }

  return <Dialog title="Reprogramar reserva" busy={busy} onClose={onClose}
    footer={<>
      <button type="button" className="button button--secondary" disabled={busy}
        onClick={summary ? () => setSummary(null) : onClose}>{summary ? 'Volver' : 'Cancelar'}</button>
      <button type="button" className="button button--primary"
        disabled={busy || (!summary && (!selection || options.loading || Boolean(options.error)))}
        onClick={summary ? confirm : review}>{summary ? 'Confirmar reprogramación' : 'Revisar cambio'}</button>
    </>}>
    <p>{item.clientName} · {item.serviceName}</p>
    <p>Horario actual: {longAppointment(summary?.expectedStartsAt ?? options.data?.booking.startsAt ?? item.startsAt)}</p>
    {error && <p role="alert" className="admin-alert">{error}</p>}
    {summary ? <p>Nuevo horario: {longAppointment(summary.startsAt)}</p> : <>
      <label className="booking-professional-filter">Nueva fecha
        <input type="date" value={date} min={today} disabled={busy} onChange={(event) => {
          setDate(event.target.value);
          setSelection('');
          setError('');
        }} />
      </label>
      {date && options.loading && <p role="status">Consultando horarios…</p>}
      {date && options.error && <div>
        <p role="alert">{options.error.message}</p>
        <button type="button" className="button button--secondary" onClick={options.reload}>Reintentar</button>
      </div>}
      {date && !options.loading && !options.error && options.data && (options.data.starts.length
        ? <label className="booking-professional-filter">Nuevo horario
          <select value={selection} disabled={busy} onChange={(event) => setSelection(event.target.value)}>
            <option value="">Elegí un horario</option>
            {options.data.starts.map((start) => <option key={start} value={start}>{formatTime(start)}</option>)}
          </select>
        </label>
        : <p>No hay horarios habilitados para esta fecha.</p>)}
    </>}
  </Dialog>;
}
