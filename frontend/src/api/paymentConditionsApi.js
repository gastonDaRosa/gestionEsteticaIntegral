import { apiRequest } from './httpClient.js';

export const getPaymentConditions = (id, signal) =>
  apiRequest(`/admin/services/${id}/payment-conditions`, { signal });
export const savePaymentConditions = (id, data) =>
  apiRequest(`/admin/services/${id}/payment-conditions`, { method: 'PUT', body: JSON.stringify(data) });
export const getPaymentConditionsHistory = (id, signal) =>
  apiRequest(`/admin/services/${id}/payment-conditions/history`, { signal });
