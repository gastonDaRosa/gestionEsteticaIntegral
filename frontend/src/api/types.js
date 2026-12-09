// @ts-check
// Contratos de la API (los DTO del backend) escritos como tipos JSDoc. No generan código:
// sirven para que el editor y `npm run typecheck` avisen si se usa un campo que no existe.
// Si cambia un record en el backend, se actualiza acá. Fechas: LocalDateTime sin zona
// ("2026-11-18T12:00:00"); importes: BigDecimal, que llega como número.

/**
 * @typedef {'PENDING_ADMIN_APPROVAL' | 'PENDING_PAYMENT' | 'PENDING_TRANSFER_VALIDATION'
 *   | 'PENDING_CASH_APPROVAL' | 'CASH_REJECTED' | 'CONFIRMED' | 'EXPIRED' | 'CANCELLED_BY_CLIENT' | 'CANCELLED_BY_BUSINESS'
 *   | 'PENDING_ATTENDANCE_CONFIRMATION' | 'ATTENDED' | 'NO_SHOW'} BookingStatus
 * @typedef {'NO_UPFRONT' | 'BANK_TRANSFER' | 'CASH' | 'MERCADO_PAGO'} PaymentMethod
 * @typedef {'DEPOSIT' | 'FULL'} PaymentChoice
 * @typedef {string} LocalDateTime
 */

/**
 * Servicio publicado (catalog/dto/ServiceResponse).
 * @typedef {object} PublicService
 * @property {string} id
 * @property {string} name
 * @property {number} durationMinutes
 * @property {number} currentPrice
 * @property {number} currentDeposit
 * @property {string} status
 * @property {string | null} description
 * @property {string | null} conditions
 * @property {number} waitingMinutes
 * @property {boolean} [specialDay]
 * @property {boolean} paymentConditionsConfigured
 */

/**
 * Profesional que ofrece el servicio (PublicCatalogService.ProfessionalOption).
 * @typedef {object} ProfessionalOption
 * @property {string} professionalServiceId
 * @property {string} name
 */

/**
 * Horario libre (PublicCatalogService.Slot).
 * @typedef {object} Slot
 * @property {string} professionalServiceId
 * @property {string} professionalName
 * @property {LocalDateTime} startsAt
 * @property {LocalDateTime} endsAt
 */

/**
 * Condiciones de pago vigentes (payments/dto/PaymentConditionsResponse).
 * @typedef {object} PaymentConditions
 * @property {string} serviceId
 * @property {number} price
 * @property {'DEPOSIT' | 'FULL_PAYMENT'} paymentMode
 * @property {'FIXED_AMOUNT' | 'PERCENTAGE' | null} [depositType]
 * @property {number | null} [depositValue]
 * @property {number} requiredAmount
 * @property {boolean} transferEnabled
 * @property {boolean} cashEnabled
 * @property {boolean} mercadoPagoEnabled
 * @property {boolean} mercadoPagoAvailable
 * @property {boolean} transferAvailable
 * @property {number} paymentHoldHours
 * @property {number} approvalHoldHours
 * @property {number} version
 * @property {number} settingsVersion versión de la configuración global de pagos
 * @property {BankTransferSettings[]} accounts cuentas para transferir; la primera es la principal
 */

/**
 * Configuración global de pagos (payments/dto/PaymentSettingsResponse). Vale para todos los servicios.
 * @typedef {object} PaymentSettings
 * @property {boolean} transferEnabled
 * @property {boolean} cashEnabled pago al asistir, solo en servicios con seña $0
 * @property {boolean} mercadoPagoEnabled
 * @property {boolean} [mercadoPagoAvailable] la integración tiene credenciales en el backend
 * @property {number | ''} paymentHoldHours
 * @property {number | ''} approvalHoldHours
 * @property {number} version
 * @property {BankTransferSettings[]} accounts
 */

/**
 * Resumen del turno antes de reservar (bookings/dto/BookingPreviewResponse).
 * @typedef {object} BookingPreview
 * @property {string} professionalServiceId
 * @property {string} serviceName
 * @property {string} professionalName
 * @property {LocalDateTime} startsAt
 * @property {LocalDateTime} endsAt
 * @property {number} durationMinutes
 * @property {number} price
 * @property {number} deposit
 * @property {PaymentConditions | null} paymentConditions
 */

/**
 * Reserva recién creada (bookings/dto/BookingRequestResult).
 * @typedef {object} BookingRequestResult
 * @property {string} bookingId
 * @property {BookingStatus} status
 * @property {LocalDateTime | null} heldUntil
 * @property {PaymentMethod} paymentMethod
 * @property {number | null} requestedPaymentAmount
 */

/**
 * Datos bancarios (payments/dto/BankTransferSettingsDetails).
 * @typedef {object} BankTransferSettings
 * @property {boolean} configured
 * @property {string} bankName
 * @property {string} accountHolder
 * @property {string} accountType
 * @property {string} accountNumber
 * @property {string} currency
 * @property {string | null} instructions
 * @property {string} [id] "MAIN" para la principal, "ACCOUNT_1"… para las demás
 */

/**
 * Reserva propia de la clienta (bookings/dto/BookingQueryDetails).
 * @typedef {object} MyBooking
 * @property {string} bookingId
 * @property {string} serviceId
 * @property {string} serviceName
 * @property {string} professionalName
 * @property {LocalDateTime} startsAt
 * @property {LocalDateTime} endsAt
 * @property {BookingStatus} status
 * @property {LocalDateTime | null} heldUntil
 * @property {number} agreedPrice
 * @property {number} agreedDeposit
 * @property {PaymentMethod} paymentMethod
 * @property {Omit<BankTransferSettings, 'configured'> | null} transferDetails
 * @property {number | null} requestedPaymentAmount
 * @property {string | null} paymentStatus
 * @property {'PENDING'|'CONFIRMED'|'REVIEW'|null} [paymentContinuationStatus]
 * @property {string | null} paymentStatusReason
 * @property {number} [clientRescheduleCount] veces que la clienta lo reprogramó desde la web (máximo 1)
 */

/**
 * Respuesta de POST /bookings/{id}/cancellation (bookings/dto/BookingCancellationResult).
 * noticeQueued indica si quedó registrado el aviso a la estética.
 * @typedef {object} BookingCancellationResult
 * @property {MyBooking} booking
 * @property {boolean} noticeQueued
 */

/**
 * Respuesta de POST /bookings/{id}/reschedule (bookings/dto/ClientRescheduleResult), igual que la cancelación.
 * @typedef {BookingCancellationResult} ClientRescheduleResult
 */

/**
 * Turno visto por el personal (bookings/dto/StaffBookingPending).
 * @typedef {object} StaffBooking
 * @property {string} bookingId
 * @property {string} professionalId
 * @property {string} professionalName
 * @property {string} clientName
 * @property {string} serviceName
 * @property {LocalDateTime} startsAt
 * @property {LocalDateTime} endsAt
 * @property {LocalDateTime | null} heldUntil
 * @property {BookingStatus} status
 * @property {PaymentMethod} paymentMethod
 * @property {string | null} proofId
 * @property {number | null} requestedPaymentAmount
 * @property {{previousBookings: number, noShows: number} | null} [cashHistory]
 */

/**
 * Respuesta al subir un comprobante (payments/dto/TransferProofReceipt).
 * @typedef {object} TransferProofReceipt
 * @property {string} proofId
 * @property {BookingStatus} bookingStatus
 */

/**
 * Pago iniciado en Mercado Pago (payments/dto/MercadoPagoCheckoutResponse).
 * @typedef {object} MercadoPagoCheckout
 * @property {string} bookingId
 * @property {string} checkoutUrl
 */

export {};

/**
 * @typedef {'PREPARING'|'CHECKOUT_READY'|'PROCESSING'|'OUTCOME_UNKNOWN'|'TECHNICAL_ERROR'|'APPROVED'|'REJECTED'|'CANCELLED'} OnlinePaymentAttemptStatus
 * @typedef {{attemptId: string, status: OnlinePaymentAttemptStatus, amount: number|string,
 * currency: string, concept: string, createdAt: string, detail: string|null}} OnlinePaymentAttempt
 * @typedef {{bookingId: string, amount: number|string, currency: string, heldUntil: string|null,
 * canContinue: boolean, attempts: OnlinePaymentAttempt[]}} OnlinePaymentHistory
 */

/**
 * @typedef {{id: string, bookingId: string, orderId: string, status: 'PENDING'|'CONFIRMED'|'REVIEW',
 * amount: number|string, currency: string, attempts: number, nextAttemptAt: string, lastError: string|null}} PaymentContinuation
 * @typedef {{id: string, bookingId: string|null, orderId: string|null, result: string,
 * remoteStatus: string|null, remoteDetail: string|null, amount: number|string|null, currency: string|null,
 * detail: string, reviewRequired: boolean, createdAt: string}} PaymentVerification
 */
