package de.fourteen.notizen.domain;

import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.Service;

@Service
public class Notizentfernung {

    private final NotizRepository notizen;
    private final DomainEvents events;

    public Notizentfernung(NotizRepository notizen, DomainEvents events) {
        this.notizen = notizen;
        this.events = events;
    }

    @CommandHandler
    public void Notiz_entfernen(NotizId id) {
        if (!notizen.remove(id)) {
            throw new DomainException(DomainException.Kind.NOT_FOUND, "Notiz nicht gefunden");
        }
        events.publish(new Notiz_entfernt(id));
    }
}
