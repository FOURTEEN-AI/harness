package de.fourteen.antrag.application;

import de.fourteen.antrag.domain.Antrag_prüfen;
import de.fourteen.antrag.domain.Prüfung;

public class AntragPrüfen {

    private final Prüfung pruefung;

    public AntragPrüfen(Prüfung pruefung) {
        this.pruefung = pruefung;
    }

    public void execute(Antrag_prüfen befehl) {
        pruefung.handle(befehl);
    }
}
