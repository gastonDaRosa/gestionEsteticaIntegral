package com.gestionesteticaintegral.payments.dto;

import java.util.List;

import org.springframework.data.domain.Page;

/** Página del historial de comprobantes; page empieza en 0. */
public record TransferProofPage(List<TransferProofRecord> items, int page, int size, long totalItems,
        int totalPages) {

    public static TransferProofPage from(Page<TransferProofRecord> result) {
        return new TransferProofPage(result.getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }
}
