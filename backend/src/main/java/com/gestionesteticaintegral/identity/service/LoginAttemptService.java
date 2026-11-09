package com.gestionesteticaintegral.identity.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.domain.LoginAttempt;
import com.gestionesteticaintegral.repository.LoginAttemptRepository;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

/**
 * Bloqueo temporal por logins fallidos consecutivos (issue #98, RNF de
 * seguridad). Recibe el email ya normalizado.
 */
@Slf4j
@Service
public class LoginAttemptService {

    private final LoginAttemptRepository repository;
    private final Clock clock;
    private final int maxFailures;
    private final Duration lockDuration;
    private final TransactionTemplate newTransaction;
    private final Counter lockouts;

    public LoginAttemptService(LoginAttemptRepository repository,
            @Qualifier("systemClock") Clock clock,
            PlatformTransactionManager transactionManager,
            MeterRegistry meterRegistry,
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
        // El fallo debe quedar guardado aunque quien llame haga rollback. El
        // login no abre transacción propia, así que esto no ocupa una segunda
        // conexión del pool.
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.lockouts = Counter.builder("auth.login.lockouts")
                .description("Emails bloqueados temporalmente por logins fallidos consecutivos")
                .register(meterRegistry);
    }

    @Transactional(readOnly = true)
    public boolean isBlocked(String email) {
        return repository.findById(email)
                .map(attempt -> attempt.isLockedAt(clock.instant()))
                .orElse(false);
    }

    public void recordFailure(String email) {
        Instant lockedUntil;
        try {
            lockedUntil = newTransaction.execute(status -> incrementOrCreate(email));
        } catch (DataIntegrityViolationException concurrentFirstFailure) {
            // Otro intento simultáneo creó la fila primero; ahora existe y el
            // bloqueo FOR UPDATE ordena los incrementos.
            lockedUntil = newTransaction.execute(status -> incrementOrCreate(email));
        }
        if (lockedUntil != null) {
            // Evento de seguridad, registrado después del commit. El email va
            // enmascarado para no dejar datos personales completos en los logs.
            lockouts.increment();
            log.warn("Login bloqueado temporalmente para {} hasta {} tras {} fallos consecutivos",
                    mask(email), lockedUntil, maxFailures);
        }
    }

    @Transactional
    public void reset(String email) {
        repository.deleteByEmail(email);
    }

    /** Devuelve hasta cuándo queda bloqueado si este fallo activó el bloqueo; si no, null. */
    private Instant incrementOrCreate(String email) {
        Instant now = clock.instant();
        LoginAttempt attempt = repository.findForUpdate(email)
                .orElseGet(() -> repository.saveAndFlush(LoginAttempt.start(email, now)));
        attempt.registerFailure(now, maxFailures, lockDuration);
        return attempt.isLockedAt(now) ? attempt.getLockedUntil() : null;
    }

    static String mask(String email) {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
