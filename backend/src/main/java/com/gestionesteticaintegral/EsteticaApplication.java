package com.gestionesteticaintegral;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Punto de entrada del Backend de Gestión Estética Integral.
 */
@SpringBootApplication
@EnableScheduling
public class EsteticaApplication {

    public static void main(String[] args) {
        SpringApplication.run(EsteticaApplication.class, args);
    }
}
