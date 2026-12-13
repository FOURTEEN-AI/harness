package de.fourteen.antrag.application;

import de.fourteen.antrag.domain.Antragsnummer;
import de.fourteen.antrag.domain.Prüfung;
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
