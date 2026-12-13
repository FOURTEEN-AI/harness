package de.fourteen.notes.invariants;

import de.fourteen.notes.domain.CreationRecordId;
import de.fourteen.notes.domain.CreationRepository;
import de.fourteen.notes.domain.Creation_record;
import de.fourteen.notes.domain.RecordedNotes;
import java.util.Set;

public class InMemoryCreationRepository implements CreationRepository {

    private Creation_record creationRecord =
            new Creation_record(new CreationRecordId(1), new RecordedNotes(Set.of()));

    @Override
    public Creation_record current() {
        return creationRecord;
    }

    @Override
    public void save(Creation_record creationRecord) {
        this.creationRecord = creationRecord;
    }
}
