package de.fourteen.fixture.leistungsantrag.application.broken.bypass;

import de.fourteen.fixture.leistungsantrag.application.DomainEvents;
import de.fourteen.fixture.leistungsantrag.domain.Antrag;
import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;

/** Calls the handler of a command itself, and holds the port, past the application service. */
public class Vorbei {

    private final DomainEvents ereignisse;

    public Vorbei(DomainEvents ereignisse) {
        this.ereignisse = ereignisse;
    }

    public void los(Antrag antrag, Antragsnummer nummer) {
        ereignisse.publish(antrag.Antrag_einreichen(nummer));
    }
}
