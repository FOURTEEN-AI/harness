package de.fourteen.fixture.leistungsantrag.application;

import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import de.fourteen.fixture.leistungsantrag.domain.Prüfung;
import org.jmolecules.architecture.cqrs.CommandHandler;

public class AntragPrüfen {

    private final Prüfung pruefung;

    public AntragPrüfen(Prüfung pruefung) {
        this.pruefung = pruefung;
    }

    @CommandHandler
    public void Antrag_prüfen(Antragsnummer antragsnummer) {
        pruefung.Antrag_prüfen(antragsnummer);
    }
}
