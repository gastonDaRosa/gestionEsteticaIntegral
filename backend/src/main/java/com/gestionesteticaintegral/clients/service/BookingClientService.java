package com.gestionesteticaintegral.clients.service;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.clients.dto.BookingClient;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingClientService {
    private final ClientRepository clients;
    private final UserRepository users;

    @Transactional(readOnly = true)
    public List<BookingClient> search(String text) {
        String query = text.strip().toLowerCase(Locale.ROOT);
        if (query.length() < 2 || query.length() > 254) {
            throw new BusinessRuleException("INVALID_CLIENT_SEARCH", "Ingresá de 2 a 254 caracteres para buscar");
        }
        String digits = phoneDigits(query);
        String phone = digits.length() >= 3 ? digits : null;
        return clients.searchForBooking(query, phone, phone == null ? null : alternateUruguayanPhone(phone),
                PageRequest.of(0, 20))
                .stream().map(BookingClientService::view).toList();
    }

    @Transactional
    public BookingClient create(BookingClient.NewClient request) {
        String email = request.email() == null || request.email().isBlank()
                ? null : request.email().strip().toLowerCase(Locale.ROOT);
        String phone = null;
        if (request.phone() != null && !request.phone().isBlank()) {
            String input = request.phone().strip();
            String digits = phoneDigits(input);
            if (!input.matches("\\+?[0-9 ()-]+") || digits.length() < 7 || digits.length() > 15) {
                throw new BusinessRuleException("INVALID_CLIENT_PHONE", "Ingresá un teléfono válido con 7 a 15 dígitos");
            }
            String alternate = alternateUruguayanPhone(digits);
            phone = digits.startsWith("598") && digits.length() == 11 ? "+" + digits
                    : alternate != null ? "+" + alternate : digits;
            if (users.existsByBookingPhoneDigits(digits, alternate)) throw duplicate();
        }
        String identityDocument = IdentityDocuments.normalize(request.identityDocument());
        if (email == null && phone == null) {
            throw new BusinessRuleException("CLIENT_CONTACT_REQUIRED", "Ingresá un teléfono o un correo para identificar al cliente");
        }
        if (email != null && users.findByEmailAccess(email).isPresent()) throw duplicate();
        try {
            var user = users.save(User.registerCustomer(email, phone));
            var client = new Client(user, request.firstName(), request.lastName(), RegistrationSource.ADMINISTRATIVE);
            client.changeIdentityDocument(identityDocument);
            return view(clients.saveAndFlush(client));
        } catch (DataIntegrityViolationException exception) {
            // Las restricciones de contacto único también cubren altas simultáneas.
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState())) throw duplicate();
            }
            throw exception;
        }
    }

    public static BookingClient view(Client client) {
        return new BookingClient(client.getId(),
                (client.getFirstName() + " " + Objects.toString(client.getLastName(), "")).strip(),
                client.getUser().getPhone(), client.getUser().getEmailAccess());
    }

    private static String phoneDigits(String text) {
        return text.replaceAll("[^0-9]", "");
    }

    private static String alternateUruguayanPhone(String digits) {
        if (digits.matches("09[0-9]{7}")) return "598" + digits.substring(1);
        if (digits.matches("[24][0-9]{7}")) return "598" + digits;
        if (digits.matches("5989[0-9]{7}")) return "0" + digits.substring(3);
        if (digits.matches("598[24][0-9]{7}")) return digits.substring(3);
        return null;
    }

    private static ConflictException duplicate() {
        return new ConflictException("CLIENT_ALREADY_EXISTS",
                "El teléfono o correo ya está registrado. Buscá el cliente por ese dato antes de continuar.");
    }
}
