import { useId } from 'react';

/**
 * Ícono "i" en un círculo que muestra una ayuda breve al pasar el mouse o al enfocarlo con el teclado
 * (en pantallas táctiles, al tocarlo). La ayuda flota sobre el contenido: no desplaza nada al aparecer.
 * @param {{ label: string, children: import('react').ReactNode }} props
 */
export default function InfoTip({ label, children }) {
  const id = useId();
  return (
    <span className="info-tip">
      <button type="button" className="info-tip__button" aria-label={label} aria-describedby={id}>i</button>
      <span role="tooltip" id={id} className="info-tip__bubble">{children}</span>
    </span>
  );
}
