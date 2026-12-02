package com.gestionesteticaintegral.identity.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.ServiceStatus;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.ProfessionalRepository;
import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Component
@ConditionalOnProperty(prefix = "app.leniza-demo", name = {"enabled", "catalog-enabled"}, havingValue = "true")
@RequiredArgsConstructor
public class LenizaDemoInitializer implements ApplicationRunner {
    private static final String EMAIL = "leniza@demo";
    private static final String NAME = "Leniza";

    private final UserRepository users;
    private final AccessIdentityRepository identities;
    private final ProfessionalRepository professionals;
    private final ProfessionalServiceRepository offerings;
    private final TreatmentServiceRepository treatments;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;

    @Value("${app.leniza-demo.password}")
    private String password;

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        // Serializa la creación cuando arrancan varias instancias contra la misma base.
        jdbc.execute("SELECT pg_advisory_xact_lock(hashtextextended('leniza-demo', 0))");
        if (users.findByEmailAccess(EMAIL).isPresent()
                || identities.findByProviderAndProviderSubject(AuthProvider.LOCAL, EMAIL).isPresent()) {
            return;
        }
        if (password.isBlank() || password.length() < 12
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("LENIZA_DEMO_PASSWORD requiere al menos 12 caracteres y hasta 72 bytes");
        }
        var catalog = treatments.findAll();
        var initialTreatments = new ClassPathResource("catalog/v16-services.tsv")
                .getContentAsString(StandardCharsets.UTF_8).lines()
                .map(line -> findTreatment(catalog, line.split("\t", 2)))
                .distinct()
                .toList();

        var user = User.createAdministrativeUser(EMAIL, null, Role.ADMIN);
        user.setDisplayName(NAME);
        users.save(user);
        identities.save(AccessIdentity.forLocal(user, EMAIL, encoder.encode(password)));
        var professional = professionals.save(new Professional(user, NAME));

        // Publica los borradores de la precarga y conserva los servicios dados de baja.
        initialTreatments.stream()
                .filter(treatment -> treatment.getStatus() == ServiceStatus.DRAFT)
                .forEach(TreatmentService::publish);
        offerings.saveAll(catalog.stream()
                .filter(TreatmentService::isPublished)
                .map(treatment -> new ProfessionalService(professional, treatment, AvailabilityMode.CENTER_HOURS))
                .toList());
    }

    private TreatmentService findTreatment(List<TreatmentService> catalog, String[] entry) {
        var seedId = UUID.fromString(entry[0]);
        var name = entry[1];
        var matches = catalog.stream()
                .filter(treatment -> treatment.getId().equals(seedId)
                        || treatment.getName().strip().equalsIgnoreCase(name))
                .sorted(Comparator.comparing(treatment -> !treatment.getId().equals(seedId)))
                .toList();
        if (matches.isEmpty() || (matches.size() > 1 && !matches.getFirst().getId().equals(seedId))) {
            throw new IllegalStateException("No se pudo identificar un único tratamiento de la precarga: " + name);
        }
        return matches.getFirst();
    }
}
