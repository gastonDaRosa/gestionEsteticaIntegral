import { useState } from 'react';
import useTransferProofFile, { proofStatusLabel, proofTitle } from '../../../components/proofs/transferProofs.js';
import TransferProofPreview from '../../../components/proofs/TransferProofPreview.jsx';
import { formatDateTime } from '../../../utils/dates.js';

function ProofViewer({ proofId }) {
  const { file, error } = useTransferProofFile(proofId);
  return <div className="proof-viewer">
    <TransferProofPreview file={file} error={error} label="Comprobante de transferencia enviado" />
    {file && <a className="text-button" href={file.url} download={file.name}>Descargar comprobante</a>}
  </div>;
}

/**
 * Comprobantes que la clienta envió para esta reserva, en cualquier estado de revisión.
 * Solo se pueden ver y descargar: una vez enviado, el comprobante no se cambia desde acá.
 * @param {{ proofs: Array<{ proofId: string, reviewStatus: string, submittedAt: string }> }} props
 */
export default function TransferProofsPanel({ proofs }) {
  const [open, setOpen] = useState(/** @type {string | null} */ (null));
  const several = proofs.length > 1;
  return (
    <section className="detail-card" aria-labelledby="sent-proofs-title">
      <h2 id="sent-proofs-title" className="detail-card__title">
        {several ? 'Comprobantes enviados' : 'Comprobante enviado'}
      </h2>
      <ul className="proof-list">
        {proofs.map((proof, index) => <li key={proof.proofId}>
          <p>
            <strong>{proofTitle(index, proofs.length)}</strong> · {proofStatusLabel(proof.reviewStatus)}
            {proof.submittedAt && <> · Enviado el {formatDateTime(proof.submittedAt, 'short')}</>}
          </p>
          <button type="button" className="text-button" aria-expanded={open === proof.proofId}
            aria-label={several ? `${open === proof.proofId ? 'Ocultar' : 'Ver'} ${proofTitle(index, proofs.length).toLowerCase()}` : undefined}
            onClick={() => setOpen((current) => (current === proof.proofId ? null : proof.proofId))}>
            {open === proof.proofId ? 'Ocultar comprobante' : 'Ver comprobante'}
          </button>
          {open === proof.proofId && <ProofViewer proofId={proof.proofId} />}
        </li>)}
      </ul>
      <p className="fine-print">
        El comprobante enviado no se puede reemplazar ni borrar. Si necesitás corregir algo, escribile a la estética.
      </p>
    </section>
  );
}
