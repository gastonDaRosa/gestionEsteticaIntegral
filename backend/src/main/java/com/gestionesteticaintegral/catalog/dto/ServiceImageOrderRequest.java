package com.gestionesteticaintegral.catalog.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Todas las fotos del servicio, en el orden nuevo. La primera pasa a ser la portada. */
public record ServiceImageOrderRequest(@NotNull @Size(min = 1, max = 5) List<@NotNull UUID> imageIds) { }
