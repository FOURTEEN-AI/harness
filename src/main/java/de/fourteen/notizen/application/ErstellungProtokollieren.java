package de.fourteen.notizen.application;

import de.fourteen.notizen.domain.DomainEvents;
import de.fourteen.notizen.domain.Erstellungsprotokoll;
import de.fourteen.notizen.domain.ErstellungsprotokollRepository;
import de.fourteen.notizen.domain.NotizId;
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
        protokoll.Erstellung_protokollieren(notiz, events);
        protokolle.save(protokoll);
    }
}
