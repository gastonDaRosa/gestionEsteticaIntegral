package com.gestionesteticaintegral.support.fixtures;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.mockito.Mockito;

import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.User;

/** Crea objetos sintéticos nuevos y sin persistir para cada escenario. */
public final class DomainFixtures {
    // Fecha compartida para que los escenarios no dependan del día de ejecución.
    public static final LocalDateTime START = LocalDateTime.of(2035, 6, 10, 10, 0);

    private DomainFixtures() {
    }

    public static User customer() {
        return User.registerCustomer("client@example.test", null);
    }

    public static User staff(Role role) {
        return User.createAdministrativeUser(role.name().toLowerCase(java.util.Locale.ROOT)
                + "@example.test", null, role);
    }

    public static Client client(User user) {
        return new Client(user, "Ana", "Prueba", RegistrationSource.WEB);
    }

    public static Professional professional() {
        return new Professional(staff(Role.COLLABORATOR), "Profesional de prueba");
    }

    public static TreatmentService treatment() {
        return new TreatmentService("Facial de prueba", 60,
                new BigDecimal("1000.00"), new BigDecimal("200.00"));
    }

    public static ProfessionalService offering() {
        return new ProfessionalService(professional(), treatment(), AvailabilityMode.GENERAL);
    }

    public static Booking booking(PaymentMethod method) {
        LocalDateTime now = START.minusDays(3);

        // Controla el reloj al validar la retención y lo restaura al salir del bloque.
        try (var clock = Mockito.mockStatic(LocalDateTime.class, Mockito.CALLS_REAL_METHODS)) {
            clock.when(LocalDateTime::now).thenReturn(now);
            return Booking.requestWithPayment(client(customer()), offering(), START, START.plusHours(1),
                    START.minusDays(1), new BigDecimal("1000.00"), new BigDecimal("200.00"), method);
        }
    }
}
