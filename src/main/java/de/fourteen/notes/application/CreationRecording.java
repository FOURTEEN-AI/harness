package de.fourteen.notes.application;

import de.fourteen.notes.domain.CreationRepository;
import de.fourteen.notes.domain.Creation_record;
import de.fourteen.notes.domain.DomainEvents;
import de.fourteen.notes.domain.NoteId;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CreationRecording {

    private final CreationRepository creations;
    private final DomainEvents events;

    public CreationRecording(CreationRepository creations, DomainEvents events) {
        this.creations = creations;
        this.events = events;
    }

    @CommandHandler
    public void Record_creation(NoteId note) {
        Creation_record creationRecord = creations.current();
        creationRecord.Record_creation(note, events);
        creations.save(creationRecord);
    }
}
