package com.gestionesteticaintegral.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.dto.ProfileResponse;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    private static final UUID USER_ID = UUID.randomUUID();

    @Mock
    private UserRepository userRepository;
    @Mock
    private ClientRepository clientRepository;

    @InjectMocks
    private ProfileService profileService;

    private User givenUser() {
        User user = User.registerCustomer("ana@example.com", null);
        // El id lo genera JPA al persistir
        ReflectionTestUtils.setField(user, "id", USER_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    void userWithClientReturnsNamesAndAccountData() {
        User user = givenUser();
        when(clientRepository.findByUser(user))
                .thenReturn(Optional.of(new Client(user, "Ana", "Pérez", RegistrationSource.WEB)));

        ProfileResponse profile = profileService.getProfile(USER_ID);

        assertEquals(USER_ID, profile.id());
        assertEquals("Ana", profile.firstName());
        assertEquals("Pérez", profile.lastName());
        assertEquals("ana@example.com", profile.email());
        assertEquals("CUSTOMER", profile.role());
    }

    @Test
    void userWithoutClientReturnsNullNames() {
        User user = givenUser();
        when(clientRepository.findByUser(user)).thenReturn(Optional.empty());

        ProfileResponse profile = profileService.getProfile(USER_ID);

        assertNull(profile.firstName());
        assertNull(profile.lastName());
        assertEquals("ana@example.com", profile.email());
        assertEquals("CUSTOMER", profile.role());
    }

    @Test
    void missingUserFails() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> profileService.getProfile(USER_ID));
        verifyNoInteractions(clientRepository);
    }
}
