package com.gestionesteticaintegral.shared.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import lombok.extern.slf4j.Slf4j;
import com.gestionesteticaintegral.payments.service.MercadoPagoCommunicationException;
import com.gestionesteticaintegral.payments.service.TransferProofFileMissingException;

/**
 * Traduce las excepciones de la aplicación a respuestas HTTP con formato
 * ProblemDetail (RFC 9457).
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(org.springframework.orm.ObjectOptimisticLockingFailureException.class)
    public ProblemDetail handleConcurrentUpdate(Exception exception) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "La configuración cambió. Recargá los datos antes de guardar");
        problem.setProperty("code", "PAYMENT_CONDITIONS_CHANGED");
        return problem;
    }

    // 401: no se pudo identificar a la persona (token inválido, credenciales
    // incorrectas)
    @ExceptionHandler(UnauthorizedException.class)
    public ProblemDetail handleUnauthorized(UnauthorizedException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exception.getMessage());
    }

    // 401 del login: mismo mensaje para no revelar si la cuenta existe o está
    // deshabilitada
    @ExceptionHandler({ BadCredentialsException.class, DisabledException.class })
    public ProblemDetail handleBadCredentials(AuthenticationException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Email o contraseña incorrectos");
    }

    // 401 de Spring Security lanzado dentro de un controller
    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthentication(AuthenticationException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Debe iniciar sesión");
    }

    // 403: está identificado, pero su rol no le permite la operación
    // (@PreAuthorize)
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "No tiene permisos para realizar esta operación");
    }

    // 404: el recurso pedido no existe (reserva, cuponera, cliente)
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    // 404 con código propio: el comprobante existe, pero falta su archivo en el almacenamiento.
    // Se registra como error porque indica una pérdida de datos, no un identificador equivocado.
    @ExceptionHandler(TransferProofFileMissingException.class)
    public ProblemDetail handleProofFileMissing(TransferProofFileMissingException exception) {
        log.error("Falta el archivo del comprobante {}", exception.getProofId(), exception);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
        problem.setProperty("code", "PROOF_FILE_MISSING");
        return problem;
    }

    // 409: el estado cambió mientras tanto (horario ya tomado, pago ya procesado)
    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
        problem.setProperty("code", exception.getCode());
        return problem;
    }

    // 422: los datos son válidos, pero no se cumple una regla del negocio
    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail handleBusinessRule(BusinessRuleException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY,
                exception.getMessage());
        problem.setProperty("code", exception.getCode());
        return problem;
    }

    @ExceptionHandler(MercadoPagoCommunicationException.class)
    public ProblemDetail handleMercadoPagoUnavailable(MercadoPagoCommunicationException exception) {
        log.warn("No se pudo completar la comunicación con Mercado Pago", exception);
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "Mercado Pago no está disponible en este momento. Intentá nuevamente.");
    }

    // 500: cualquier error no previsto. Se registra completo en el log y al cliente
    // no se le muestra el detalle
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exception) {
        log.error("Error no controlado", exception);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrió un error inesperado");
    }

    // 400: falló @Valid en un DTO. Devuelve qué campo falló y por qué
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(error -> fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage()));

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Hay datos inválidos");
        problem.setProperty("errors", fieldErrors);
        return ResponseEntity.badRequest().body(problem);
    }

    // 413: el archivo supera spring.servlet.multipart antes de llegar al controller
    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException exception, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE,
                "El archivo pesa más de 10 MB. Probá con una foto más liviana o un PDF más chico.");
        problem.setProperty("code", "FILE_TOO_LARGE");
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).headers(headers).body(problem);
    }
}
