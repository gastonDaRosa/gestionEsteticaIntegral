package com.gestionesteticaintegral.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class NewCustomerDataTest {

    @Test
    void normalizesEmailAndTrimsText() {
        NewCustomerData customer = new NewCustomerData(" Ana.Perez@Gmail.COM ", " +59899123456 ", " Ana ",
                " Pérez ", " 1.0 ");

        assertEquals("ana.perez@gmail.com", customer.email());
        assertEquals("+59899123456", customer.phone());
        assertEquals("Ana", customer.firstName());
        assertEquals("Pérez", customer.lastName());
        assertEquals("1.0", customer.privacyPolicyVersion());
    }

    @Test
    void keepsMissingValuesAsNull() {
        NewCustomerData customer = new NewCustomerData("ana@gmail.com", null, "Ana", null, "1.0");

        assertNull(customer.phone());
        assertNull(customer.lastName());
    }
}
