package de.fourteen.fixture.auszahlung.events;

import org.jmolecules.event.annotation.DomainEvent;

@DomainEvent
public record Zahlung_vorgemerkt(long zahlungId, long antragsnummer) {}
