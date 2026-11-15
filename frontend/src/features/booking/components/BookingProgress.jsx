/** Pasos de la reserva: Solicitado → Pago (o Aprobación) → Confirmado. */
export default function BookingProgress({ steps }) {
  if (!steps) return null;
  return (
    <ol className="booking-progress" aria-label="Avance de la reserva">
      {steps.map((step) => (
        <li key={step.label} className={'booking-progress__step is-' + step.state}
          aria-current={step.state === 'current' ? 'step' : undefined}>
          <span className="booking-progress__dot" aria-hidden="true" />
          {step.label}
        </li>
      ))}
    </ol>
  );
}
