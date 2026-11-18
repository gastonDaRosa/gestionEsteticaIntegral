// @ts-check
import { apiRequest } from './httpClient.js';

/** @param {number} page @param {AbortSignal} [signal] @returns {Promise<import('./types.js').PaymentContinuation[]>} */
export function getPaymentContinuations(page, signal) {
  return apiRequest('/admin/mercado-pago/continuations?page=' + page, { signal });
}
/** @param {number} page @param {AbortSignal} [signal] @returns {Promise<import('./types.js').PaymentVerification[]>} */
export function getPaymentVerifications(page, signal) {
  return apiRequest('/admin/mercado-pago/verifications?page=' + page, { signal });
}
/** @param {string} id @returns {Promise<import('./types.js').PaymentContinuation>} */
export function retryPaymentContinuation(id) {
  return apiRequest('/admin/mercado-pago/continuations/' + encodeURIComponent(id) + '/retry', { method: 'POST' });
}
