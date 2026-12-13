package de.fourteen.fixture.erinnerungen.domain;

import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

/** A new aggregate: the handler makes it, the application service saves it. */
@AggregateRoot
public class Erinnerung {

    @Identity private ErinnerungId id;
    private NotizId notiz;
    private Zeitpunkt zeitpunkt;

    public Erinnerung(ErinnerungId id, NotizId notiz, Zeitpunkt zeitpunkt) {
        this.id = id;
        this.notiz = notiz;
        this.zeitpunkt = zeitpunkt;
    }

    @CommandHandler
    public static Erinnerung Erinnerung_planen(
            NotizId notiz, Zeitpunkt zeitpunkt, ErinnerungId id, DomainEvents ereignisse) {
        ereignisse.publish(new Erinnerung_geplant(id, notiz, zeitpunkt));
        return new Erinnerung(id, notiz, zeitpunkt);
    }

    public ErinnerungId id() {
        return id;
    }

    public NotizId notiz() {
        return notiz;
    }

    public Zeitpunkt zeitpunkt() {
        return zeitpunkt;
    }
}
