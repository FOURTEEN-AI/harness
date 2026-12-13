package de.fourteen.fixture.erinnerungen.application;

import de.fourteen.fixture.erinnerungen.domain.NotizId;
import de.fourteen.notizen.domain.Notiz_entfernt;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.modulith.events.ApplicationModuleListener;

/** Listens to the event of the context Notizen: the record is theirs, not a copy. */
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
