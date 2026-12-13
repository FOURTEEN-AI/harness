package de.fourteen.notizen.domain;

import org.jmolecules.event.annotation.DomainEvent;

/** Eine Notiz wurde geschrieben. */
@DomainEvent
public record Notiz_erstellt(NotizId notizId, Notiztext text) {}
