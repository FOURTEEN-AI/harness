package de.fourteen.notes.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/** How often something happened. */
@ValueObject
public record Occurrences(long value) {}
