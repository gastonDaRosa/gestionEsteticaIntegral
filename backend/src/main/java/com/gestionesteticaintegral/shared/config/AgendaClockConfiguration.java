package com.gestionesteticaintegral.shared.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.*;

@Configuration
public class AgendaClockConfiguration {
    @Bean
    public Clock agendaClock() { return Clock.system(ZoneId.of("America/Montevideo")); }
}
