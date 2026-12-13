package de.fourteen.notizen.application;

import de.fourteen.notizen.domain.NotizId;
import de.fourteen.notizen.domain.Notizentfernung;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class NotizEntfernen {

    private final Notizentfernung removal;
    private final DomainEvents events;

    public NotizEntfernen(Notizentfernung removal, DomainEvents events) {
        this.removal = removal;
        this.events = events;
    }

    @CommandHandler
    public void Notiz_entfernen(NotizId id) {
        events.publish(removal.Notiz_entfernen(id));
    }
}
