import { createElement, useCallback, useRef, useState } from 'react';
import ConfirmDialog from '../components/admin/ConfirmDialog.jsx';

/**
 * Reemplazo de window.confirm() con el modal del panel:
 *   const [confirm, confirmDialog] = useConfirm();
 *   if (!(await confirm({ title, message, confirmLabel, danger: true }))) return;
 * y renderizar {confirmDialog} en el componente.
 */
export default function useConfirm() {
  const [request, setRequest] = useState(null);
  const resolver = useRef(null);

  const confirm = useCallback((options) => new Promise((resolve) => {
    resolver.current = resolve;
    setRequest(options);
  }), []);

  function answer(value) {
    resolver.current?.(value);
    resolver.current = null;
    setRequest(null);
  }

  const dialog = request ? createElement(ConfirmDialog, { ...request, onAnswer: answer }) : null;
  return [confirm, dialog];
}
