package com.gestionesteticaintegral.catalog.dto;

import java.math.BigDecimal;
import jakarta.validation.constraints.*;
import com.gestionesteticaintegral.catalog.validation.ValidServiceAmounts;

// Valida el contrato HTTP antes de ejecutar operaciones del dominio.
@ValidServiceAmounts
public record ServiceRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 150, message = "El nombre admite hasta 150 caracteres") String name,
        @NotNull(message = "La duración es obligatoria")
        @Positive(message = "La duración debe ser mayor que cero") Integer durationMinutes,
        @NotNull(message = "El precio es obligatorio")
        @DecimalMin(value = "0.00", message = "El precio no puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "El precio admite 10 enteros y 2 decimales") BigDecimal currentPrice,
        @NotNull(message = "La seña es obligatoria")
        @DecimalMin(value = "0.00", message = "La seña no puede ser negativa")
        @Digits(integer = 10, fraction = 2, message = "La seña admite 10 enteros y 2 decimales") BigDecimal currentDeposit,
        @Size(max = 4000) String description,
        @Size(max = 4000) String conditions,
        @Min(0) @Max(1440) Integer waitingMinutes,
        // Jornada Especial. Al editar, null conserva el valor actual.
        Boolean specialDay) {
}
