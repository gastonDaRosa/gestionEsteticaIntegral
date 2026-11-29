import { useRef } from 'react';

/**
 * Cierre al tocar el fondo de un <dialog> modal.
 *
 * Con showModal(), un clic sobre el ::backdrop llega con el propio <dialog> como target. Pero
 * un clic también "termina" en el <dialog> si la persona aprieta dentro de un campo, arrastra
 * para seleccionar texto y suelta afuera. Por eso se exige que el puntero se haya apretado y
 * soltado sobre el fondo, no solo soltado.
 *
 * El atributo closedby="any" haría esto solo, pero Safari todavía no lo soporta.
 *
 * Devuelve los manejadores para poner en el <dialog>: {...backdropHandlers}.
 */
export default function useBackdropDismiss(dialogRef, onDismiss) {
  const pressedOn = useRef(null);

  return {
    onPointerDown(event) {
      pressedOn.current = event.target;
    },
    onClick(event) {
      const startedOn = pressedOn.current;
      pressedOn.current = null;
      const dialog = dialogRef.current;
      if (event.target !== dialog) return;
      // Sin pointerdown previo (por ejemplo, un clic sintético) cuenta solo dónde se soltó.
      if (startedOn && startedOn !== dialog) return;
      onDismiss(event);
    },
  };
}
