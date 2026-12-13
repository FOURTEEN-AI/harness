package de.fourteen.notes.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/** Die Identität einer Notiz. */
@ValueObject
public record NotizId(long value) {}
