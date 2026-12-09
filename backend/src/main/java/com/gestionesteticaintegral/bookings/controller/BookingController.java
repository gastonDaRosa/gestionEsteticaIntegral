package com.gestionesteticaintegral.bookings.controller;

import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.gestionesteticaintegral.bookings.dto.BookingCancellationResult;
import com.gestionesteticaintegral.bookings.dto.BookingPreviewResponse;
import com.gestionesteticaintegral.bookings.dto.BookingQueryDetails;
import com.gestionesteticaintegral.bookings.dto.BookingRequest;
import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.bookings.dto.BookingRequestResult;
import com.gestionesteticaintegral.bookings.dto.BookingReschedule;
import com.gestionesteticaintegral.bookings.dto.ClientRescheduleResult;
import com.gestionesteticaintegral.bookings.service.BookingCancellationService;
import com.gestionesteticaintegral.bookings.service.BookingPreviewService;
import com.gestionesteticaintegral.bookings.service.BookingQueryService;
import com.gestionesteticaintegral.bookings.service.BookingRequestService;
import com.gestionesteticaintegral.bookings.service.ClientRescheduleService;
import com.gestionesteticaintegral.clients.service.ClientProfileService;
import com.gestionesteticaintegral.payments.dto.TransferProofReceipt;
import com.gestionesteticaintegral.payments.service.TransferProofService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/bookings")
@RequiredArgsConstructor
public class BookingController {
    private final BookingRequestService bookingRequests;
    private final BookingPreviewService previews;
    private final BookingQueryService queries;
    private final TransferProofService transferProofs;
    private final ClientProfileService clientProfiles;
    private final BookingCancellationService cancellations;
    private final ClientRescheduleService clientReschedules;

    @GetMapping("/preview")
    public BookingPreviewResponse preview(
            @RequestParam UUID professionalServiceId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startsAt) {
        return previews.preview(professionalServiceId, startsAt);
    }

    @GetMapping("/mine")
    public List<BookingQueryDetails> mine(@AuthenticationPrincipal UUID userId) {
        return queries.mine(userId);
    }

    @GetMapping("/{bookingId}")
    public BookingQueryDetails mineById(
            @AuthenticationPrincipal UUID userId, @PathVariable UUID bookingId) {
        return queries.mineById(userId, bookingId);
    }

    @PostMapping(value = "/{bookingId}/transfer-proof", consumes = "multipart/form-data")
    public TransferProofReceipt uploadTransferProof(
            @AuthenticationPrincipal UUID userId, @PathVariable UUID bookingId,
            @RequestPart("file") MultipartFile file) {
        return transferProofs.upload(userId, bookingId, file);
    }

    @PostMapping
    public ResponseEntity<BookingRequestResult> request(
            @AuthenticationPrincipal UUID userId,
            @RequestHeader("Idempotency-Key") UUID requestKey,
            @Valid @RequestBody BookingRequest request) {
        var clientId = clientProfiles.requireClientId(userId);
        var result = bookingRequests.request(new BookingRequestCommand(
                clientId, request.professionalServiceId(), request.startsAt(),
                request.paymentMethod(), requestKey, request.paymentChoice(), request.conditionsVersion(),
                request.settingsVersion(), request.bankAccountId()));
        return ResponseEntity.created(URI.create("/api/v1/bookings/" + result.bookingId()))
                .body(result);
    }

    @PostMapping("/{bookingId}/cancellation")
    public BookingCancellationResult cancel(@AuthenticationPrincipal UUID userId, @PathVariable UUID bookingId) {
        return cancellations.cancelOwn(userId, bookingId);
    }

    @GetMapping("/{bookingId}/reschedule-options")
    public List<LocalDateTime> rescheduleOptions( @AuthenticationPrincipal UUID userId, @PathVariable UUID bookingId,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return clientReschedules.options(userId, bookingId, date);
    }

    @PostMapping("/{bookingId}/reschedule")
    public ClientRescheduleResult rescheduleMine( @AuthenticationPrincipal UUID userId,
        @PathVariable UUID bookingId, @Valid @RequestBody BookingReschedule.Request request) {
        return clientReschedules.rescheduleOwn(userId, bookingId, request);
    }
}
