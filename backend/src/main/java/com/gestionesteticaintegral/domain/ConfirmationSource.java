package com.gestionesteticaintegral.domain;

/** Respaldo que habilita confirmar una reserva (CU46, RN3). */
public enum ConfirmationSource {
    APPROVED_ONLINE_PAYMENT(BookingStatus.PENDING_PAYMENT),
    VALIDATED_TRANSFER(BookingStatus.PENDING_TRANSFER_VALIDATION),
    APPROVED_CASH(BookingStatus.PENDING_CASH_APPROVAL),
    APPROVED_NO_UPFRONT(BookingStatus.PENDING_ADMIN_APPROVAL);

    private final BookingStatus requiredStatus;

    ConfirmationSource(BookingStatus requiredStatus) {
        this.requiredStatus = requiredStatus;
    }
    public BookingStatus getRequiredStatus() {
        return requiredStatus;
    }
}
