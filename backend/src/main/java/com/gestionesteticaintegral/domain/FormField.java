package com.gestionesteticaintegral.domain;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** Versioned field definition and validation of one JSON answer. */
@Entity
@Table(name = "form_fields",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_form_fields_section_key",
                        columnNames = { "section_id", "field_key" }),
                @UniqueConstraint(name = "uk_form_fields_section_position",
                        columnNames = { "section_id", "position" })
        })
public class FormField {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "section_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_form_fields_section"))
    private FormSection section;

    @Column(name = "field_key", nullable = false, updatable = false, length = 80)
    private String fieldKey;

    @Column(name = "label", nullable = false, length = 200)
    private String label;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private FormFieldType type;

    @Column(name = "required", nullable = false)
    private boolean required;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "unit", length = 40)
    private String unit;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "options_json", columnDefinition = "jsonb")
    private JsonNode optionsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "validation_json", columnDefinition = "jsonb")
    private JsonNode validationJson;

    protected FormField() {
        // Required by JPA.
    }

    public FormField(FormSection section, String fieldKey, String label,
            FormFieldType type, boolean required, int position,
            String unit, JsonNode optionsJson, JsonNode validationJson) {
        this.section = Objects.requireNonNull(section, "Form section is required");
        if (fieldKey == null || fieldKey.isBlank() || fieldKey.trim().length() > 80) {
            throw new IllegalArgumentException("Field key is required and must fit in 80 characters");
        }
        this.fieldKey = fieldKey.trim();
        setDefinition(label, type, required, position, unit, optionsJson, validationJson);
        section.addField(this);
    }

    public void updateDefinition(String label, FormFieldType type, boolean required,
            int position, String unit, JsonNode optionsJson, JsonNode validationJson) {
        section.requireDraft();
        if (section.hasPosition(position, this)) {
            throw new IllegalArgumentException("Field position is already used in this section");
        }
        setDefinition(label, type, required, position, unit, optionsJson, validationJson);
    }

    private void setDefinition(String label, FormFieldType type, boolean required,
            int position, String unit, JsonNode optionsJson, JsonNode validationJson) {
        if (label == null || label.isBlank() || label.trim().length() > 200) {
            throw new IllegalArgumentException("Field label is required and must fit in 200 characters");
        }
        if (position <= 0) {
            throw new IllegalArgumentException("Field position must be positive");
        }
        if (unit != null && unit.trim().length() > 40) {
            throw new IllegalArgumentException("Field unit must fit in 40 characters");
        }
        FormFieldType nextType = Objects.requireNonNull(type, "Field type is required");
        validateOptions(nextType, optionsJson);
        if (validationJson != null && !validationJson.isObject()) {
            throw new IllegalArgumentException("Validation settings must be a JSON object");
        }
        this.label = label.trim();
        this.type = nextType;
        this.required = required;
        this.position = position;
        this.unit = unit == null || unit.isBlank() ? null : unit.trim();
        this.optionsJson = optionsJson == null ? null : optionsJson.deepCopy();
        this.validationJson = validationJson == null ? null : validationJson.deepCopy();
    }

    private static void validateOptions(FormFieldType type, JsonNode options) {
        if (type != FormFieldType.SINGLE_SELECT && type != FormFieldType.MULTI_SELECT) {
            return;
        }
        if (options == null || !options.isArray() || options.isEmpty()) {
            throw new IllegalArgumentException("Selection fields require a nonempty JSON array of options");
        }
        Set<String> values = new HashSet<>();
        for (JsonNode option : options) {
            if (!option.isTextual() || option.textValue().isBlank()
                    || !values.add(option.textValue())) {
                throw new IllegalArgumentException("Selection options must be distinct nonblank strings");
            }
        }
    }

    public void validateValue(JsonNode value) {
        if (value == null || value.isNull() || value.isMissingNode()) {
            throw new IllegalArgumentException("An answer must contain a JSON value");
        }
        boolean valid = switch (type) {
            case TEXT, LONG_TEXT -> value.isTextual();
            case BOOLEAN -> value.isBoolean();
            case NUMBER -> value.isNumber();
            case SCALE -> value.isIntegralNumber();
            case DATE -> validDate(value);
            case SINGLE_SELECT -> value.isTextual() && containsOption(value.textValue());
            case MULTI_SELECT -> validSelections(value);
        };
        if (!valid) {
            throw new IllegalArgumentException("Answer does not match the field type or options");
        }
        validateConfiguredLimits(value);
    }

    private static boolean validDate(JsonNode value) {
        if (!value.isTextual()) {
            return false;
        }
        try {
            LocalDate.parse(value.textValue());
            return true;
        } catch (DateTimeParseException exception) {
            return false;
        }
    }

    private boolean containsOption(String selected) {
        for (JsonNode option : optionsJson) {
            if (selected.equals(option.textValue())) {
                return true;
            }
        }
        return false;
    }

    private boolean validSelections(JsonNode value) {
        if (!value.isArray()) {
            return false;
        }
        Set<String> selected = new HashSet<>();
        for (JsonNode item : value) {
            if (!item.isTextual() || !containsOption(item.textValue())
                    || !selected.add(item.textValue())) {
                return false;
            }
        }
        return true;
    }

    private void validateConfiguredLimits(JsonNode value) {
        if (validationJson == null) {
            return;
        }
        if (value.isNumber()) {
            JsonNode min = validationJson.get("min");
            JsonNode max = validationJson.get("max");
            if (min != null && min.isNumber() && value.decimalValue().compareTo(min.decimalValue()) < 0
                    || max != null && max.isNumber() && value.decimalValue().compareTo(max.decimalValue()) > 0) {
                throw new IllegalArgumentException("Answer is outside the configured range");
            }
        }
        if (value.isTextual()) {
            JsonNode minLength = validationJson.get("minLength");
            JsonNode maxLength = validationJson.get("maxLength");
            if (minLength != null && minLength.isIntegralNumber()
                    && value.textValue().length() < minLength.intValue()
                    || maxLength != null && maxLength.isIntegralNumber()
                    && value.textValue().length() > maxLength.intValue()) {
                throw new IllegalArgumentException("Answer length is outside the configured range");
            }
        }
    }

    public UUID getId() { return id; }
    public FormSection getSection() { return section; }
    public String getFieldKey() { return fieldKey; }
    public String getLabel() { return label; }
    public FormFieldType getType() { return type; }
    public boolean isRequired() { return required; }
    public int getPosition() { return position; }
    public String getUnit() { return unit; }
    public JsonNode getOptionsJson() { return optionsJson == null ? null : optionsJson.deepCopy(); }
    public JsonNode getValidationJson() { return validationJson == null ? null : validationJson.deepCopy(); }
}
