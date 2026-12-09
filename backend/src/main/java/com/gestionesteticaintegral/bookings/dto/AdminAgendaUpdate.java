package com.gestionesteticaintegral.bookings.dto;

import com.gestionesteticaintegral.domain.AgendaDefinition;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;

public record AdminAgendaUpdate(@NotNull @Min(-1) Long version, @NotNull @Valid AgendaDefinition definition) { }
