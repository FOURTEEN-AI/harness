package de.fourteen.fixture.auszahlung.domain;

import de.fourteen.fixture.auszahlung.events.Zahlung_vorgemerkt;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

/** A new aggregate: the handler makes it, the application service saves it and sends the event. */
@AggregateRoot
public class Zahlung {

    @Identity private ZahlungId id;
    private Antragsnummer antragsnummer;

    public Zahlung(ZahlungId id, Antragsnummer antragsnummer) {
        this.id = id;
        this.antragsnummer = antragsnummer;
    }

    /** The decision of the handler: the new aggregate and the event that says so. */
    public record Entscheidung(Zahlung zahlung, Zahlung_vorgemerkt ereignis) {}

    @CommandHandler
    public static Entscheidung Zahlung_vormerken(Antragsnummer antragsnummer, ZahlungId id) {
        return new Entscheidung(
                new Zahlung(id, antragsnummer),
                new Zahlung_vorgemerkt(id.value(), antragsnummer.wert()));
    }

    public ZahlungId id() {
        return id;
    }

    public Antragsnummer antragsnummer() {
        return antragsnummer;
    }
}
