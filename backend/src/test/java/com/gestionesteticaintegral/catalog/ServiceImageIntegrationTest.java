package com.gestionesteticaintegral.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.repository.ServiceImageRepository;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.repository.UserRepository;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class ServiceImageIntegrationTest {
    private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 1, 2, 3 };
    private static final byte[] JPEG = { (byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0, 1, 2 };

    @TempDir static Path storage;

    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry registry) {
        registry.add("app.integrations.service-images-storage-path", storage::toString);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired TreatmentServiceRepository services;
    @Autowired ServiceImageRepository images;
    @Autowired JwtService jwt;
    @Autowired EntityManager entities;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;

    private String token;
    private TreatmentService service;
    private String url;

    @BeforeEach
    void setup() {
        var admin = users.saveAndFlush(User.createAdministrativeUser("admin-fotos@example.test", null, Role.ADMIN));
        token = jwt.generateToken(admin);
        service = new TreatmentService("Facial con fotos", 60, new BigDecimal("1000"), BigDecimal.ZERO);
        service.publish();
        services.saveAndFlush(service);
        url = "/api/v1/admin/services/" + service.getId() + "/images";
    }

    private String upload(byte[] content) throws Exception {
        var result = mvc.perform(multipart(url).file(new MockMultipartFile("file", "foto de la clienta.png",
                        "image/png", content)).header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void uploadsAndServesThePhotoWithAGeneratedFileName() throws Exception {
        String id = upload(PNG);
        entities.flush();
        entities.clear();

        var saved = images.findById(UUID.fromString(id)).orElseThrow();
        assertThat(saved.getFileName()).isEqualTo(id + ".png").doesNotContain("clienta");
        assertThat(Files.readAllBytes(storage.resolve(saved.getFileName()))).isEqualTo(PNG);

        // El catálogo público trae la portada y la foto se sirve sin iniciar sesión.
        String photoUrl = "/api/v1/catalog/public/services/" + service.getId() + "/images/" + id;
        mvc.perform(get("/api/v1/catalog/public/services/" + service.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("images[0].url").value(photoUrl))
                .andExpect(jsonPath("images[0].position").value(0));
        mvc.perform(get("/api/v1/catalog/public/services"))
                .andExpect(jsonPath("[?(@.name == 'Facial con fotos')].images[0].id").value(id));
        mvc.perform(get(photoUrl))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("immutable")))
                .andExpect(content().bytes(PNG));
    }

    @Test
    void detectsTheTypeByContentAndRejectsOtherFiles() throws Exception {
        mvc.perform(multipart(url).file(new MockMultipartFile("file", "virus.png", "image/png",
                        "<script>".getBytes())).header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("code").value("INVALID_SERVICE_IMAGE"));
        byte[] tooLarge = Arrays.copyOf(JPEG, 5 * 1024 * 1024 + 1);
        mvc.perform(multipart(url).file(new MockMultipartFile("file", "grande.jpg", "image/jpeg", tooLarge))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("code").value("SERVICE_IMAGE_TOO_LARGE"));
        assertThat(images.countByServiceId(service.getId())).isZero();
    }

    @Test
    void allowsUpToFivePhotos() throws Exception {
        for (int i = 0; i < 5; i++) upload(JPEG);
        mvc.perform(multipart(url).file(new MockMultipartFile("file", "otra.jpg", "image/jpeg", JPEG))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("code").value("SERVICE_IMAGE_LIMIT"));
    }

    @Test
    void reordersAndDeletesWithoutLeavingGaps() throws Exception {
        String first = upload(PNG);
        String second = upload(JPEG);
        String third = upload(JPEG);

        mvc.perform(put(url + "/order").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageIds\":[\"" + third + "\",\"" + first + "\",\"" + second + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("[0].id").value(third))
                .andExpect(jsonPath("[0].position").value(0));
        // Si falta una foto en la lista, se pide recargar en lugar de adivinar el orden.
        mvc.perform(put(url + "/order").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageIds\":[\"" + first + "\"]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("code").value("SERVICE_IMAGES_CHANGED"));

        mvc.perform(delete(url + "/" + third).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        entities.flush();
        entities.clear();
        mvc.perform(get("/api/v1/admin/services/" + service.getId()).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("images.length()").value(2))
                .andExpect(jsonPath("images[0].id").value(first))
                .andExpect(jsonPath("images[1].id").value(second))
                .andExpect(jsonPath("images[1].position").value(1));
    }

    @Test
    void onlyStaffWhoManageServicesCanChangePhotos() throws Exception {
        var customer = users.saveAndFlush(User.registerCustomer("clienta-fotos@example.test", null));
        mvc.perform(multipart(url).file(new MockMultipartFile("file", "a.png", "image/png", PNG))
                        .header("Authorization", "Bearer " + jwt.generateToken(customer)))
                .andExpect(status().isForbidden());
        mvc.perform(multipart(url).file(new MockMultipartFile("file", "a.png", "image/png", PNG)))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/catalog/public/services/" + service.getId() + "/images/" + UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }
}
