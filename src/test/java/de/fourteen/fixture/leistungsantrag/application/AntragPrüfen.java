package de.fourteen.fixture.leistungsantrag.application;

import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import de.fourteen.fixture.leistungsantrag.domain.Prüfung;
import org.jmolecules.architecture.cqrs.CommandHandler;

public class AntragPrüfen {

    private final Prüfung pruefung;
    private final DomainEvents ereignisse;

    public AntragPrüfen(Prüfung pruefung, DomainEvents ereignisse) {
        this.pruefung = pruefung;
        this.ereignisse = ereignisse;
    }

    @CommandHandler
    public void Antrag_prüfen(Antragsnummer antragsnummer) {
        ereignisse.publish(pruefung.Antrag_prüfen(antragsnummer));
    }
}
