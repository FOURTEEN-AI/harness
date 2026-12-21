package de.fourteen.notes.notizen.application;

import de.fourteen.notes.notizen.domain.Notiz;
import de.fourteen.notes.notizen.domain.NotizRepository;
import de.fourteen.notes.notizen.domain.Notiztext;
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
        Notiz.Entscheidung entscheidung = Notiz.Notiz_erstellen(text, notizen.nextId());
        notizen.add(entscheidung.notiz());
        events.publish(entscheidung.ereignis());
        return entscheidung.notiz();
    }
}
