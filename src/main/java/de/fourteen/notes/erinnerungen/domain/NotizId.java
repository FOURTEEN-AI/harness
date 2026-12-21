package de.fourteen.notes.erinnerungen.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * Die Identität einer Notiz; der Context hält einen eigenen Wert und nutzt die Domäne von Notizen
 * nicht.
 */
@ValueObject
public record NotizId(long value) {}
