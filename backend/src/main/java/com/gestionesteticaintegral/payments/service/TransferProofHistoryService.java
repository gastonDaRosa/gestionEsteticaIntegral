package com.gestionesteticaintegral.payments.service;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.payments.dto.TransferProofPage;
import com.gestionesteticaintegral.payments.dto.TransferProofRecord;
import com.gestionesteticaintegral.repository.PaymentProofRepository;

import lombok.RequiredArgsConstructor;

/**
 * Historial administrativo de comprobantes (solo ADMIN, lo restringe el controlador). Tiene su propia
 * consulta paginada: no reemplaza la búsqueda de comprobantes del historial de Agenda.
 */
@Service
@RequiredArgsConstructor
public class TransferProofHistoryService {
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;

    private final PaymentProofRepository proofs;
    private final Clock agendaClock;

    @Transactional(readOnly = true)
    public TransferProofPage list(PaymentProofStatus reviewStatus, BookingStatus bookingStatus, int page, int size) {
        var now = LocalDateTime.now(agendaClock);
        var request = PageRequest.of(Math.max(0, page), Math.clamp(size, 1, MAX_SIZE));
        return TransferProofPage.from(proofs.findForAdministration(reviewStatus, bookingStatus, request)
                .map(proof -> TransferProofRecord.from(proof, now)));
    }
}
