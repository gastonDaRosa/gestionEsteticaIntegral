import './transferProof.css';

/**
 * Vista del comprobante: imagen o PDF, con estados de carga y error.
 * Se usa en el modal del personal y en el detalle de la reserva de la clienta.
 * @param {{ file: { url: string, type: string } | null, error: string, label: string }} props
 *   label describe el comprobante para lectores de pantalla.
 */
export default function TransferProofPreview({ file, error, label }) {
  if (error) return <p role="alert" className="proof-error">{error}</p>;
  if (!file) return <p role="status">Cargando comprobante…</p>;
  return <div className="proof-preview">
    {file.type === 'application/pdf'
      ? <iframe src={file.url} title={`${label} en PDF`} />
      : <img src={file.url} alt={label} />}
  </div>;
}
