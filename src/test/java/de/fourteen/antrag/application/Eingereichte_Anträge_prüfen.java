package de.fourteen.antrag.application;

import de.fourteen.antrag.domain.Antrag_eingereicht;
import de.fourteen.antrag.domain.Antrag_prüfen;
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
        prüfen.execute(new Antrag_prüfen(ereignis.antragsnummer()));
    }
}
