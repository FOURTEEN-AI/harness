package de.fourteen.notes.infrastructure;

import de.fourteen.notes.domain.Activity;
import de.fourteen.notes.domain.ActivityId;
import de.fourteen.notes.domain.ActivityRepository;
import de.fourteen.notes.domain.CountedNotes;
import de.fourteen.notes.domain.NoteId;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcActivityRepository implements ActivityRepository {

    private final JdbcClient jdbc;

    JdbcActivityRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Activity current() {
        Set<NoteId> notes =
                jdbc.sql("select note_id from activity_note").query(Long.class).list().stream()
                        .map(NoteId::new)
                        .collect(Collectors.toSet());
        return new Activity(ActivityId.single(), new CountedNotes(notes));
    }

    @Override
    public void save(Activity activity) {
        for (NoteId note : activity.counted().notes()) {
            jdbc.sql("insert into activity_note (note_id) values (:id) on conflict do nothing")
                    .param("id", note.value())
                    .update();
        }
    }
}
