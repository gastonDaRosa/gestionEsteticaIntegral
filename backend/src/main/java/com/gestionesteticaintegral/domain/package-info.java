/**
 * Capa de Dominio Unificada (Modelo Conceptual 2.9.4 y MER Lógico 2.9.5).
 *
 * Concentra todas las entidades JPA (@Entity) y enumerados del negocio en un
 * único paquete para facilitar las relaciones entre conceptos y mantener una
 * única representación independientemente del canal (Web, WhatsApp o Admin):
 *
 * - Identidad y Acceso: User, Role, UserStatus, AccessIdentity
 * - Clientes y Fichas: Client, PreConsultationForm, ClinicalRecord, DataConsent
 * - Catálogo y Agenda: TreatmentService, Professional, ProfessionalService,
 *   ProfessionalAvailability, ServiceAvailability, ProfessionalBlock,
 *   AvailabilityMode, FrequentContent
 * - Reservas y Atención: Booking, BookingStatus, Attendance
 * - Pagos y Comprobantes: Payment, PaymentMethod, PaymentStatus, Receipt, LatePaymentIncident
 * - Packs y Cuponeras: VoucherType, VoucherPurchase, Voucher, VoucherMovement
 * - Comunicación y Auditoría: Notification, Reminder, AuditLog
 */
package com.gestionesteticaintegral.domain;
