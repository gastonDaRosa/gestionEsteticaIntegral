package com.gestionesteticaintegral.booking;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/bookings")
@RequiredArgsConstructor
public class BookingController {
    private final BookingRequestService bookingRequests;
    private final BookingPreviewService previews;
    private final BookingQueryService queries;
    private final TransferProofService transferProofs;
    private final ClientRepository clients;

    public record Request(
            @NotNull UUID professionalServiceId,
            @NotNull LocalDateTime startsAt,
            @NotNull PaymentMethod paymentMethod) { }

    @GetMapping("/preview")
    public BookingPreviewService.Preview preview(
            @RequestParam UUID professionalServiceId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startsAt) {
        return previews.preview(professionalServiceId, startsAt);
    }

    @GetMapping("/mine")
    public List<BookingQueryService.Details> mine(@AuthenticationPrincipal UUID userId) {
        return queries.mine(userId);
    }

    @GetMapping("/{bookingId}")
    public BookingQueryService.Details mineById(
            @AuthenticationPrincipal UUID userId, @PathVariable UUID bookingId) {
        return queries.mineById(userId, bookingId);
    }

    @PostMapping(value = "/{bookingId}/transfer-proof", consumes = "multipart/form-data")
    public TransferProofService.Receipt uploadTransferProof(
            @AuthenticationPrincipal UUID userId, @PathVariable UUID bookingId,
            @RequestPart("file") MultipartFile file) {
        return transferProofs.upload(userId, bookingId, file);
    }

    @PostMapping
    public ResponseEntity<BookingRequestService.Result> request(
            @AuthenticationPrincipal UUID userId,
            @RequestHeader("Idempotency-Key") UUID requestKey,
            @Valid @RequestBody Request request) {
        var client = clients.findByUserId(userId)
                .orElseThrow(() -> new BusinessRuleException("CLIENT_PROFILE_REQUIRED",
                        "La cuenta no tiene una ficha de cliente para solicitar reservas"));
        var result = bookingRequests.request(new BookingRequestService.Command(
                client.getId(), request.professionalServiceId(), request.startsAt(),
                request.paymentMethod(), requestKey));
        return ResponseEntity.created(URI.create("/api/v1/bookings/" + result.bookingId()))
                .body(result);
    }
}
