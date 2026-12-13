package de.fourteen.fixture.erinnerungen.domain;

import java.time.Instant;
import org.jmolecules.ddd.annotation.ValueObject;

@ValueObject
public record Zeitpunkt(Instant wert) {}
