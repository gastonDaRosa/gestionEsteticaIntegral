package com.gestionesteticaintegral.payments.dto;

import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Contenido de un comprobante con el tipo detectado por su firma. */
public record TransferProofFile(UUID proofId, byte[] content) {

    public MediaType mediaType() {
        if (content.length >= 4 && content[0] == '%') return MediaType.APPLICATION_PDF;
        if (content.length >= 8 && (content[0] & 0xff) == 0x89) return MediaType.IMAGE_PNG;
        if (content.length >= 12 && content[0] == 'R') return MediaType.parseMediaType("image/webp");
        return MediaType.IMAGE_JPEG;
    }

    /** Nombre sugerido: comprobante-&lt;proofId&gt;.&lt;extensión&gt;, sin datos de la ruta interna. */
    public String fileName() {
        var type = mediaType();
        String extension = MediaType.APPLICATION_PDF.equals(type) ? ".pdf"
                : MediaType.IMAGE_PNG.equals(type) ? ".png"
                : "webp".equals(type.getSubtype()) ? ".webp" : ".jpg";
        return "comprobante-" + proofId + extension;
    }

    /** Respuesta para mostrar el archivo en el navegador o descargarlo. */
    public ResponseEntity<byte[]> toResponse() {
        return ResponseEntity.ok().contentType(mediaType())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(fileName()).build().toString())
                .body(content);
    }
}
