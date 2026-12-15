package de.fourteen.fixture.leistungsantrag.application;

import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import de.fourteen.fixture.leistungsantrag.events.Antrag_eingereicht;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.modulith.events.ApplicationModuleListener;

public class Eingereichte_Anträge_prüfen {

    private final AntragPrüfen prüfen;

    public Eingereichte_Anträge_prüfen(AntragPrüfen prüfen) {
        this.prüfen = prüfen;
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Antrag_eingereicht ereignis) {
        prüfen.Antrag_prüfen(new Antragsnummer(ereignis.antragsnummer()));
    }
}
