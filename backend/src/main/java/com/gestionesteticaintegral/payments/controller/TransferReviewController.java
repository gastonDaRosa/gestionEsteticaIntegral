package com.gestionesteticaintegral.payments.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.payments.dto.TransferReviewPending;
import com.gestionesteticaintegral.payments.dto.TransferReviewRejection;
import com.gestionesteticaintegral.payments.service.TransferReviewService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/admin/transfers")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class TransferReviewController {
    private final TransferReviewService reviews;

    @GetMapping("/pending")
    public List<TransferReviewPending> pending() { return reviews.pending(); }

    @GetMapping("/{proofId}/file")
    public ResponseEntity<byte[]> file(@PathVariable UUID proofId) {
        byte[] content = reviews.content(proofId);
        String mime = content.length >= 4 && content[0] == '%'
                ? "application/pdf" : content.length >= 8 && (content[0] & 0xff) == 0x89
                ? "image/png" : content.length >= 12 && content[0] == 'R'
                ? "image/webp" : "image/jpeg";
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(mime))
                .header("Content-Disposition", "inline; filename=\"comprobante\"").body(content);
    }

    @PostMapping("/{proofId}/approve")
    public ResponseEntity<Void> approve(@AuthenticationPrincipal UUID userId, @PathVariable UUID proofId) {
        reviews.approve(userId, proofId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{proofId}/reject")
    public ResponseEntity<Void> reject(@PathVariable UUID proofId, @RequestBody TransferReviewRejection request) {
        reviews.reject(proofId, request.reason());
        return ResponseEntity.noContent().build();
    }
}
