package com.gestionesteticaintegral.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class NotificationDomainTest {

    @Test
    void notificationHasOneRecipientAndReadStartsFalse() {
        User clientUser = User.registerCustomer(null, "+59899123456");
        Client client = new Client(clientUser, "Ana", "Pérez", RegistrationSource.WEB);
        User administrator = User.createAdministrativeUser(null, "+59899123457", Role.ADMIN);
        Instant now = Instant.parse("2030-01-01T12:00:00Z");

        Notification toClient = Notification.forClient(client, "BOOKING_CONFIRMED",
                "+59899123456", null, now);
        Notification toAdministrator = Notification.forUser(administrator,
                "TRANSFER_PENDING", "+59899123457", null, now);

        assertSame(client, toClient.getClient());
        assertNull(toClient.getUser());
        assertSame(administrator, toAdministrator.getUser());
        assertNull(toAdministrator.getClient());
        assertFalse(toClient.isRead());
        toClient.markRead();
        assertTrue(toClient.isRead());
        assertThrows(NullPointerException.class,
                () -> Notification.forClient(null, "BOOKING_CONFIRMED",
                        "+59899123456", null, now));
    }

    @Test
    void reminderCannotBeRescheduledAfterItIsRead() {
        User user = User.registerCustomer(null, "+59899123458");
        Client client = new Client(user, "Ana", "Pérez", RegistrationSource.WEB);
        Instant scheduled = Instant.parse("2030-01-01T12:00:00Z");
        Reminder reminder = new Reminder(client, scheduled);

        assertFalse(reminder.isRead());
        reminder.reschedule(scheduled.plusSeconds(3600));
        reminder.markRead();
        assertTrue(reminder.isRead());
        assertThrows(IllegalStateException.class,
                () -> reminder.reschedule(scheduled.plusSeconds(7200)));
    }
}
