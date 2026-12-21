package de.fourteen.notes.notizen.application;

import de.fourteen.notes.notizen.domain.Erstellungsprotokoll;
import de.fourteen.notes.notizen.domain.ErstellungsprotokollRepository;
import de.fourteen.notes.notizen.domain.NotizId;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ErstellungProtokollieren {

    private final ErstellungsprotokollRepository protokolle;
    private final DomainEvents events;

    public ErstellungProtokollieren(
            ErstellungsprotokollRepository protokolle, DomainEvents events) {
        this.protokolle = protokolle;
        this.events = events;
    }

    @CommandHandler
    public void Erstellung_protokollieren(NotizId notiz) {
        Erstellungsprotokoll protokoll = protokolle.current();
        protokoll.Erstellung_protokollieren(notiz).ifPresent(events::publish);
        protokolle.save(protokoll);
    }
}
