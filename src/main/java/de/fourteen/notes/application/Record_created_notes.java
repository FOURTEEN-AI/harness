package de.fourteen.notes.application;

import de.fourteen.notes.domain.Note_created;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component("Policy")
public class Record_created_notes {

    private final CreationRecording creationRecording;

    public Record_created_notes(CreationRecording creationRecording) {
        this.creationRecording = creationRecording;
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Note_created event) {
        creationRecording.Record_creation(event.noteId());
    }
}
