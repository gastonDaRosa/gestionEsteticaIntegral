import Button from '../../../components/ui/Button.jsx';
import Dialog from './Dialog.jsx';

/** Confirmación genérica del panel, en lugar de window.confirm(). */
export default function ConfirmDialog({ title, message, confirmLabel = 'Confirmar', danger = false, onAnswer }) {
  return (
    <Dialog title={title} onClose={() => onAnswer(false)} mobileClose={false} footerLayout="split"
      footer={<>
        <Button variant="secondary" onClick={() => onAnswer(false)} data-autofocus>Cancelar</Button>
        <Button variant={danger ? 'danger' : 'primary'} onClick={() => onAnswer(true)}>{confirmLabel}</Button>
      </>}>
      <p className={danger ? 'admin-warning' : 'admin-muted'}>{message}</p>
    </Dialog>
  );
}
