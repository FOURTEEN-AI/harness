package de.fourteen.notes.infrastructure;

import de.fourteen.notes.domain.CreationRecordId;
import de.fourteen.notes.domain.CreationRepository;
import de.fourteen.notes.domain.Creation_record;
import de.fourteen.notes.domain.NoteId;
import de.fourteen.notes.domain.RecordedNotes;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcCreationRecordRepository implements CreationRepository {

    private final JdbcClient jdbc;

    JdbcCreationRecordRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Creation_record current() {
        Set<NoteId> notes =
                jdbc
                        .sql("select note_id from creation_record_note")
                        .query(Long.class)
                        .list()
                        .stream()
                        .map(NoteId::new)
                        .collect(Collectors.toSet());
        return new Creation_record(new CreationRecordId(1), new RecordedNotes(notes));
    }

    @Override
    public void save(Creation_record creationRecord) {
        for (NoteId note : creationRecord.createdNotes()) {
            jdbc.sql(
                            "insert into creation_record_note (note_id) values (:id) on conflict do nothing")
                    .param("id", note.value())
                    .update();
        }
    }
}
