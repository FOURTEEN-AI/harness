package de.fourteen.fixture.leistungsantrag.domain;

import de.fourteen.fixture.leistungsantrag.events.Antrag_geprüft;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.Service;

@Service
public class Prüfung {

    private final AntragRepository anträge;

    public Prüfung(AntragRepository anträge) {
        this.anträge = anträge;
    }

    @CommandHandler
    public Antrag_geprüft Antrag_prüfen(Antragsnummer antragsnummer) {
        anträge.speichere(anträge.finde(antragsnummer));
        return new Antrag_geprüft(antragsnummer.wert());
    }
}
