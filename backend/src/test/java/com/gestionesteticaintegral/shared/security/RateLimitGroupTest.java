package com.gestionesteticaintegral.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RateLimitGroupTest {

    @Test
    void authEndpointsHaveTheirOwnGroup() {
        assertThat(RateLimitGroup.of("POST", "/api/v1/auth/login")).contains(RateLimitGroup.LOGIN);
        assertThat(RateLimitGroup.of("POST", "/api/v1/auth/google")).contains(RateLimitGroup.LOGIN);
        assertThat(RateLimitGroup.of("POST", "/api/v1/auth/register")).contains(RateLimitGroup.ACCOUNTS);
        assertThat(RateLimitGroup.of("POST", "/api/v1/auth/activate")).contains(RateLimitGroup.ACCOUNTS);
        assertThat(RateLimitGroup.of("POST", "/api/v1/users/me/email-verification")).contains(RateLimitGroup.ACCOUNTS);
        assertThat(RateLimitGroup.of("POST", "/api/v1/auth/password-recovery"))
                .contains(RateLimitGroup.PASSWORD_RECOVERY);
        assertThat(RateLimitGroup.of("POST", "/api/v1/auth/password-recovery/confirm"))
                .contains(RateLimitGroup.PASSWORD_RECOVERY);
    }

    @Test
    void restOfTheApiUsesTheGeneralGroup() {
        assertThat(RateLimitGroup.of("GET", "/api/v1/catalog/public/services")).contains(RateLimitGroup.API);
        assertThat(RateLimitGroup.of("POST", "/api/v1/bookings")).contains(RateLimitGroup.API);
        assertThat(RateLimitGroup.of("GET", "/api/v1/auth/login")).contains(RateLimitGroup.API);
    }

    @Test
    void webhooksPreflightAndNonApiPathsAreNotLimited() {
        assertThat(RateLimitGroup.of("POST", "/api/v1/webhooks/mercadopago")).isEmpty();
        assertThat(RateLimitGroup.of("OPTIONS", "/api/v1/auth/login")).isEmpty();
        assertThat(RateLimitGroup.of("GET", "/actuator/health")).isEmpty();
    }
}
