package de.fourteen.fixture.auszahlung.domain;

import org.jmolecules.event.annotation.DomainEvent;

@DomainEvent
public record Zahlung_vorgemerkt(ZahlungId zahlungId, Antragsnummer antragsnummer) {}
