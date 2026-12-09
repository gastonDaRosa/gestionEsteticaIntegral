package com.gestionesteticaintegral.payments.dto;

import java.util.UUID;
import com.gestionesteticaintegral.domain.BookingStatus;

public record TransferProofReceipt(UUID proofId, BookingStatus bookingStatus) { }
