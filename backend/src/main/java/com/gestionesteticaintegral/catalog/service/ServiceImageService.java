package com.gestionesteticaintegral.catalog.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import com.gestionesteticaintegral.catalog.dto.ServiceImageResponse;
import com.gestionesteticaintegral.domain.ServiceImage;
import com.gestionesteticaintegral.repository.ServiceImageRepository;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/**
 * Fotos de los servicios. El archivo va a disco con un nombre generado (nunca el original)
 * y el tipo se detecta por su contenido, no por lo que declara el navegador.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceImageService {
    static final long MAX_BYTES = 5L * 1024 * 1024;

    private final ServiceImageRepository images;
    private final TreatmentServiceRepository services;
    private final Clock agendaClock;

    @Value("${app.integrations.service-images-storage-path:./uploads/service-images}")
    private String storageDirectory;

    public record StoredImage(Path path, String contentType, long sizeBytes) { }

    public List<ServiceImageResponse> list(UUID serviceId) {
        return images.findByServiceIdOrderByPositionAsc(serviceId).stream().map(ServiceImageResponse::from).toList();
    }

    /** Fotos de varios servicios con una sola consulta, para los listados. */
    public Map<UUID, List<ServiceImageResponse>> forServices(Collection<UUID> serviceIds) {
        Map<UUID, List<ServiceImageResponse>> result = new LinkedHashMap<>();
        if (serviceIds.isEmpty()) return result;
        for (var image : images.findForServices(serviceIds))
            result.computeIfAbsent(image.getService().getId(), id -> new ArrayList<>())
                    .add(ServiceImageResponse.from(image));
        return result;
    }

    @Transactional
    public ServiceImageResponse upload(UUID serviceId, MultipartFile file) {
        // El bloqueo evita que dos subidas simultáneas pasen el límite de 5.
        var service = services.findWithLockById(serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Servicio no encontrado"));
        long count = images.countByServiceId(serviceId);
        if (count >= ServiceImage.MAX_PER_SERVICE)
            throw new ConflictException("SERVICE_IMAGE_LIMIT", "El servicio ya tiene 5 fotos. Quitá una para agregar otra");
        byte[] content = read(file);
        String contentType = detectContentType(content);
        if (contentType == null)
            throw new BusinessRuleException("INVALID_SERVICE_IMAGE", "La foto debe ser JPG, PNG o WebP");

        UUID id = UUID.randomUUID();
        String fileName = id + extension(contentType);
        Path target = file(fileName);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content, StandardOpenOption.CREATE_NEW);
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo guardar la foto", exception);
        }
        afterRollback(() -> deleteQuietly(target));
        var image = images.saveAndFlush(new ServiceImage(id, service, fileName, contentType,
                content.length, (int) count, LocalDateTime.now(agendaClock)));
        return ServiceImageResponse.from(image);
    }

    @Transactional
    public void delete(UUID serviceId, UUID imageId) {
        services.findWithLockById(serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Servicio no encontrado"));
        var image = images.findByIdAndServiceId(imageId, serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Foto no encontrada"));
        images.delete(image);
        images.flush();
        // Las que estaban después suben un lugar para que no queden huecos.
        var remaining = images.findByServiceIdOrderByPositionAsc(serviceId);
        for (int position = 0; position < remaining.size(); position++) remaining.get(position).moveTo(position);
        Path target = file(image.getFileName());
        afterCommit(() -> deleteQuietly(target));
    }

    @Transactional
    public List<ServiceImageResponse> reorder(UUID serviceId, List<UUID> imageIds) {
        services.findWithLockById(serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Servicio no encontrado"));
        var current = images.findByServiceIdOrderByPositionAsc(serviceId);
        var currentIds = current.stream().map(ServiceImage::getId).toList();
        if (imageIds.size() != currentIds.size() || !new HashSet<>(imageIds).equals(new HashSet<>(currentIds)))
            throw new ConflictException("SERVICE_IMAGES_CHANGED",
                    "Las fotos cambiaron mientras ordenabas. Recargá e intentá de nuevo");
        var byId = new LinkedHashMap<UUID, ServiceImage>();
        current.forEach(image -> byId.put(image.getId(), image));
        for (int position = 0; position < imageIds.size(); position++) byId.get(imageIds.get(position)).moveTo(position);
        images.flush();
        return imageIds.stream().map(byId::get).map(ServiceImageResponse::from).toList();
    }

    /** Para servir la foto. Las de servicios en borrador también, porque el panel las muestra. */
    public StoredImage load(UUID serviceId, UUID imageId) {
        var image = images.findByIdAndServiceId(imageId, serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Foto no encontrada"));
        Path path = file(image.getFileName());
        if (!Files.isRegularFile(path)) throw new ResourceNotFoundException("Foto no encontrada");
        return new StoredImage(path, image.getContentType(), image.getSizeBytes());
    }

    private Path file(String fileName) {
        Path directory = Path.of(storageDirectory).toAbsolutePath().normalize();
        Path path = directory.resolve(fileName).normalize();
        if (!path.startsWith(directory)) throw new IllegalStateException("Ruta de foto inválida");
        return path;
    }

    private static byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty())
            throw new BusinessRuleException("INVALID_SERVICE_IMAGE", "Elegí una foto");
        if (file.getSize() > MAX_BYTES)
            throw new BusinessRuleException("SERVICE_IMAGE_TOO_LARGE", "La foto puede pesar hasta 5 MB");
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo leer la foto", exception);
        }
    }

    static String detectContentType(byte[] bytes) {
        if (bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G')
            return "image/png";
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff)
            return "image/jpeg";
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P')
            return "image/webp";
        return null;
    }

    private static String extension(String contentType) {
        return switch (contentType) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> ".jpg";
        };
    }

    private static void afterRollback(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) action.run();
            }
        });
    }

    private static void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { action.run(); }
        });
    }

    private static void deleteQuietly(Path path) {
        try { Files.deleteIfExists(path); }
        catch (IOException ignored) { /* Un archivo huérfano no afecta al catálogo. */ }
    }
}
