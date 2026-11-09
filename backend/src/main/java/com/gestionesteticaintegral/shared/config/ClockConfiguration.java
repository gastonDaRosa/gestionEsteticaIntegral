package com.gestionesteticaintegral.shared.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Reloj del sistema para reglas que trabajan con instantes (Instant) y no
 * dependen de la zona horaria. Se inyecta con @Qualifier("systemClock"); la
 * agenda usa su propio agendaClock con zona America/Montevideo.
 */
@Configuration
public class ClockConfiguration {

    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }
}
