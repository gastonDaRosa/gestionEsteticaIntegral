-- Jornada Especial: los servicios marcados solo se reservan dentro de una jornada configurada
-- en la agenda del centro (agenda_configuration.definition, JSON). No requiere otra tabla.
ALTER TABLE services ADD COLUMN special_day boolean NOT NULL DEFAULT false;
