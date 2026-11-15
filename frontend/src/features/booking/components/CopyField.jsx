import { useEffect, useRef, useState } from 'react';

/** Dato con botón para copiarlo (número de cuenta, referencia). */
export default function CopyField({ label, value, copyable = true }) {
  const [copied, setCopied] = useState(false);
  const valueRef = useRef(null);
  useEffect(() => {
    if (!copied) return undefined;
    const timer = setTimeout(() => setCopied(false), 2000);
    return () => clearTimeout(timer);
  }, [copied]);

  async function copy() {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(true);
    } catch {
      // Sin permiso de portapapeles: se selecciona el texto para copiarlo a mano.
      const selection = window.getSelection?.();
      if (selection && valueRef.current) {
        const range = document.createRange();
        range.selectNodeContents(valueRef.current);
        selection.removeAllRanges();
        selection.addRange(range);
      }
    }
  }

  return (
    <div className="copy-field">
      <dt>{label}</dt>
      <dd>
        <span ref={valueRef}>{value}</span>
        {copyable && value && <button type="button" className="text-button" onClick={copy}
          aria-label={`Copiar ${label.toLowerCase()}`}>{copied ? 'Copiado' : 'Copiar'}</button>}
      </dd>
    </div>
  );
}
