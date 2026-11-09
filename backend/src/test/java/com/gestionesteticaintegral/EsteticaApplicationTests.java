package com.gestionesteticaintegral;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class EsteticaApplicationTests {

    @Test
    void contextLoads() {
        // Verifica que el contexto de Spring Boot cargue correctamente
    }
}
