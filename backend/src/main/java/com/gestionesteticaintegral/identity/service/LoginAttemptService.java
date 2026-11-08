package com.gestionesteticaintegral.identity.service;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.domain.LoginAttempt;
import com.gestionesteticaintegral.repository.LoginAttemptRepository;

/**
 * Bloqueo temporal por logins fallidos consecutivos (issue #98, RNF de
 * seguridad). Recibe el email ya normalizado.
 */
@Service
public class LoginAttemptService {

    private final LoginAttemptRepository repository;
    private final Clock clock;
    private final int maxFailures;
    private final Duration lockDuration;
    private final TransactionTemplate newTransaction;

    public LoginAttemptService(LoginAttemptRepository repository, Clock clock,
            PlatformTransactionManager transactionManager,
            @Value("${app.security.login-attempts.max-failures:5}") int maxFailures,
            @Value("${app.security.login-attempts.lock-duration:15m}") Duration lockDuration) {
        if (maxFailures < 1) {
            throw new IllegalArgumentException("app.security.login-attempts.max-failures must be at least 1");
        }
        this.repository = repository;
        this.clock = clock;
        this.maxFailures = maxFailures;
        this.lockDuration = lockDuration;
        this.newTransaction = new TransactionTemplate(transactionManager);
        // El login que falla hace rollback de su transacción; el fallo se guarda
        // en una propia para que ese rollback no lo borre.
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional(readOnly = true)
    public boolean isBlocked(String email) {
        return repository.findById(email)
                .map(attempt -> attempt.isLockedAt(clock.instant()))
                .orElse(false);
    }

    public void recordFailure(String email) {
        try {
            newTransaction.executeWithoutResult(status -> incrementOrCreate(email));
        } catch (DataIntegrityViolationException concurrentFirstFailure) {
            // Otro intento simultáneo creó la fila primero; ahora existe y el
            // bloqueo FOR UPDATE ordena los incrementos.
            newTransaction.executeWithoutResult(status -> incrementOrCreate(email));
        }
    }

    @Transactional
    public void reset(String email) {
        repository.deleteByEmail(email);
    }

    private void incrementOrCreate(String email) {
        LoginAttempt attempt = repository.findForUpdate(email)
                .orElseGet(() -> repository.saveAndFlush(LoginAttempt.start(email, clock.instant())));
        attempt.registerFailure(clock.instant(), maxFailures, lockDuration);
    }
}
