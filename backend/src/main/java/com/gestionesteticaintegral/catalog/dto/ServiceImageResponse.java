package com.gestionesteticaintegral.catalog.dto;

import java.util.UUID;

import com.gestionesteticaintegral.domain.ServiceImage;

/** La URL es pública para poder usarla directamente en un img. */
public record ServiceImageResponse(UUID id, String url, int position) {
    public static ServiceImageResponse from(ServiceImage image) {
        return new ServiceImageResponse(image.getId(),
                "/api/v1/catalog/public/services/" + image.getService().getId() + "/images/" + image.getId(),
                image.getPosition());
    }
}
