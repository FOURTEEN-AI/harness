package de.fourteen.antrag.domain;

import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

/** An existing aggregate: loaded by the application service, changed, saved. */
@AggregateRoot
public record Antrag(@Identity Antragsnummer nummer) {

    @CommandHandler
    public Antrag handle(Antrag_einreichen befehl, DomainEvents ereignisse) {
        ereignisse.publish(new Antrag_eingereicht(befehl.antragsnummer()));
        return this;
    }
}
