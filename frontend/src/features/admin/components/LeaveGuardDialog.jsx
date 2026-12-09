import Button from '../../../components/ui/Button.jsx';
import useLeaveGuard from '../../../hooks/useLeaveGuard.js';
import Dialog from './Dialog.jsx';

/** Confirmación al salir de una pantalla del panel con cambios sin guardar (ver useLeaveGuard). */
export default function LeaveGuardDialog({ dirty }) {
  const { target, stay, leave } = useLeaveGuard(dirty);
  if (!target) return null;
  return <Dialog title="¿Salir sin guardar?" onClose={stay} mobileClose={false}
    description="Tenés cambios que todavía no guardaste. Si salís, se pierden."
    footer={<>
      <Button variant="secondary" onClick={stay} data-autofocus>Seguir editando</Button>
      <Button variant="danger" onClick={leave}>Salir sin guardar</Button>
    </>} />;
}
