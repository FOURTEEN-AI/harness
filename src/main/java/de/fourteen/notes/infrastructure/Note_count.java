package de.fourteen.notes.infrastructure;

import de.fourteen.notes.domain.Note_created;
import de.fourteen.notes.domain.Note_deleted;
import org.jmolecules.architecture.cqrs.QueryModel;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * How many notes there are, kept in a table of its own. The projection takes a note once and
 * ignores the order of the events: it checks the note itself. {@link #rebuild()} builds the same
 * state from the notes alone.
 */
@QueryModel
@Component
public class Note_count {

    private final JdbcClient jdbc;

    public Note_count(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long count() {
        return jdbc.sql("select count(*) from note_count_entry").query(Long.class).single();
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Note_created event) {
        jdbc.sql(
                        "insert into note_count_entry (note_id) select id from note where id = :id"
                                + " on conflict do nothing")
                .param("id", event.noteId().value())
                .update();
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Note_deleted event) {
        jdbc.sql("delete from note_count_entry where note_id = :id")
                .param("id", event.id().value())
                .update();
    }

    public void rebuild() {
        jdbc.sql("delete from note_count_entry").update();
        jdbc.sql("insert into note_count_entry (note_id) select id from note").update();
    }
}
