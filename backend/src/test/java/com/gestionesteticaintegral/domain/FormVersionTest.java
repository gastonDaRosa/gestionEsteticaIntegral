package com.gestionesteticaintegral.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class FormVersionTest {

    @Test
    void publishedVersionKeepsItsPublicationDateAndCannotBePublishedAgain() {
        FormTemplate template = new FormTemplate("intake", "Ficha inicial", null);
        FormVersion version = new FormVersion(template, 1);
        FormSection section = new FormSection(version, "Datos generales", 1, FormScope.CLIENT);
        new FormField(section, "allergies", "Alergias", FormFieldType.TEXT,
                true, 1, null, null, null);
        Instant publishedAt = Instant.parse("2030-01-01T12:00:00Z");

        assertEquals("INTAKE", template.getCode());
        assertTrue(version.isEditable());
        version.publish(publishedAt);

        assertEquals(FormVersionStatus.PUBLISHED, version.getStatus());
        assertEquals(publishedAt, version.getPublishedAt());
        assertFalse(version.isEditable());
        assertThrows(IllegalStateException.class, () -> version.publish(publishedAt.plusSeconds(1)));

        version.retire();
        assertEquals(FormVersionStatus.RETIRED, version.getStatus());
        assertEquals(publishedAt, version.getPublishedAt());
        assertThrows(IllegalStateException.class, version::retire);
    }

    @Test
    void inactiveTemplateCannotPublishAndVersionNumberMustBePositive() {
        FormTemplate template = new FormTemplate("intake", "Ficha inicial", null);
        assertThrows(IllegalArgumentException.class, () -> new FormVersion(template, 0));
        assertThrows(IllegalArgumentException.class, () -> new FormTemplate(" ", "Ficha", null));

        FormVersion version = new FormVersion(template, 1);
        template.deactivate();
        assertThrows(IllegalStateException.class, () -> version.publish(Instant.now()));
        assertEquals(FormVersionStatus.DRAFT, version.getStatus());
    }
}
