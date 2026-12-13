package de.fourteen.fixture.mutability;

import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

@AggregateRoot
public record Immutable_aggregate(@Identity long id) {}
