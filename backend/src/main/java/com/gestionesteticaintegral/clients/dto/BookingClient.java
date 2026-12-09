package com.gestionesteticaintegral.clients.dto;

import java.util.UUID;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BookingClient(UUID id, String name, String phone, String email) {
    public record NewClient(@NotBlank @Size(max = 100) String firstName, @Size(max = 100) String lastName,
            @Size(max = 32) String phone, @Email @Size(max = 254) String email,
            @Size(max = 20) String identityDocument) { }
}
