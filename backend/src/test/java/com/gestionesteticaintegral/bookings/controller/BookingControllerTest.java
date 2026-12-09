package com.gestionesteticaintegral.bookings.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import com.gestionesteticaintegral.bookings.dto.BookingPreviewResponse;
import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.bookings.dto.BookingRequestResult;
import com.gestionesteticaintegral.bookings.service.BookingCancellationService;
import com.gestionesteticaintegral.bookings.service.BookingPreviewService;
import com.gestionesteticaintegral.bookings.service.BookingQueryService;
import com.gestionesteticaintegral.bookings.service.BookingRequestService;
import com.gestionesteticaintegral.bookings.service.ClientRescheduleService;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.payments.service.TransferProofService;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.config.SecurityConfig;
import com.gestionesteticaintegral.shared.exception.ConflictException;

@WebMvcTest(BookingController.class)
@Import({SecurityConfig.class, com.gestionesteticaintegral.clients.service.ClientProfileService.class})
class BookingControllerTest {
    private static final String URL = "/api/v1/bookings";
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID CLIENT_ID = UUID.randomUUID();
    private static final UUID OFFERING_ID = UUID.randomUUID();
    private static final UUID KEY = UUID.randomUUID();

    @Autowired MockMvc mvc;
    @MockitoBean BookingRequestService bookingRequests;
    @MockitoBean BookingPreviewService previews;
    @MockitoBean BookingQueryService queries;
    @MockitoBean TransferProofService transferProofs;
    @MockitoBean ClientRepository clients;
    @MockitoBean JwtService jwtService;
    @MockitoBean UserRepository users;
    @MockitoBean BookingCancellationService cancellations;
    @MockitoBean ClientRescheduleService clientReschedules;

    @BeforeEach void givenAuthenticatedClient() {
        var user = User.registerCustomer("booking-client@example.test", null);
        ReflectionTestUtils.setField(user, "id", USER_ID);
        var client = new Client(user, "Cliente", "Prueba", RegistrationSource.WEB);
        ReflectionTestUtils.setField(client, "id", CLIENT_ID);
        when(jwtService.validateToken("valid-token"))
                .thenReturn(new JwtService.AuthenticatedUser(USER_ID, Role.CUSTOMER));
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
        when(clients.findByUserId(USER_ID)).thenReturn(Optional.of(client));
    }

    private String body() {
        return """
                {"professionalServiceId":"%s","startsAt":"2035-06-08T10:00:00",
                 "paymentMethod":"CASH"}
                """.formatted(OFFERING_ID);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder validPost() {
        return post(URL).header(HttpHeaders.AUTHORIZATION, "Bearer valid-token")
                .header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON)
                .content(body());
    }

    @Test void publicPreviewShowsCurrentServerAmountsForSelectedSlot() throws Exception {
        when(previews.preview(OFFERING_ID, LocalDateTime.of(2035, 6, 8, 10, 0)))
                .thenReturn(new BookingPreviewResponse(OFFERING_ID, "Tratamiento",
                        "Leniza", LocalDateTime.of(2035, 6, 8, 10, 0),
                        LocalDateTime.of(2035, 6, 8, 11, 0), 60,
                        new BigDecimal("1000.00"), new BigDecimal("200.00"), null));
        mvc.perform(get(URL + "/preview").param("professionalServiceId", OFFERING_ID.toString())
                        .param("startsAt", "2035-06-08T10:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceName").value("Tratamiento"))
                .andExpect(jsonPath("$.professionalName").value("Leniza"))
                .andExpect(jsonPath("$.price").value(1000.0));
        verifyNoInteractions(bookingRequests);
    }
    @Test void createsPendingBookingUsingOnlyAuthenticatedClientAndServerAmounts() throws Exception {
        var result = new BookingRequestResult(UUID.randomUUID(), OFFERING_ID,
                LocalDateTime.of(2035, 6, 8, 10, 0), LocalDateTime.of(2035, 6, 8, 11, 0),
                BookingStatus.PENDING_CASH_APPROVAL, LocalDateTime.of(2035, 6, 7, 10, 0),
                new BigDecimal("1000.00"), new BigDecimal("200.00"), PaymentMethod.CASH, new BigDecimal("200.00"));
        when(bookingRequests.request(any())).thenReturn(result);
        var attackerControlled = body().trim().replaceFirst("}$",
                ",\"clientId\":\"" + UUID.randomUUID() + "\",\"agreedPrice\":1,\"agreedDeposit\":0}");

        mvc.perform(post(URL).header(HttpHeaders.AUTHORIZATION, "Bearer valid-token")
                        .header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON)
                        .content(attackerControlled))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION,
                        "/api/v1/bookings/" + result.bookingId()))
                .andExpect(jsonPath("$.bookingId").value(result.bookingId().toString()))
                .andExpect(jsonPath("$.status").value("PENDING_CASH_APPROVAL"))
                .andExpect(jsonPath("$.agreedPrice").value(1000.0))
                .andExpect(jsonPath("$.agreedDeposit").value(200.0))
                .andExpect(jsonPath("$.heldUntil").value("2035-06-07T10:00:00"));

        var command = ArgumentCaptor.forClass(BookingRequestCommand.class);
        verify(bookingRequests).request(command.capture());
        assertThat(command.getValue().clientId()).isEqualTo(CLIENT_ID);
        assertThat(command.getValue().professionalServiceId()).isEqualTo(OFFERING_ID);
        assertThat(command.getValue().requestKey()).isEqualTo(KEY);
        assertThat(command.getValue().paymentMethod()).isEqualTo(PaymentMethod.CASH);
    }

    @Test void unauthenticatedRequestReturns401() throws Exception {
        mvc.perform(post(URL).header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(bookingRequests);
    }

    @Test void missingClientProfileReturns422WithoutCreatingBooking() throws Exception {
        when(clients.findByUserId(USER_ID)).thenReturn(Optional.empty());
        mvc.perform(validPost())
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CLIENT_PROFILE_REQUIRED"));
        verifyNoInteractions(bookingRequests);
    }

    @Test void invalidRequestAndMissingIdempotencyKeyReturn400() throws Exception {
        mvc.perform(post(URL).header(HttpHeaders.AUTHORIZATION, "Bearer valid-token")
                        .contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isBadRequest());
        mvc.perform(post(URL).header(HttpHeaders.AUTHORIZATION, "Bearer valid-token")
                        .header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"professionalServiceId\":\"" + OFFERING_ID + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.startsAt").exists())
                .andExpect(jsonPath("$.errors.paymentMethod").exists());
        verifyNoInteractions(bookingRequests);
    }

    @Test void occupiedSlotReturnsConflictWithoutExposingInternalDetails() throws Exception {
        when(bookingRequests.request(any())).thenThrow(
                new ConflictException("SLOT_UNAVAILABLE", "El profesional no está disponible"));
        mvc.perform(validPost())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_UNAVAILABLE"));
    }

    @Test void internalFailureReturnsGenericProblemWithoutSensitiveDetails() throws Exception {
        when(bookingRequests.request(any())).thenThrow(
                new IllegalStateException("internal database details"));
        mvc.perform(validPost())
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("Ocurrió un error inesperado"))
                .andExpect(jsonPath("$.code").doesNotExist());
    }
    @Test void corsPreflightAllowsIdempotencyKey() throws Exception {
        mvc.perform(options(URL)
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                                "authorization,content-type,idempotency-key"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                        "authorization, content-type, idempotency-key"));
    }

    @Test void rescheduleWithoutNewStartIsRejectedBeforeReachingTheService() throws Exception {
        mvc.perform(post(URL + "/" + UUID.randomUUID() + "/reschedule")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer valid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedStartsAt\":\"2035-06-08T10:00:00\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(clientReschedules);
    }

    @Test void rescheduleOptionsRequireAnIsoDate() throws Exception {
        mvc.perform(get(URL + "/" + UUID.randomUUID() + "/reschedule-options").param("date", "08/06/2035")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(clientReschedules);
    }
}
