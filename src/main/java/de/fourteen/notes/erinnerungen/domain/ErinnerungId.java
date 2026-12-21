package de.fourteen.notes.erinnerungen.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/** Die Identität einer Erinnerung. */
@ValueObject
public record ErinnerungId(long value) {}
