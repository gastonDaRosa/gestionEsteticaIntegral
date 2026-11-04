package com.gestionesteticaintegral.identity.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.gestionesteticaintegral.repository.*;

class DemoUsersInitializerTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(DemoUsersInitializer.class)
            .withBean(UserRepository.class, () -> mock(UserRepository.class))
            .withBean(ClientRepository.class, () -> mock(ClientRepository.class))
            .withBean(AccessIdentityRepository.class, () -> mock(AccessIdentityRepository.class))
            .withBean(PasswordEncoder.class, () -> mock(PasswordEncoder.class));

    @Test void disabledByDefaultEvenInDev() {
        context.withPropertyValues("spring.profiles.active=dev")
                .run(c -> assertThat(c).doesNotHaveBean(DemoUsersInitializer.class));
    }

    @Test void notRegisteredInProductionEvenWhenFlagEnabled() {
        context.withPropertyValues("spring.profiles.active=prod", "app.demo-users.enabled=true")
                .run(c -> assertThat(c).doesNotHaveBean(DemoUsersInitializer.class));
    }

    @Test void mixedProfilesFailBeforeAnyRepositoryAccess() {
        context.withPropertyValues("spring.profiles.active=dev,prod", "app.demo-users.enabled=true",
                "app.demo-users.password=Demo!Tulipan789")
                .run(c -> {
                    assertThatThrownBy(() -> c.getBean(DemoUsersInitializer.class).run(null))
                            .isInstanceOf(IllegalStateException.class);
                    verifyNoInteractions(c.getBean(UserRepository.class));
                });
    }

    @Test void missingPasswordFailsWithoutCreatingAccounts() {
        context.withPropertyValues("spring.profiles.active=dev", "app.demo-users.enabled=true")
                .run(c -> {
                    assertThatThrownBy(() -> c.getBean(DemoUsersInitializer.class).run(null))
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("DEMO_USERS_PASSWORD");
                    verifyNoInteractions(c.getBean(UserRepository.class));
                });
    }
}
