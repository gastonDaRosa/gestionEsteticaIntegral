import { useId, useState } from 'react';
import Icon from '../../../components/ui/Icon.jsx';

export const PROOF_ACCEPT = '.pdf,.jpg,.jpeg,.png,.webp,application/pdf,image/jpeg,image/png,image/webp';
export const PROOF_MAX_BYTES = 10 * 1024 * 1024;

/** Subida del comprobante: zona grande para tocar desde el celular y abrir la galería. */
export default function ProofUpload({ onSubmit, uploading = false }) {
  const inputId = useId();
  const [file, setFile] = useState(null);
  const [error, setError] = useState('');

  function choose(event) {
    const chosen = event.target.files?.[0] || null;
    setError(chosen && chosen.size > PROOF_MAX_BYTES ? 'El archivo pesa más de 10 MB. Probá con una foto más liviana.' : '');
    setFile(chosen);
  }

  async function submit(event) {
    event.preventDefault();
    if (!file || error || uploading) return;
    if (await onSubmit(file)) setFile(null);
  }

  return (
    <form className="proof-upload" onSubmit={submit}>
      <label htmlFor={inputId} className={`proof-upload__drop${file ? ' has-file' : ''}`}>
        <Icon name={file ? 'file' : 'upload'} size={22} />
        <span>{file ? file.name : 'Comprobante de transferencia'}</span>
        <small>{file ? 'Tocá para cambiarlo' : 'Foto o PDF, hasta 10 MB'}</small>
      </label>
      <input id={inputId} className="visually-hidden" type="file" accept={PROOF_ACCEPT} onChange={choose} />
      {error && <p className="form-error" role="alert">{error}</p>}
      <button className="button button--primary button--block" type="submit" disabled={!file || Boolean(error) || uploading}>
        {uploading ? 'Enviando comprobante…' : 'Enviar comprobante'}
      </button>
    </form>
  );
}
