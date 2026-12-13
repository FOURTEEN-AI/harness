package de.fourteen.fixture.erinnerungen.domain;

import org.jmolecules.event.annotation.DomainEvent;

@DomainEvent
public record Erinnerung_geplant(ErinnerungId erinnerungId, NotizId notiz, Zeitpunkt zeitpunkt) {}
