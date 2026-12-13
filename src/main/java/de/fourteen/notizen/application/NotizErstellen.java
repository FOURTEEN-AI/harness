package de.fourteen.notizen.application;

import de.fourteen.notizen.domain.DomainEvents;
import de.fourteen.notizen.domain.Notiz;
import de.fourteen.notizen.domain.NotizId;
import de.fourteen.notizen.domain.NotizRepository;
import de.fourteen.notizen.domain.Notiztext;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class NotizErstellen {

    private final NotizRepository notizen;
    private final DomainEvents events;

    public NotizErstellen(NotizRepository notizen, DomainEvents events) {
        this.notizen = notizen;
        this.events = events;
    }

    @CommandHandler
    public Notiz Notiz_erstellen(Notiztext text) {
        NotizId id = notizen.nextId();
        Notiz note = Notiz.Notiz_erstellen(text, id, events);
        notizen.add(note);
        return note;
    }
}
