package de.fourteen.fixture.auszahlung.domain;

import org.jmolecules.ddd.annotation.ValueObject;

@ValueObject
public record ZahlungId(long value) {}
