package de.fourteen.fixture.auszahlung.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * The context keeps its own value for the number of an application: it does not use the domain of
 * Leistungsantrag.
 */
@ValueObject
public record Antragsnummer(long wert) {}
