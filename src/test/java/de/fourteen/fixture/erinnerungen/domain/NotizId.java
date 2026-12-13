package de.fourteen.fixture.erinnerungen.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * The context keeps its own value for the identity of a note: it does not use the domain of
 * Notizen.
 */
@ValueObject
public record NotizId(long value) {}
