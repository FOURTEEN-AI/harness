package de.fourteen.fixture.leistungsantrag.domain;

import de.fourteen.fixture.leistungsantrag.events.Antrag_eingereicht;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

/** An existing aggregate: loaded by the application service, decides, is saved. */
@AggregateRoot
public record Antrag(@Identity Antragsnummer nummer) {

    @CommandHandler
    public Antrag_eingereicht Antrag_einreichen(Antragsnummer antragsnummer) {
        return new Antrag_eingereicht(antragsnummer.wert());
    }
}
