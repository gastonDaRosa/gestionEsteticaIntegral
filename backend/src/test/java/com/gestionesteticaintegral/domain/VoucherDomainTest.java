package com.gestionesteticaintegral.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class VoucherDomainTest {
    @Test
    void validityStartsOnIssueAndEachTreatmentKeepsItsOwnQuantity() {
        Client buyer = new Client(User.registerCustomer(null, "+59899123456"),
                "Ana", "Pérez", RegistrationSource.WEB);
        VoucherType type = new VoucherType("Promoción", new BigDecimal("1800.00"), 6);
        LocalDateTime purchasedAt = LocalDateTime.of(2030, 1, 1, 12, 0);
        LocalDateTime issuedAt = purchasedAt.plusDays(20);
        VoucherPurchase purchase = new VoucherPurchase(buyer, type,
                VoucherDestination.PERSONAL, new BigDecimal("1800.00"), purchasedAt);
        purchase.markPaid();
        Voucher voucher = Voucher.fromPurchase(purchase, buyer, issuedAt);
        TreatmentService facial = new TreatmentService("Facial", 60,
                new BigDecimal("1000.00"), BigDecimal.ZERO);
        TreatmentService laser = new TreatmentService("Láser", 30,
                new BigDecimal("900.00"), BigDecimal.ZERO);

        assertEquals(issuedAt.toLocalDate().plusMonths(6), voucher.getExpiresOn());
        assertEquals(2, new VoucherLine(voucher, facial, 2).getSessionsIncluded());
        assertEquals(1, new VoucherLine(voucher, laser, 1).getSessionsIncluded());
        assertThrows(IllegalArgumentException.class,
                () -> new VoucherLine(voucher, laser, 0));
    }
}
