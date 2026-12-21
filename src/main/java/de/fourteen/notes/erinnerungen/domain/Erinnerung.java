package de.fourteen.notes.erinnerungen.domain;

import de.fourteen.notes.erinnerungen.events.Erinnerung_geplant;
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

    /** The decision of the handler: the new aggregate and the event that says so. */
    public record Entscheidung(Erinnerung erinnerung, Erinnerung_geplant ereignis) {}

    @CommandHandler
    public static Entscheidung Erinnerung_planen(Erinnerungsziel ziel, ErinnerungId id) {
        if (!ziel.zeitpunkt().wert().isAfter(Instant.now())) {
            throw new DomainException("Der Zeitpunkt der Erinnerung liegt nicht in der Zukunft");
        }
        return new Entscheidung(
                new Erinnerung(id, ziel),
                new Erinnerung_geplant(id.value(), ziel.notiz().value(), ziel.zeitpunkt().wert()));
    }

    public ErinnerungId id() {
        return id;
    }

    public Erinnerungsziel ziel() {
        return ziel;
    }
}
