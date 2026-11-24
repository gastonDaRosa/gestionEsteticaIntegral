import useTransferProofFile, { proofStatusLabel, proofTitle } from '../../../components/proofs/transferProofs.js';
import TransferProofPreview from '../../../components/proofs/TransferProofPreview.jsx';
import Dialog from './Dialog.jsx';

/**
 * Muestra un comprobante de transferencia del turno y permite descargarlo.
 * Lo usan Pendientes (antes de revisarlo), Historial y el detalle de la Agenda semanal
 * (también después de aprobarlo o rechazarlo). El backend decide si la sesión actual puede verlo.
 * Sin proof se muestra el comprobante pendiente del turno (item.proofId).
 *
 * @param {{ item: { clientName: string, proofId?: string },
 *   proof?: { proofId: string, reviewStatus: string },
 *   index?: number, total?: number, onClose: () => void }} props
 */
export default function TransferProofDialog({ item, proof, index = 0, total = 1, onClose }) {
  const proofId = proof?.proofId ?? item.proofId;
  const { file, error } = useTransferProofFile(proofId);

  return (
    <Dialog title={`${proofTitle(index, total)} de ${item.clientName}`}
      description={proof ? `Estado: ${proofStatusLabel(proof.reviewStatus)}` : undefined}
      onClose={onClose} size="lg"
      footer={file && <a className="button button--secondary" href={file.url} download={file.name}>
        Descargar comprobante</a>}>
      <TransferProofPreview file={file} error={error}
        label={`Comprobante de transferencia de ${item.clientName}`} />
    </Dialog>
  );
}
