package com.gestionesteticaintegral.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.TextNode;

class FormDomainTest {

    @Test
    void publishingRequiresFieldsAndFreezesTheDefinition() {
        FormVersion version = new FormVersion(
                new FormTemplate("intake", "Ficha inicial", null), 1);
        Instant now = Instant.parse("2030-01-01T12:00:00Z");
        assertThrows(IllegalStateException.class, () -> version.publish(now));

        FormSection section = new FormSection(version, "Antecedentes", 1, FormScope.CLIENT);
        assertThrows(IllegalStateException.class, () -> version.publish(now));

        FormField field = new FormField(section, "age", "Edad", FormFieldType.NUMBER,
                true, 1, "años", null, null);
        version.publish(now);

        assertThrows(IllegalStateException.class,
                () -> section.updateDefinition("Otro título", 1, FormScope.CLIENT));
        assertThrows(IllegalStateException.class,
                () -> field.updateDefinition("Otra edad", FormFieldType.NUMBER,
                        true, 1, "años", null, null));
        assertThrows(IllegalStateException.class, () -> section.removeField(field));
    }

    @Test
    void submittedAnswersAreValidatedAndRemainAsDatedSnapshots() {
        User user = User.registerCustomer(null, "+59899123456");
        Client client = new Client(user, "Ana", "Pérez", RegistrationSource.WEB);
        FormVersion version = new FormVersion(
                new FormTemplate("clinical", "Ficha clínica", null), 1);
        FormSection section = new FormSection(version, "Datos", 1, FormScope.CLIENT);
        FormField age = new FormField(section, "age", "Edad", FormFieldType.NUMBER,
                true, 1, "años", null, null);
        Instant created = Instant.parse("2030-01-01T12:00:00Z");
        version.publish(created);

        FormSubmission first = new FormSubmission(client, version, null, user, created.plusSeconds(1));
        assertThrows(IllegalStateException.class, () -> first.submit(created.plusSeconds(2)));
        assertThrows(IllegalArgumentException.class,
                () -> first.answer(age, TextNode.valueOf("treinta"), created.plusSeconds(2)));
        first.answer(age, IntNode.valueOf(30), created.plusSeconds(2));
        first.submit(created.plusSeconds(3));
        assertThrows(IllegalStateException.class,
                () -> first.answer(age, IntNode.valueOf(31), created.plusSeconds(4)));

        FormSubmission second = new FormSubmission(client, version, null, user, created.plusSeconds(5));
        second.answer(age, IntNode.valueOf(31), created.plusSeconds(6));
        second.submit(created.plusSeconds(7));

        assertEquals(30, first.getAnswers().get(0).getValueJson().intValue());
        assertEquals(31, second.getAnswers().get(0).getValueJson().intValue());
    }

    @Test
    void answerCannotUseAFieldFromAnotherVersion() {
        User user = User.registerCustomer(null, "+59899123458");
        Client client = new Client(user, "Ana", "Pérez", RegistrationSource.WEB);
        FormTemplate template = new FormTemplate("history", "Historial", null);
        FormVersion firstVersion = new FormVersion(template, 1);
        FormSection firstSection = new FormSection(firstVersion, "Datos", 1, FormScope.CLIENT);
        new FormField(firstSection, "notes", "Notas", FormFieldType.TEXT,
                false, 1, null, null, null);

        FormVersion secondVersion = new FormVersion(template, 2);
        FormSection secondSection = new FormSection(secondVersion, "Datos", 1, FormScope.CLIENT);
        FormField newerField = new FormField(secondSection, "notes", "Notas",
                FormFieldType.TEXT, false, 1, null, null, null);
        Instant now = Instant.parse("2030-01-01T12:00:00Z");
        firstVersion.publish(now);
        secondVersion.publish(now.plusSeconds(1));

        FormSubmission submission = new FormSubmission(
                client, firstVersion, null, user, now.plusSeconds(2));
        assertThrows(IllegalArgumentException.class,
                () -> submission.answer(newerField, TextNode.valueOf("Dato"),
                        now.plusSeconds(3)));
    }
    @Test
    void attendanceFieldsNeedAttendanceAndSelectionMustUseAnOption() {
        User user = User.registerCustomer(null, "+59899123457");
        Client client = new Client(user, "Ana", "Pérez", RegistrationSource.WEB);
        FormVersion version = new FormVersion(
                new FormTemplate("session", "Ficha de sesión", null), 1);
        FormSection section = new FormSection(version, "Sesión", 1, FormScope.ATTENDANCE);
        var options = JsonNodeFactory.instance.arrayNode().add("Sí").add("No");
        FormField field = new FormField(section, "reaction", "Reacción",
                FormFieldType.SINGLE_SELECT, true, 1, null, options, null);
        Instant now = Instant.parse("2030-01-01T12:00:00Z");
        version.publish(now);

        assertThrows(IllegalArgumentException.class,
                () -> new FormSubmission(client, version, null, user, now.plusSeconds(1)));
        assertThrows(IllegalArgumentException.class,
                () -> field.validateValue(TextNode.valueOf("Tal vez")));
        field.validateValue(TextNode.valueOf("Sí"));
    }
}
