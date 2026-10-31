package com.gestionesteticaintegral.domain;

import static org.assertj.core.api.Assertions.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TreatmentServiceTest {
    @Test
    void normalizesNameAndAllowsDepositEqualToPrice() {
        var service = new TreatmentService("  Facial  ", 60, BigDecimal.ONE, BigDecimal.ONE);
        assertThat(service.getName()).isEqualTo("Facial");
        assertThat(service.getCurrentDeposit()).isEqualByComparingTo(BigDecimal.ONE);
    }

    @Test
    void startsAsDraftAndRequiresExplicitPublication() {
        var service = new TreatmentService("Facial", 60, BigDecimal.TEN, BigDecimal.ONE);
        assertThat(service.getStatus()).isEqualTo(ServiceStatus.DRAFT);
        service.publish();
        assertThat(service.isPublished()).isTrue();
        assertThatIllegalStateException().isThrownBy(service::publish);
        service.deactivate();
        assertThat(service.getStatus()).isEqualTo(ServiceStatus.INACTIVE);
        assertThatIllegalStateException().isThrownBy(service::deactivate);
        service.publish();
        assertThat(service.isPublished()).isTrue();
    }

    @Test
    void rejectsExcessiveDepositAndPreservesExistingValues() {
        assertThatIllegalArgumentException().isThrownBy(() -> new TreatmentService("Facial", 60,
                BigDecimal.ZERO, BigDecimal.ONE));
        var service = new TreatmentService("Facial", 60, BigDecimal.TEN, BigDecimal.ONE);
        assertThatIllegalArgumentException().isThrownBy(() -> service.updateDetails("Otro", 30,
                BigDecimal.ZERO, BigDecimal.ONE));
        assertThat(service.getName()).isEqualTo("Facial");
        assertThat(service.getCurrentPrice()).isEqualByComparingTo(BigDecimal.TEN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "10000000000.00", "1.001"})
    void rejectsAmountsOutsideTheModel(String amount) {
        assertThatIllegalArgumentException().isThrownBy(() -> new TreatmentService("Facial", 60,
                new BigDecimal(amount), BigDecimal.ZERO));
        assertThatIllegalArgumentException().isThrownBy(() -> new TreatmentService("Facial", 60,
                BigDecimal.ZERO, new BigDecimal(amount)));
    }

    @Test
    void rejectsInvalidNameAndDurationWithoutChangingExistingData() {
        var service = new TreatmentService("Facial", 60, BigDecimal.TEN, BigDecimal.ZERO);
        assertThatIllegalArgumentException().isThrownBy(() -> service.updateDetails(" ", 60, BigDecimal.TEN, BigDecimal.ZERO));
        assertThatIllegalArgumentException().isThrownBy(() -> service.updateDetails("x".repeat(151), 60, BigDecimal.TEN, BigDecimal.ZERO));
        assertThatIllegalArgumentException().isThrownBy(() -> service.updateDetails("Otro", 0, BigDecimal.TEN, BigDecimal.ZERO));
        assertThat(service.getName()).isEqualTo("Facial");
        assertThat(service.getDurationMinutes()).isEqualTo(60);
    }
}
