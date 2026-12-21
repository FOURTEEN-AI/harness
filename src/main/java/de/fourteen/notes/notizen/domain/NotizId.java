package de.fourteen.notes.notizen.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/** Die Identität einer Notiz. */
@ValueObject
public record NotizId(long value) {}
