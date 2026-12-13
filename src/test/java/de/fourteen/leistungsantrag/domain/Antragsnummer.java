package de.fourteen.leistungsantrag.domain;

import org.jmolecules.ddd.annotation.ValueObject;

@ValueObject
public record Antragsnummer(long wert) {}
