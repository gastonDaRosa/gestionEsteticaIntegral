package com.gestionesteticaintegral.catalog.agenda;

import jakarta.persistence.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

/** One versioned aggregate: weekly hours and exceptions are committed together. */
@Entity
@Table(name = "agenda_configuration")
public class AgendaConfiguration {
    @Id private Long id = 1L;
    @Version private Long version;
    @Convert(converter = DefinitionConverter.class)
    @Column(name = "definition", nullable = false, columnDefinition = "text")
    private AgendaDefinition definition;

    protected AgendaConfiguration() { }
    public AgendaConfiguration(AgendaDefinition definition) { this.definition = definition; }
    public Long getVersion() { return version; }
    public AgendaDefinition getDefinition() { return definition; }
    public void replace(AgendaDefinition definition) { this.definition = definition; }

    @Converter
    public static class DefinitionConverter implements AttributeConverter<AgendaDefinition, String> {
        private static final ObjectMapper MAPPER = JsonMapper.builder().findAndAddModules().build();
        @Override public String convertToDatabaseColumn(AgendaDefinition definition) {
            try { return MAPPER.writeValueAsString(definition); }
            catch (Exception exception) { throw new IllegalStateException("Cannot serialize agenda", exception); }
        }
        @Override public AgendaDefinition convertToEntityAttribute(String json) {
            try { return MAPPER.readValue(json, AgendaDefinition.class); }
            catch (Exception exception) { throw new IllegalStateException("Cannot read agenda", exception); }
        }
    }
}
