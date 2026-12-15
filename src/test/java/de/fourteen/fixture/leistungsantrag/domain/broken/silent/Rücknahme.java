package de.fourteen.fixture.leistungsantrag.domain.broken.silent;

import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import de.fourteen.fixture.leistungsantrag.events.Antrag_geprüft;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.Service;

/** A decider whose handler returns an event that its use case never sends. */
@Service
public class Rücknahme {

    @CommandHandler
    public Antrag_geprüft Antrag_zurücknehmen(Antragsnummer antragsnummer) {
        return new Antrag_geprüft(antragsnummer.wert());
    }
}
