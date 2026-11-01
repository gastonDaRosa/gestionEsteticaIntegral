package com.gestionesteticaintegral.identity.service;

import java.util.Locale;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LocalUserDetailsService implements UserDetailsService {

    private final AccessIdentityRepository accessIdentityRepository;

    @Transactional(readOnly = true)
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String email = username.trim().toLowerCase(Locale.ROOT);

        AccessIdentity identity = accessIdentityRepository
                .findByProviderAndProviderSubject(AuthProvider.LOCAL, email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        User user = identity.getUser();

        return org.springframework.security.core.userdetails.User
                .withUsername(email)
                .password(identity.getPasswordHash())
                .disabled(user.getStatus() != UserStatus.ACTIVE)
                .roles(user.getRole().name())
                .build();
    }

}
