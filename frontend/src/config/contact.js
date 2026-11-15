// Datos de contacto de la estética que dependen del ambiente (.env).
// VITE_CONTACT_WHATSAPP: número en formato internacional sin "+" ni espacios, por ejemplo 59899123456.
const whatsappNumber = (import.meta.env.VITE_CONTACT_WHATSAPP || '').replace(/\D/g, '');

/** Link de WhatsApp con un mensaje inicial, o null si el número no está configurado. */
export function whatsappLink(message = '') {
  if (!whatsappNumber) return null;
  const text = message ? '?text=' + encodeURIComponent(message) : '';
  return `https://wa.me/${whatsappNumber}${text}`;
}
