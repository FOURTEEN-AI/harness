package de.fourteen.fixture.erinnerungen.domain;

import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

/** A new aggregate: the handler makes it, the application service saves it and sends the event. */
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

    /** The decision of the handler: the new aggregate and the event that says so. */
    public record Entscheidung(Erinnerung erinnerung, Erinnerung_geplant ereignis) {}

    @CommandHandler
    public static Entscheidung Erinnerung_planen(
            NotizId notiz, Zeitpunkt zeitpunkt, ErinnerungId id) {
        return new Entscheidung(
                new Erinnerung(id, notiz, zeitpunkt), new Erinnerung_geplant(id, notiz, zeitpunkt));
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
