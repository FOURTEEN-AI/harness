package de.fourteen.erinnerungen.application;

import de.fourteen.erinnerungen.domain.NotizId;
import de.fourteen.notizen.domain.Notiz_entfernt;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Hört auf das Event des Contexts Notizen. Das Verwerfen ist idempotent: Eine zweite Zustellung
 * findet keine Erinnerungen mehr und sendet kein Event.
 */
@Component
public class Erinnerungen_zu_entfernter_Notiz_verwerfen {

    private final ErinnerungenVerwerfen verwerfen;

    public Erinnerungen_zu_entfernter_Notiz_verwerfen(ErinnerungenVerwerfen verwerfen) {
        this.verwerfen = verwerfen;
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Notiz_entfernt ereignis) {
        verwerfen.Erinnerungen_verwerfen(new NotizId(ereignis.id().value()));
    }
}
