import { useEffect, useState } from 'react';
import { useAuth } from '../auth/AuthContext.jsx';
import { listProfessionals } from '../api/professionalsApi.js';
import StaffPendingBookings from '../components/StaffPendingBookings.jsx';
import PageHeading from '../components/ui/PageHeading.jsx';
import '../styles/booking.css';

export default function AdminBookingsPage() {
  const { role } = useAuth();
  const [professionals, setProfessionals] = useState(null);
  const [selectedId, setSelectedId] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    if (role !== 'ADMIN') return undefined;
    const controller = new AbortController();
    listProfessionals(controller.signal).then(setProfessionals).catch(() => {
      if (!controller.signal.aborted) setError('No pudimos cargar los profesionales.');
    });
    return () => controller.abort();
  }, [role]);

  return <section className="container page-section booking-page">
    <PageHeading title={role === 'ADMIN' ? 'Turnos' : 'Mis turnos profesionales'}
      description="Consultá el historial y los turnos que requieren aprobación." />
    {role === 'ADMIN' && <label className="booking-professional-filter">Profesional
      <select value={selectedId} onChange={(event) => setSelectedId(event.target.value)}>
        <option value="">Todos los profesionales</option>
        {professionals?.map((professional) => <option key={professional.id} value={professional.id}>
          {professional.name}
        </option>)}
      </select>
    </label>}
    {error && <p role="alert" className="booking-alert">{error}</p>}
    {role === 'ADMIN' && <p>Antes de aprobar una transferencia, verificá que el dinero haya ingresado en la cuenta bancaria.</p>}
    <StaffPendingBookings professionalId={role === 'ADMIN' ? selectedId || null : null}
      canReviewTransfers={role === 'ADMIN'} />
  </section>;
}
