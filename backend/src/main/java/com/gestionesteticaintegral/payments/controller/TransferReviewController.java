package com.gestionesteticaintegral.payments.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.payments.dto.LateTransferApproval;
import com.gestionesteticaintegral.payments.dto.TransferProofPage;
import com.gestionesteticaintegral.payments.dto.TransferReviewPending;
import com.gestionesteticaintegral.payments.dto.TransferReviewRejection;
import com.gestionesteticaintegral.payments.service.LateTransferReviewService;
import com.gestionesteticaintegral.payments.service.TransferProofAccessService;
import com.gestionesteticaintegral.payments.service.TransferProofHistoryService;
import com.gestionesteticaintegral.payments.service.TransferReviewService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/admin/transfers")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class TransferReviewController {
    private final TransferReviewService reviews;
    private final TransferProofAccessService access;
    private final TransferProofHistoryService history;
    private final LateTransferReviewService lateReviews;

    @GetMapping("/pending")
    public List<TransferReviewPending> pending() { return reviews.pending(); }

    /** Historial de comprobantes paginado en el servidor, con filtros opcionales por estado de revisión y de reserva. */
    @GetMapping
    public TransferProofPage history(@RequestParam(required = false) PaymentProofStatus reviewStatus,
            @RequestParam(required = false) BookingStatus bookingStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + TransferProofHistoryService.DEFAULT_SIZE) int size) {
        return history.list(reviewStatus, bookingStatus, page, size);
    }

    @GetMapping("/{proofId}/file")
    public ResponseEntity<byte[]> file(@PathVariable UUID proofId) {
        return access.file(proofId).toResponse();
    }

    @PostMapping("/{proofId}/approve")
    public ResponseEntity<Void> approve(@AuthenticationPrincipal UUID userId, @PathVariable UUID proofId) {
        reviews.approve(userId, proofId);
        return ResponseEntity.noContent().build();
    }

    /** Revisión tardía: confirma una transferencia de una reserva vencida si el turno sigue disponible. */
    @PostMapping("/{proofId}/late-approval")
    public LateTransferApproval approveLate(@AuthenticationPrincipal UUID userId, @PathVariable UUID proofId) {
        return lateReviews.approve(userId, proofId);
    }

    @PostMapping("/{proofId}/reject")
    public ResponseEntity<Void> reject(@AuthenticationPrincipal UUID userId, @PathVariable UUID proofId,
            @RequestBody TransferReviewRejection request) {
        reviews.reject(userId, proofId, request.reason());
        return ResponseEntity.noContent().build();
    }
}
