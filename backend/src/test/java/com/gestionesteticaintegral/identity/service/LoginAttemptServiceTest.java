package com.gestionesteticaintegral.identity.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LoginAttemptServiceTest {

    @Test
    void masksEmailForLogs() {
        assertThat(LoginAttemptService.mask("ana.perez@gmail.com")).isEqualTo("a***@gmail.com");
        assertThat(LoginAttemptService.mask("sin-arroba")).isEqualTo("***");
    }
}
