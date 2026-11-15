/** Barra fija al pie con el resumen de lo elegido y la acción principal de la pantalla. */
export default function StickyActionBar({ title, detail, children, label = 'Acción principal' }) {
  return (
    <div className="sticky-action" role="region" aria-label={label}>
      <div className="sticky-action__summary" aria-live="polite">
        {title && <strong>{title}</strong>}
        {detail && <span>{detail}</span>}
      </div>
      {children}
    </div>
  );
}
