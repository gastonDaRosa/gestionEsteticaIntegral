package com.gestionesteticaintegral.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    // Handle UnauthorizedException and return a 401 Unauthorized response
    @ExceptionHandler(UnauthorizedException.class)
    public ProblemDetail handleUnauthorized(UnauthorizedException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exception.getMessage());
    }

    // Handle BusinessRuleException and return a 422 Unprocessable Entity response
    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail handleBusinessRule(BusinessRuleException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY,
                exception.getMessage());
        problemDetail.setProperty("code", exception.getCode());
        return problemDetail;
    }

    // 500: cualquier error no previsto. Se registra completo en el log y al cliente
    // no se le muestra el detalle
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exception) {
        log.error("Error no controlado", exception);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrió un error inesperado");
    }

    // // 400: falló @Valid en un DTO. Devuelve qué campo falló y por qué
    // @Override
    // protected ResponseEntity<Object> handleMethodArgumentNotValid(
    // MethodArgumentNotValidException exception, HttpHeaders headers,
    // HttpStatusCode status, WebRequest request) {
    // Map<String, String> fieldErrors = new LinkedHashMap<>();
    // exception.getBindingResult().getFieldErrors()
    // .forEach(error -> fieldErrors.putIfAbsent(error.getField(),
    // error.getDefaultMessage()));

    // ProblemDetail problem =
    // ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Hay datos
    // inválidos");
    // problem.setProperty("errors", fieldErrors);
    // return ResponseEntity.badRequest().body(problem);
    // }

    // 404: el recurso pedido no existe (reserva, cuponera, cliente)
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    // 409: el estado cambió mientras tanto (horario ya tomado, pago ya procesado)
    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }
}
