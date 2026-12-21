package de.fourteen.notes.notizen.application;

import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.events.Notiz_erstellt;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component("Policy")
public class Erstellte_Notizen_protokollieren {

    private final ErstellungProtokollieren erstellungProtokollieren;

    public Erstellte_Notizen_protokollieren(ErstellungProtokollieren erstellungProtokollieren) {
        this.erstellungProtokollieren = erstellungProtokollieren;
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Notiz_erstellt event) {
        erstellungProtokollieren.Erstellung_protokollieren(new NotizId(event.notizId()));
    }
}
