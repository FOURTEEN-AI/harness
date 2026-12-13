package de.fourteen.erinnerungen.domain;

import java.time.Instant;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

@AggregateRoot
public class Erinnerung {

    @Identity private ErinnerungId id;
    private Erinnerungsziel ziel;

    public Erinnerung(ErinnerungId id, Erinnerungsziel ziel) {
        this.id = id;
        this.ziel = ziel;
    }

    @CommandHandler
    public static Erinnerung Erinnerung_planen(
            Erinnerungsziel ziel, ErinnerungId id, DomainEvents ereignisse) {
        if (!ziel.zeitpunkt().wert().isAfter(Instant.now())) {
            throw new DomainException("Der Zeitpunkt der Erinnerung liegt nicht in der Zukunft");
        }
        ereignisse.publish(new Erinnerung_geplant(id, ziel));
        return new Erinnerung(id, ziel);
    }

    public ErinnerungId id() {
        return id;
    }

    public Erinnerungsziel ziel() {
        return ziel;
    }
}
