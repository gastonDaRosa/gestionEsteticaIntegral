/** Only use the Checkout Pro URL supplied by the authenticated backend call. */
export function redirectToMercadoPago(checkoutUrl) {
  const destination = new URL(checkoutUrl);
  if (destination.protocol !== 'https:'
      || !/^(?:[a-z0-9-]+\.)*mercadopago\.com\.uy$/i.test(destination.hostname)) {
    throw new Error('Mercado Pago devolvió una dirección de pago no válida.');
  }
  window.location.assign(destination.href);
}
