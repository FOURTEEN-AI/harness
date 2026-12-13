package de.fourteen.antrag.domain;

import org.jmolecules.architecture.cqrs.Command;

@Command
public record Antrag_einreichen(Antragsnummer antragsnummer) {}
