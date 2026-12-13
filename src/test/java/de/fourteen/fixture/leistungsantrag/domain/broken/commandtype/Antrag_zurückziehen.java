package de.fourteen.fixture.leistungsantrag.domain.broken.commandtype;

import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import org.jmolecules.architecture.cqrs.Command;

/** A command as a type, which the convention no longer has. */
@Command
public record Antrag_zurückziehen(Antragsnummer antragsnummer) {}
