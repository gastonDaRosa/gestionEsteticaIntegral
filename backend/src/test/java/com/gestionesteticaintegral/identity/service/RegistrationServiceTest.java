package com.gestionesteticaintegral.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.exception.EmailAlreadyRegisteredException;
import com.gestionesteticaintegral.identity.exception.PhoneAlreadyRegisteredException;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RegistrationServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private ClientRepository clientRepository;
    @Mock
    private AccessIdentityRepository accessIdentityRepository;

    @InjectMocks
    private RegistrationService registrationService;

    private final NewCustomerData customer =
            new NewCustomerData("ana@gmail.com", "+59899123456", "Ana", "Pérez", "1.0");

    @BeforeEach
    void saveReturnsTheSameEntity() {
        // Como haría JPA: save devuelve la entidad guardada
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void registerLocalCreatesUserClientAndLocalAccess() {
        User user = registrationService.registerLocal(customer, "hash-bcrypt");

        assertEquals(Role.CUSTOMER, user.getRole());
        assertEquals("ana@gmail.com", user.getEmailAccess());
        assertEquals("+59899123456", user.getPhone());

        ArgumentCaptor<Client> client = ArgumentCaptor.forClass(Client.class);
        verify(clientRepository).save(client.capture());
        assertSame(user, client.getValue().getUser());
        assertEquals("Ana", client.getValue().getFirstName());
        assertEquals("Pérez", client.getValue().getLastName());
        assertEquals(RegistrationSource.WEB, client.getValue().getRegistrationSource());

        ArgumentCaptor<AccessIdentity> access = ArgumentCaptor.forClass(AccessIdentity.class);
        verify(accessIdentityRepository).save(access.capture());
        assertEquals(AuthProvider.LOCAL, access.getValue().getProvider());
        assertEquals("ana@gmail.com", access.getValue().getProviderSubject());
        assertEquals("hash-bcrypt", access.getValue().getPasswordHash());
    }

    @Test
    void registerLocalRejectsEmailThatUsesGoogle() {
        User existing = User.registerCustomer("ana@gmail.com", null);
        when(userRepository.findByEmailAccess("ana@gmail.com")).thenReturn(Optional.of(existing));
        when(accessIdentityRepository.existsByUserAndProvider(existing, AuthProvider.GOOGLE)).thenReturn(true);

        EmailAlreadyRegisteredException exception = assertThrows(EmailAlreadyRegisteredException.class,
                () -> registrationService.registerLocal(customer, "hash-bcrypt"));

        assertEquals("ACCOUNT_USES_GOOGLE", exception.getCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerLocalRejectsEmailThatUsesPassword() {
        User existing = User.registerCustomer("ana@gmail.com", null);
        when(userRepository.findByEmailAccess("ana@gmail.com")).thenReturn(Optional.of(existing));
        when(accessIdentityRepository.existsByUserAndProvider(existing, AuthProvider.GOOGLE)).thenReturn(false);

        EmailAlreadyRegisteredException exception = assertThrows(EmailAlreadyRegisteredException.class,
                () -> registrationService.registerLocal(customer, "hash-bcrypt"));

        assertEquals("ACCOUNT_USES_PASSWORD", exception.getCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerLocalRejectsPhoneAlreadyRegistered() {
        when(userRepository.findByEmailAccess("ana@gmail.com")).thenReturn(Optional.empty());
        when(userRepository.existsByPhone("+59899123456")).thenReturn(true);

        PhoneAlreadyRegisteredException exception = assertThrows(PhoneAlreadyRegisteredException.class,
                () -> registrationService.registerLocal(customer, "hash-bcrypt"));

        assertEquals("PHONE_ALREADY_REGISTERED", exception.getCode());
        verify(userRepository, never()).save(any());
        verify(accessIdentityRepository, never()).save(any());
    }

    @Test
    void registerWithGoogleCreatesUserWithoutPhoneAndGoogleAccess() {
        NewCustomerData googleCustomer = new NewCustomerData("ana@gmail.com", null, "Ana", "Pérez", "1.0");

        User user = registrationService.registerWithGoogle("google-sub-123", googleCustomer);

        assertNull(user.getPhone());
        verify(clientRepository).save(any(Client.class));
        ArgumentCaptor<AccessIdentity> access = ArgumentCaptor.forClass(AccessIdentity.class);
        verify(accessIdentityRepository).save(access.capture());
        assertEquals(AuthProvider.GOOGLE, access.getValue().getProvider());
        assertEquals("google-sub-123", access.getValue().getProviderSubject());
        assertNull(access.getValue().getPasswordHash());
    }
}
