package de.fourteen.leistungsantrag.application.broken.bypass;

import de.fourteen.leistungsantrag.domain.Antrag;
import de.fourteen.leistungsantrag.domain.Antragsnummer;
import de.fourteen.leistungsantrag.domain.DomainEvents;

/** Calls the handler of a command itself, and holds the port, past the application service. */
public class Vorbei {

    private final DomainEvents ereignisse;

    public Vorbei(DomainEvents ereignisse) {
        this.ereignisse = ereignisse;
    }

    public void los(Antrag antrag, Antragsnummer nummer) {
        antrag.Antrag_einreichen(nummer, ereignisse);
    }
}
