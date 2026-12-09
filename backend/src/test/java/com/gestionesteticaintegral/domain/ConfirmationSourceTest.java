package com.gestionesteticaintegral.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ConfirmationSourceTest {

    @Test
    void eachSourceRequiresItsPendingStatus() {
        assertEquals(BookingStatus.PENDING_TRANSFER_VALIDATION,
                ConfirmationSource.VALIDATED_TRANSFER.getRequiredStatus());
        assertEquals(BookingStatus.PENDING_PAYMENT,
                ConfirmationSource.APPROVED_ONLINE_PAYMENT.getRequiredStatus());
        assertEquals(BookingStatus.PENDING_CASH_APPROVAL,
                ConfirmationSource.APPROVED_CASH.getRequiredStatus());
        assertEquals(BookingStatus.PENDING_ADMIN_APPROVAL,
                ConfirmationSource.APPROVED_NO_UPFRONT.getRequiredStatus());
    }
}
