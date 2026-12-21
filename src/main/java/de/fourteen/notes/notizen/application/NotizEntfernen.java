package de.fourteen.notes.notizen.application;

import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.domain.Notizentfernung;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class NotizEntfernen {

    private final Notizentfernung entfernung;
    private final DomainEvents events;

    public NotizEntfernen(Notizentfernung entfernung, DomainEvents events) {
        this.entfernung = entfernung;
        this.events = events;
    }

    @CommandHandler
    public void Notiz_entfernen(NotizId id) {
        events.publish(entfernung.Notiz_entfernen(id));
    }
}
