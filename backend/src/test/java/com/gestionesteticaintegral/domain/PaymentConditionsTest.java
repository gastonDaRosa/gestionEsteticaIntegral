package com.gestionesteticaintegral.domain;

import static org.assertj.core.api.Assertions.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PaymentConditionsTest {
    private static final BigDecimal PRICE = new BigDecimal("1234.50");

    @Test void percentageUsesTwoDecimalsAndHalfUpRounding() {
        var terms = new PaymentConditions(PaymentMode.DEPOSIT, DepositType.PERCENTAGE,
                new BigDecimal("15"), true, false, false, PRICE);
        assertThat(terms.requiredAmount(PRICE)).isEqualByComparingTo("185.18");
    }
    @Test void zeroDepositAllowsOnlyAnAdministrativeRequestUntilTheClientChoosesFullPayment() {
        var terms = PaymentConditions.initial(BigDecimal.ZERO, PRICE);
        assertThat(terms.allows(PaymentMethod.NO_UPFRONT, BigDecimal.ZERO)).isTrue();
        assertThat(terms.allows(PaymentMethod.BANK_TRANSFER, BigDecimal.ZERO)).isFalse();
        assertThat(terms.allows(PaymentMethod.BANK_TRANSFER, PRICE)).isTrue();
        assertThat(terms.allows(PaymentMethod.MERCADO_PAGO, PRICE)).isFalse();
    }
    @Test void totalAlwaysFollowsCurrentPrice() {
        var terms = new PaymentConditions(PaymentMode.FULL_PAYMENT, null, null, true, true, false, PRICE);
        assertThat(terms.requiredAmount(new BigDecimal("2000"))).isEqualByComparingTo("2000");
        assertThatThrownBy(() -> new PaymentConditions(PaymentMode.FULL_PAYMENT,
                DepositType.FIXED_AMOUNT, BigDecimal.ZERO, true, true, false, PRICE)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void invalidAmountsAndPercentagesAreRejected() {
        for (String value : new String[]{"-1", "1234.51", "1.001"}) {
            assertThatThrownBy(() -> PaymentConditions.initial(new BigDecimal(value), PRICE))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        for (String value : new String[]{"0", "100.01", "-1"}) {
            assertThatThrownBy(() -> new PaymentConditions(PaymentMode.DEPOSIT, DepositType.PERCENTAGE,
                    new BigDecimal(value), true, true, false, PRICE)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(new PaymentConditions(PaymentMode.FULL_PAYMENT,
                null, null, false, false, false, PRICE).requiredAmount(PRICE)).isEqualByComparingTo(PRICE);
    }
    @Test void freeServicesCanRequestAdministrativeApprovalWithoutAPaymentMethod() {
        var terms = new PaymentConditions(PaymentMode.FULL_PAYMENT, null, null, false, false, false, BigDecimal.ZERO);
        assertThat(terms.allows(PaymentMethod.NO_UPFRONT, BigDecimal.ZERO)).isTrue();
        assertThat(terms.requiredAmount(PRICE)).isEqualByComparingTo(PRICE);
    }
    @Test void mercadoPagoCanBeTheOnlyMethodForPositivePricesAndIsIncludedInSnapshot() {
        var terms = new PaymentConditions(PaymentMode.FULL_PAYMENT, null, null,
                false, false, true, PRICE);

        assertThat(terms.isMercadoPagoEnabled()).isTrue();
        assertThat(terms.allows(PaymentMethod.MERCADO_PAGO, PRICE)).isTrue();
        assertThat(terms.snapshot(PRICE)).contains("mercadoPago=true");
        assertThat(new PaymentConditions(PaymentMode.FULL_PAYMENT, null, null,
                false, false, true, BigDecimal.ZERO).requiredAmount(BigDecimal.ZERO)).isEqualByComparingTo(BigDecimal.ZERO);
    }
    @Test void catalogEditReplacesPercentageWithTheEnteredFixedDeposit() {
        var service = new TreatmentService("Facial", 60, PRICE, new BigDecimal("200"));
        service.configurePaymentConditions(new PaymentConditions(PaymentMode.DEPOSIT,
                DepositType.PERCENTAGE, new BigDecimal("20"), true, true, false, PRICE));
        service.updateDetails("Facial", 60, new BigDecimal("1000"), new BigDecimal("200"));
        assertThat(service.getCurrentDeposit()).isEqualByComparingTo("200");
        assertThat(service.getPaymentConditions().getDepositType()).isEqualTo(DepositType.FIXED_AMOUNT);
        service.updateDetails("Facial", 60, new BigDecimal("1000"), BigDecimal.TEN);
        assertThat(service.getPaymentConditions().requiredAmount(service.getCurrentPrice()))
                .isEqualByComparingTo(BigDecimal.TEN);
    }
    @Test void fixedDepositPreventsReducingPriceBelowIt() {
        var service = new TreatmentService("Facial", 60, PRICE, new BigDecimal("200"));
        service.configurePaymentConditions(PaymentConditions.initial(new BigDecimal("200"), PRICE));
        assertThatThrownBy(() -> service.updateDetails("Facial", 60, BigDecimal.TEN, new BigDecimal("200")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
