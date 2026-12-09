package com.gestionesteticaintegral.shared.security;

import java.util.Optional;

/** Grupos de endpoints con límite propio. Una request consume solo del balde de su grupo. */
public enum RateLimitGroup {
    /** Login local y con Google: cada intento calcula BCrypt o valida un token de Google. */
    LOGIN,
    /** Registro, activación y reenvío de la verificación del correo: crean usuarios o disparan correos. */
    ACCOUNTS,
    /** Pedido y confirmación de recuperación de contraseña: disparan correos. */
    PASSWORD_RECOVERY,
    /** Resto de la API. */
    API;

    private static final String AUTH = "/api/v1/auth/";

    /**
     * Grupo de la request, o vacío si no se limita: rutas fuera de /api, preflight de CORS
     * y webhooks (Mercado Pago llama desde pocas IPs y valida su propia firma).
     */
    public static Optional<RateLimitGroup> of(String method, String path) {
        if (!path.startsWith("/api/") || "OPTIONS".equals(method) || path.startsWith("/api/v1/webhooks/")) {
            return Optional.empty();
        }
        if ("POST".equals(method)) {
            if (path.equals(AUTH + "login") || path.equals(AUTH + "google")) {
                return Optional.of(LOGIN);
            }
            if (path.equals(AUTH + "register") || path.equals(AUTH + "activate")
                    || path.equals("/api/v1/users/me/email-verification")) {
                return Optional.of(ACCOUNTS);
            }
            if (path.equals(AUTH + "password-recovery") || path.startsWith(AUTH + "password-recovery/")) {
                return Optional.of(PASSWORD_RECOVERY);
            }
        }
        return Optional.of(API);
    }
}
