package de.fourteen.notes.erinnerungen.events;

import java.time.Instant;
import org.jmolecules.event.annotation.DomainEvent;

/** Eine Erinnerung an eine Notiz wurde für einen Zeitpunkt geplant. */
@DomainEvent
public record Erinnerung_geplant(long erinnerungId, long notiz, Instant zeitpunkt) {}
