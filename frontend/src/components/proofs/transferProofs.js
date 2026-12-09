// @ts-check
import { useEffect, useState } from 'react';
import { fetchTransferProof, proofFileName } from '../../api/bookingsApi.js';

const STATUS_LABELS = { PENDING: 'En revisión', ACCEPTED: 'Aceptado', REJECTED: 'Rechazado' };

/** @param {string} status estado de revisión del comprobante */
export const proofStatusLabel = (status) => STATUS_LABELS[status] || 'Sin revisar';

/**
 * "Comprobante 2 de 3" cuando la reserva tiene varios; "Comprobante" si tiene uno solo.
 * @param {number} index
 * @param {number} total
 */
export const proofTitle = (index, total) => (total > 1 ? `Comprobante ${index + 1} de ${total}` : 'Comprobante');

/**
 * Trae el archivo de un comprobante con la sesión actual y lo deja listo para mostrar y descargar.
 * El backend decide quién puede verlo; acá solo se informa el error que devuelva.
 * La URL temporal se libera al cerrar el visor.
 * @param {string} proofId
 */
export default function useTransferProofFile(proofId) {
  const [file, setFile] = useState(/** @type {{ url: string, type: string, name: string } | null} */ (null));
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    let url = '';
    setFile(null);
    setError('');
    fetchTransferProof(proofId)
      .then((blob) => {
        if (!active) return;
        url = URL.createObjectURL(blob);
        setFile({ url, type: blob.type, name: proofFileName(proofId, blob.type) });
      })
      .catch((cause) => { if (active) setError(cause?.message || 'No pudimos abrir el comprobante.'); });
    return () => {
      active = false;
      if (url) URL.revokeObjectURL(url);
    };
  }, [proofId]);

  return { file, error };
}
