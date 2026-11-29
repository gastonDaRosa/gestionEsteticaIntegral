import { useEffect } from 'react';
import { getLatePaymentIncidents } from '../../../api/bookingsApi.js';
import useApi from '../../../hooks/useApi.js';
import Button from '../../../components/ui/Button.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import { formatMoney } from '../../../utils/money.js';
import { bookingReference } from '../../booking/bookingState.js';
import StatusBadge from './StatusBadge.jsx';

/** Enlace de WhatsApp al teléfono de la clienta, si el número se puede usar. */
function clientWhatsapp(phone) {
  const digits = (phone || '').replace(/\D/g, '');
  return digits.length >= 8 ? `https://wa.me/${digits}` : null;
}

/**
 * Pagos que llegaron cuando el turno ya no se podía confirmar (por ejemplo, el horario se ocupó).
 * Antes se listaban arriba de la Agenda; ahora están con el resto de lo que pide una decisión.
 */
export default function LatePaymentIncidents({ onCount }) {
  const { data, error, reload } = useApi(getLatePaymentIncidents, { keepData: true });
  const incidents = data ?? [];

  useEffect(() => { if (data) onCount?.(data.length); }, [data, onCount]);

  return <section className="admin-section" aria-labelledby="late-payments-title">
    <h2 id="late-payments-title">Pagos tardíos por resolver</h2>
    {error && <div className="admin-alert">
      <p role="alert">No pudimos cargar las incidencias de pago.</p>
      <Button variant="secondary" onClick={reload}>Reintentar carga</Button>
    </div>}
    {data && incidents.length === 0 && <p className="admin-muted">No hay pagos tardíos por resolver.</p>}
    {incidents.length > 0 && <ul className="pending-list">
      {incidents.map((incident) => {
        const whatsapp = clientWhatsapp(incident.clientPhone);
        return <li key={incident.id}>
          <article className="admin-card pending-card" aria-label={`Pago tardío de ${incident.clientName}`}>
            <div className="pending-card__header">
              <div>
                <h3>{incident.clientName}</h3>
                <p className="admin-muted">{incident.serviceName} · {formatMoney(incident.amount)}</p>
              </div>
              <StatusBadge tone="warning">Pagó tarde</StatusBadge>
            </div>
            <p className="pending-card__meta">
              <strong>{incident.reason}</strong>
              <span className="admin-muted">Reserva <span className="mono">{bookingReference(incident.bookingId)}</span>
                {incident.clientPhone && <> · Contacto: {incident.clientPhone}</>}</span>
            </p>
            {whatsapp && <div className="admin-actions admin-actions--fill">
              <Button variant="secondary" href={whatsapp} target="_blank" rel="noreferrer">
                <Icon name="chat" size={18} />Escribir por WhatsApp</Button>
            </div>}
          </article>
        </li>;
      })}
    </ul>}
  </section>;
}
