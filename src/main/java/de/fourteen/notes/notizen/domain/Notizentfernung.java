package de.fourteen.notes.notizen.domain;

import de.fourteen.notes.notizen.events.Notiz_entfernt;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.Service;

@Service
public class Notizentfernung {

    private final NotizRepository notizen;

    public Notizentfernung(NotizRepository notizen) {
        this.notizen = notizen;
    }

    @CommandHandler
    public Notiz_entfernt Notiz_entfernen(NotizId id) {
        if (!notizen.remove(id)) {
            throw new DomainException(DomainException.Kind.NOT_FOUND, "Notiz nicht gefunden");
        }
        return new Notiz_entfernt(id.value());
    }
}
