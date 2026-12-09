package com.gestionesteticaintegral.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;

@ExtendWith(MockitoExtension.class)
class LocalUserDetailsServiceTest {

    private static final String EMAIL = "ana@example.com";

    @Mock
    private AccessIdentityRepository accessIdentityRepository;

    @InjectMocks
    private LocalUserDetailsService localUserDetailsService;

    private User givenLocalIdentity() {
        User user = User.registerCustomer(EMAIL, null);
        AccessIdentity identity = AccessIdentity.forLocal(user, EMAIL, "hash-bcrypt");
        when(accessIdentityRepository.findByProviderAndProviderSubject(AuthProvider.LOCAL, EMAIL))
                .thenReturn(Optional.of(identity));
        return user;
    }

    @Test
    void activeLocalIdentityLoadsEnabledUserWithHashAndRole() {
        givenLocalIdentity();

        UserDetails details = localUserDetailsService.loadUserByUsername(EMAIL);

        assertEquals(EMAIL, details.getUsername());
        assertEquals("hash-bcrypt", details.getPassword());
        assertTrue(details.isEnabled());
        assertEquals(List.of("ROLE_CUSTOMER"),
                details.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList());
    }

    @Test
    void emailIsNormalizedBeforeLookup() {
        givenLocalIdentity();

        UserDetails details = localUserDetailsService.loadUserByUsername("  ANA@Example.COM ");

        assertEquals(EMAIL, details.getUsername());
        verify(accessIdentityRepository).findByProviderAndProviderSubject(AuthProvider.LOCAL, EMAIL);
    }

    @ParameterizedTest
    @EnumSource(value = UserStatus.class, names = { "BLOCKED", "DISABLED" })
    void nonActiveUserLoadsAsDisabled(UserStatus status) {
        givenLocalIdentity().changeStatus(status);

        assertFalse(localUserDetailsService.loadUserByUsername(EMAIL).isEnabled());
    }

    @Test
    void missingLocalIdentityFailsWithoutExposingTheEmail() {
        when(accessIdentityRepository.findByProviderAndProviderSubject(AuthProvider.LOCAL, EMAIL))
                .thenReturn(Optional.empty());

        UsernameNotFoundException exception = assertThrows(UsernameNotFoundException.class,
                () -> localUserDetailsService.loadUserByUsername(EMAIL));

        assertFalse(exception.getMessage().contains(EMAIL));
    }
}
