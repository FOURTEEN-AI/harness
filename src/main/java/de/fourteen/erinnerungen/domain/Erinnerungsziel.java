package de.fourteen.erinnerungen.domain;

import org.jmolecules.ddd.annotation.ValueObject;

@ValueObject
public record Erinnerungsziel(NotizId notiz, Zeitpunkt zeitpunkt) {}
