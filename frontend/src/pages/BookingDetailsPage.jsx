import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { getBankTransferSettings, getMyBooking, startMercadoPagoCheckout, uploadTransferProof } from '../api/bookingsApi.js';
import { redirectToMercadoPago } from '../api/mercadoPagoRedirect.js';
import BookingStatus from '../components/BookingStatus.jsx';
import PageHeading from '../components/ui/PageHeading.jsx';
import '../styles/booking.css';
import { formatDateTime } from '../utils/dateFormat.js';

function money(value) {
  return new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' }).format(Number(value));
}

export default function BookingDetailsPage() {
  const { bookingId } = useParams();
  const [booking, setBooking] = useState(null);
  const [settings, setSettings] = useState(null);
  const [error, setError] = useState('');
  const [file, setFile] = useState(null);
  const [uploading, setUploading] = useState(false);
  const [uploadError, setUploadError] = useState('');
  const [uploaded, setUploaded] = useState(false);
  const [openingCheckout, setOpeningCheckout] = useState(false);
  const [checkoutError, setCheckoutError] = useState('');

  useEffect(() => {
    const controller = new AbortController();
    getMyBooking(bookingId, controller.signal).then(setBooking).catch((cause) => {
      if (!controller.signal.aborted) setError(cause.status === 404
        ? 'No encontramos esta reserva en tu cuenta.' : 'No pudimos cargar esta reserva.');
    });
    return () => controller.abort();
  }, [bookingId]);

  useEffect(() => {
    if (booking?.paymentMethod !== 'BANK_TRANSFER' || booking.transferDetails) return undefined;
    const controller = new AbortController();
    getBankTransferSettings(controller.signal).then(setSettings).catch(() => {
      if (!controller.signal.aborted) setUploadError('No pudimos consultar los datos bancarios.');
    });
    return () => controller.abort();
  }, [booking?.paymentMethod, booking?.transferDetails]);

  async function submitProof(event) {
    event.preventDefault();
    if (!file || uploading) return;
    setUploading(true);
    setUploadError('');
    try {
      await uploadTransferProof(bookingId, file);
      setBooking(await getMyBooking(bookingId));
      setUploaded(true);
      setFile(null);
    } catch (cause) {
      setUploadError(cause.message || 'No pudimos recibir el comprobante. Intentá nuevamente.');
    } finally {
      setUploading(false);
    }
  }

  async function openCheckout() {
    if (openingCheckout) return;
    setOpeningCheckout(true);
    setCheckoutError('');
    try {
      const checkout = await startMercadoPagoCheckout(bookingId);
      redirectToMercadoPago(checkout.checkoutUrl);
    } catch (cause) {
      setCheckoutError(cause.code === 'BOOKING_HOLD_EXPIRED'
        ? 'Venció el plazo de esta reserva. Elegí un nuevo horario.'
        : cause.message || 'No pudimos abrir Mercado Pago. Intentá nuevamente.');
    } finally {
      setOpeningCheckout(false);
    }
  }

  const bankDetails = booking?.transferDetails || settings;
  const bankConfigured = Boolean(booking?.transferDetails || settings?.configured);
  const holdExpired = booking?.heldUntil && new Date(booking.heldUntil).getTime() <= Date.now();

  return <section className="container page-section booking-page">
    <PageHeading title="Detalle de la reserva" description="Consultá el estado y los siguientes pasos de tu turno." />
    {error && <div className="booking-alert" role="alert">{error}</div>}
    {!error && !booking && <p role="status">Cargando reserva…</p>}
    {booking && <div className="booking-content">
      <BookingStatus booking={booking} />
      <div className="booking-summary"><h2>{booking.serviceName}</h2><dl>
        <div><dt>Profesional</dt><dd>{booking.professionalName}</dd></div>
        <div><dt>Fecha y hora</dt><dd>{formatDateTime(booking.startsAt, 'full')}</dd></div>
        <div><dt>Número de reserva</dt><dd>{booking.bookingId}</dd></div>
        <div><dt>Medio de pago</dt><dd>{{ NO_UPFRONT: 'Sin anticipo', BANK_TRANSFER: 'Transferencia', CASH: 'Efectivo', MERCADO_PAGO: 'Mercado Pago' }[booking.paymentMethod] || 'Cuponera'}</dd></div>
        <div><dt>Precio acordado</dt><dd>{money(booking.agreedPrice)}</dd></div>
        <div><dt>Seña acordada</dt><dd>{money(booking.agreedDeposit)}</dd></div>
        {booking.requestedPaymentAmount != null && <div><dt>Importe elegido</dt><dd>{money(booking.requestedPaymentAmount)}</dd></div>}
        {booking.heldUntil && <div><dt>Horario retenido hasta</dt><dd>{formatDateTime(booking.heldUntil, 'short')}</dd></div>}
      </dl></div>
      {booking.paymentMethod === 'MERCADO_PAGO' && booking.status === 'PENDING_PAYMENT'
        && <div className="booking-summary">
          <h2>Pago en línea</h2>
          <p>Mercado Pago cobrará el importe elegido: {money(booking.requestedPaymentAmount ?? booking.agreedPrice)}.</p>
          {holdExpired ? <p>Venció el plazo para pagar esta reserva.</p> : <button
            className="button button--primary" type="button" onClick={openCheckout}
            disabled={openingCheckout}>
            {openingCheckout ? 'Abriendo Mercado Pago…' : 'Pagar con Mercado Pago'}
          </button>}
          {checkoutError && <p role="alert" className="booking-alert">{checkoutError}</p>}
        </div>}
      {booking.paymentMethod === 'BANK_TRANSFER' && booking.status === 'PENDING_PAYMENT' && <div className="booking-summary">
        <h2>Datos para transferir</h2>
        {booking.requestedPaymentAmount != null && <p>Importe a transferir: <strong>{money(booking.requestedPaymentAmount)}</strong></p>}
        {bankConfigured ? <><dl>
          <div><dt>Banco</dt><dd>{bankDetails.bankName}</dd></div>
          <div><dt>Titular</dt><dd>{bankDetails.accountHolder}</dd></div>
          <div><dt>Tipo de cuenta</dt><dd>{bankDetails.accountType}</dd></div>
          <div><dt>Número de cuenta</dt><dd>{bankDetails.accountNumber}</dd></div>
          <div><dt>Moneda</dt><dd>{bankDetails.currency}</dd></div>
        </dl>{bankDetails.instructions && <p>{bankDetails.instructions}</p>}
        {holdExpired ? <p>Venció el plazo para presentar el comprobante. Contactá a la estética.</p>
          : <form className="booking-proof-form" onSubmit={submitProof}>
          <label htmlFor="transfer-proof">Comprobante de transferencia (PDF o imagen, hasta 10 MB)</label>
          <input id="transfer-proof" type="file" accept=".pdf,.jpg,.jpeg,.png,.webp,application/pdf,image/jpeg,image/png,image/webp"
            onChange={(event) => setFile(event.target.files?.[0] || null)} />
          <button className="button button--primary" type="submit" disabled={!file || uploading}>
            {uploading ? 'Enviando comprobante…' : 'Enviar comprobante'}
          </button>
        </form>}</> : <p>Los datos bancarios todavía no están disponibles. Contactá a la estética.</p>}
        {uploadError && <p className="booking-alert" role="alert">{uploadError}</p>}
      </div>}
      {uploaded && <p role="status">Comprobante recibido. La transferencia quedó pendiente de validación.</p>}
    </div>}
    <Link className="back-link" to="/mis-turnos">Volver a mis turnos</Link>
  </section>;
}
