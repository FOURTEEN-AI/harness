package de.fourteen.fixture.leistungsantrag.domain;

import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

/** An existing aggregate: loaded by the application service, changed, saved. */
@AggregateRoot
public record Antrag(@Identity Antragsnummer nummer) {

    @CommandHandler
    public Antrag Antrag_einreichen(Antragsnummer antragsnummer, DomainEvents ereignisse) {
        ereignisse.publish(new Antrag_eingereicht(antragsnummer));
        return this;
    }
}
