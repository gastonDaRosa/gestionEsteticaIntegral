import { formatMoneyShort } from '../../../utils/money.js';

/** Una sola pregunta de pago: cada opción ya combina medio e importe. */
export default function PaymentOptionList({ options, value, onChange, disabled = false, unavailable = {} }) {
  return (
    <fieldset className="payment-options" disabled={disabled}>
      <legend className="section-label">¿Cómo querés pagar?</legend>
      {options.map((option) => {
        const reason = unavailable[option.id];
        return (
          <label key={option.id} className={`payment-option${option.id === value ? ' is-selected' : ''}`}>
            <input type="radio" name="payment-option" value={option.id}
              checked={option.id === value} disabled={Boolean(reason)}
              onChange={() => onChange(option.id)} />
            <span className="payment-option__text">
              <strong>{option.title}</strong>
              <small>{reason || option.detail}</small>
            </span>
            <span className="payment-option__amount">
              {option.dueNow > 0 ? formatMoneyShort(option.dueNow) : 'Sin pago previo'}
            </span>
          </label>
        );
      })}
    </fieldset>
  );
}
