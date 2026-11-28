import { useEffect } from 'react';

const FIELD = 'input, select, textarea';

function matchesUserInvalid(field) {
  try {
    return field.matches(':user-invalid');
  } catch {
    // Navegadores (o jsdom) que no conocen :user-invalid: se deja el campo como está.
    return null;
  }
}

/**
 * Lleva a los lectores de pantalla el estado que la CSS marca con :user-invalid.
 *
 * :user-invalid solo pinta el campo después de que la persona lo tocó y se fue, o de que intentó
 * enviar el formulario, pero no cambia aria-invalid. Este hook escucha, dentro de rootRef, cuando
 * un campo pierde el foco, cambia o es rechazado al enviar, y pone aria-invalid="true" o "false".
 *
 * Un aria-invalid="true" que no puso este hook (por ejemplo, un error que devolvió el servidor
 * y que el componente maneja con su prop) no se toca.
 */
export default function useUserInvalidAria(rootRef) {
  useEffect(() => {
    const root = rootRef.current;
    if (!root) return undefined;
    const flagged = new WeakSet();

    function sync(event) {
      const field = event.target;
      if (!field.matches?.(FIELD)) return;
      const invalid = event.type === 'invalid' ? true : matchesUserInvalid(field);
      if (invalid === null) return;
      if (invalid) {
        field.setAttribute('aria-invalid', 'true');
        flagged.add(field);
      } else if (flagged.has(field)) {
        field.setAttribute('aria-invalid', 'false');
        flagged.delete(field);
      }
    }

    // "invalid" no burbujea: se escucha en captura.
    root.addEventListener('focusout', sync);
    root.addEventListener('change', sync);
    root.addEventListener('input', sync);
    root.addEventListener('invalid', sync, true);
    return () => {
      root.removeEventListener('focusout', sync);
      root.removeEventListener('change', sync);
      root.removeEventListener('input', sync);
      root.removeEventListener('invalid', sync, true);
    };
  }, [rootRef]);
}
