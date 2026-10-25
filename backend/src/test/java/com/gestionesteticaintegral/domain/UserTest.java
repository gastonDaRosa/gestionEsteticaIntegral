package com.gestionesteticaintegral.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class UserTest {

    @Test
    void publicRegistrationIsAlwaysCustomerAndCanUseOnlyPhone() {
        User user = User.registerCustomer(null, "+59899123456");

        assertEquals(Role.CUSTOMER, user.getRole());
        assertEquals(UserStatus.ACTIVE, user.getStatus());
        assertNull(user.getEmailAccess());
        assertEquals("+59899123456", user.getPhone());
    }

    @Test
    void administrativeCreationAcceptsOnlyStaffRoles() {
        assertEquals(Role.ADMIN,
                User.createAdministrativeUser("admin@example.com", null, Role.ADMIN).getRole());
        assertEquals(Role.COLLABORATOR,
                User.createAdministrativeUser(null, "+59899234567", Role.COLLABORATOR).getRole());
        assertThrows(IllegalArgumentException.class,
                () -> User.createAdministrativeUser("client@example.com", null, Role.CUSTOMER));
        assertThrows(IllegalArgumentException.class,
                () -> User.createAdministrativeUser("client@example.com", null, null));
    }

    @Test
    void accountAlwaysNeedsEmailOrPhone() {
        assertThrows(IllegalArgumentException.class, () -> User.registerCustomer(null, " "));
        User user = User.registerCustomer(" CLIENT@EXAMPLE.COM ", null);
        assertEquals("client@example.com", user.getEmailAccess());
        assertThrows(IllegalArgumentException.class, () -> user.updateContact(" ", null));
        assertEquals("client@example.com", user.getEmailAccess());
    }

    @Test
    void roleChangeKeepsContactAndRejectsNull() {
        User user = User.registerCustomer(null, "+59899123456");
        user.changeRole(Role.COLLABORATOR);
        assertEquals(Role.COLLABORATOR, user.getRole());
        assertEquals("+59899123456", user.getPhone());
        assertThrows(NullPointerException.class, () -> user.changeRole(null));
        assertEquals(Role.COLLABORATOR, user.getRole());
    }
}

