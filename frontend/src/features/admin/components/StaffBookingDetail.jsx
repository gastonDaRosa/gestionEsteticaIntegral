import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { getStaffAgendaDetail } from '../../../api/bookingsApi.js';
import useApi from '../../../hooks/useApi.js';
import { bookingReference } from '../../booking/bookingState.js';
import { paymentStatusLabel } from '../../booking/bookingStatus.js';
import { paymentLabel, statusTone } from '../bookingUtils.js';
import { bookingTiming, dateLabel, range, statusText, time } from '../staffAgendaUtils.js';
import BookingRescheduleDialog from './BookingRescheduleDialog.jsx';
import Dialog from './Dialog.jsx';
import StaffBookingCancellationDialog from './StaffBookingCancellationDialog.jsx';
import StatusBadge from './StatusBadge.jsx';
import TransferProofButtons from './TransferProofButtons.jsx';
import TransferProofDialog from './TransferProofDialog.jsx';

export default function StaffBookingDetail({ entry, now, onClose, onChanged, onSaved }) {
  const id = entry.booking.bookingId;
  const request = useCallback((signal) => getStaffAgendaDetail(id, signal), [id]);
  const { data, loading, error, reload, setData } = useApi(request);
  const navigate = useNavigate();
  const [action, setAction] = useState('');
  const [checking, setChecking] = useState(false);
  const [message, setMessage] = useState('');
  const [proof, setProof] = useState(null);
  const changed = data && (data.entry.status !== entry.status || data.entry.booking.startsAt !== entry.booking.startsAt
    || data.entry.booking.endsAt !== entry.booking.endsAt);

  useEffect(() => {
    if (changed) onChanged();
  }, [changed, onChanged]);

  useEffect(() => {
    const deadline = Date.parse(data?.holdExpiresAt);
    if (action || checking || proof || !Number.isFinite(deadline)) return undefined;
    const timer = setTimeout(reload, Math.min(Math.max(0, deadline - Date.now()) + 100, 2147483647));
    return () => clearTimeout(timer);
  }, [action, checking, data, proof, reload]);

  async function openAction(key) {
    setChecking(true);
    setMessage('');
    try {
      const current = await request();
      setData(current);
      if (JSON.stringify(current) !== JSON.stringify(data)) {
        onChanged();
        setMessage('La reserva cambió. Revisá el detalle actualizado.');
      } else if (current[key]) {
        if (key === 'canResolvePending') navigate('/admin/pendientes');
        else setAction(key);
      }
    } catch {
      setData(null);
      setMessage('No pudimos verificar el detalle de la reserva.');
    } finally {
      setChecking(false);
    }
  }

  const item = data?.entry.booking;
  const timing = data && bookingTiming(data.entry, now);
  const hasStarted = item && item.startsAt <= now;
  function returnToDetail() {
    setAction('');
    onChanged();
    reload();
  }

  if (proof) return <TransferProofDialog {...proof} item={item} onClose={() => setProof(null)} />;
  if (item && action === 'canCancel') return <StaffBookingCancellationDialog bookingId={id}
    onClose={returnToDetail} onCurrent={onChanged} onSaved={onSaved} />;
  if (item && action === 'canReschedule') return <BookingRescheduleDialog item={item}
    onClose={returnToDetail} onSaved={onSaved} />;

  return <Dialog title={item?.clientName ?? 'Detalle de la reserva'} onClose={onClose} busy={checking}
    footer={item && <>
      {/* Lo frecuente a la derecha y lo destructivo aparte, a la izquierda y sin relleno. */}
      {!hasStarted && data.canCancel && <button className="button button--danger-quiet booking-detail__cancel" type="button"
        disabled={checking} onClick={() => openAction('canCancel')}>Cancelar reserva</button>}
      <TransferProofButtons item={item} onView={(selected, index, total) => setProof({ proof: selected, index, total })} />
      {!hasStarted && data.canReschedule && <button className="button button--primary" type="button" disabled={checking}
        onClick={() => openAction('canReschedule')}>Reprogramar</button>}
      {data.canResolvePending && <button className="button button--primary" type="button" disabled={checking}
        onClick={() => openAction('canResolvePending')}>Resolver en Pendientes</button>}
    </>}>
    {loading && <p role="status">Cargando detalle…</p>}
    {message && <p role="alert" className="admin-alert">{message}</p>}
    {changed && !message && <p role="status">La reserva cambió desde la consulta de la agenda.</p>}
    {(error || (!item && message)) && <div className="admin-alert">
      {error && <p role="alert">No pudimos cargar el detalle de la reserva.</p>}
      <button className="button button--secondary" type="button" onClick={() => { setMessage(''); reload(); }}>Reintentar</button>
    </div>}
    {item && <>
      <StatusBadge tone={statusTone({ status: data.entry.status })}>{statusText(data.entry)}</StatusBadge>
      {timing && <p className="agenda-slot__timing">{timing}</p>}
      <dl className="admin-summary">
        <div><dt>Servicio</dt><dd>{item.serviceName}</dd></div>
        <div><dt>Día</dt><dd>{dateLabel(item.startsAt)}</dd></div>
        <div><dt>Horario</dt><dd>{range(item)}</dd></div>
        <div><dt>Profesional</dt><dd>{item.professionalName}</dd></div>
        <div><dt>Medio de pago</dt><dd>{data.usesVoucher ? 'Cuponera' : paymentLabel(item.paymentMethod)}</dd></div>
        <div><dt>Estado del pago</dt><dd>{paymentStatusLabel({ ...item, paymentStatus: data.paymentStatus })}</dd></div>
        {data.usesVoucher && <div><dt>Cuponera</dt><dd>Reserva asociada a una sesión</dd></div>}
        <div><dt>Reserva</dt><dd className="mono">{bookingReference(id)}</dd></div>
        {data.entry.held && <div><dt>Retenida hasta</dt><dd>{dateLabel(item.heldUntil)} · {time(item.heldUntil)}</dd></div>}
      </dl>
    </>}
  </Dialog>;
}
