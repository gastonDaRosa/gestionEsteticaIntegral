package com.gestionesteticaintegral.clients.service;

import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

/**
 * Cédula de identidad uruguaya opcional del cliente. Se aceptan puntos, guion y espacios al escribirla
 * ("1.234.567-8") y se guarda solo con sus 7 u 8 números. No se valida el dígito verificador ni la unicidad.
 */
public final class IdentityDocuments {
    private IdentityDocuments() { }

    /** Devuelve los números de la cédula, o null si no se ingresó. */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String text = raw.strip();
        String digits = text.replaceAll("[.\\-\\s]", "");
        if (!text.matches("[0-9.\\-\\s]+") || !digits.matches("[0-9]{7,8}"))
            throw new BusinessRuleException("INVALID_IDENTITY_DOCUMENT",
                    "Ingresá la cédula con 7 u 8 números, por ejemplo 1.234.567-8");
        return digits;
    }
}
