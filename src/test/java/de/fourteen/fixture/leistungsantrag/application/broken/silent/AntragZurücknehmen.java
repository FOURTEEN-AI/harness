package de.fourteen.fixture.leistungsantrag.application.broken.silent;

import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import de.fourteen.fixture.leistungsantrag.domain.broken.silent.Rücknahme;
import org.jmolecules.architecture.cqrs.CommandHandler;

/** Calls the handler and drops the event: nothing is sent through the port. */
public class AntragZurücknehmen {

    private final Rücknahme rücknahme;

    public AntragZurücknehmen(Rücknahme rücknahme) {
        this.rücknahme = rücknahme;
    }

    @CommandHandler
    public void Antrag_zurücknehmen(Antragsnummer antragsnummer) {
        rücknahme.Antrag_zurücknehmen(antragsnummer);
    }
}
