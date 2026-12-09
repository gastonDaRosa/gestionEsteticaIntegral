import { proofStatusLabel, proofTitle } from '../../../components/proofs/transferProofs.js';

/**
 * Un botón por cada comprobante del turno. Si hay más de uno se numeran y se indica su estado,
 * para distinguirlos; no hay acciones para cargar ni reemplazar comprobantes.
 * @param {{ item: { clientName: string, proofs?: Array<{ proofId: string, reviewStatus: string }> },
 *   onView: (proof: { proofId: string, reviewStatus: string }, index: number, total: number) => void }} props
 */
export default function TransferProofButtons({ item, onView }) {
  const proofs = item.proofs ?? [];
  return proofs.map((proof, index) => {
    const several = proofs.length > 1;
    const label = several
      ? `Ver ${proofTitle(index, proofs.length).toLowerCase()} de ${item.clientName}, ${proofStatusLabel(proof.reviewStatus).toLowerCase()}`
      : `Ver comprobante de ${item.clientName}`;
    return <button key={proof.proofId} className="button button--secondary" type="button" aria-label={label}
      onClick={() => onView(proof, index, proofs.length)}>
      {several ? `${proofTitle(index, proofs.length)} · ${proofStatusLabel(proof.reviewStatus)}` : 'Ver comprobante'}
    </button>;
  });
}
