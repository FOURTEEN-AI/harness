package de.fourteen.erinnerungen.infrastructure;

import de.fourteen.erinnerungen.domain.Erinnerung_geplant;
import de.fourteen.erinnerungen.domain.Erinnerung_verworfen;
import org.jmolecules.architecture.cqrs.QueryModel;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Die geplanten Erinnerungen, in einer eigenen Tabelle. Die Projektion nimmt eine Erinnerung einmal
 * auf und prüft die Erinnerung selbst, damit die Reihenfolge der Events nichts ändert. {@link
 * #rebuild()} baut denselben Zustand allein aus den Erinnerungen neu auf.
 */
@QueryModel
@Component
public class Geplante_Erinnerungen {

    private final JdbcClient jdbc;

    public Geplante_Erinnerungen(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Die Zahl der geplanten Erinnerungen an die Notiz. */
    public long count(long notizId) {
        return jdbc.sql("select count(*) from planned_reminder where note_id = :noteId")
                .param("noteId", notizId)
                .query(Long.class)
                .single();
    }

    public long count() {
        return jdbc.sql("select count(*) from planned_reminder").query(Long.class).single();
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Erinnerung_geplant ereignis) {
        jdbc.sql(
                        "insert into planned_reminder (reminder_id, note_id, due_at)"
                                + " select id, note_id, due_at from reminder where id = :id"
                                + " on conflict do nothing")
                .param("id", ereignis.erinnerungId().value())
                .update();
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Erinnerung_verworfen ereignis) {
        jdbc.sql("delete from planned_reminder where reminder_id = :id")
                .param("id", ereignis.erinnerungId().value())
                .update();
    }

    public void rebuild() {
        jdbc.sql("delete from planned_reminder").update();
        jdbc.sql(
                        "insert into planned_reminder (reminder_id, note_id, due_at)"
                                + " select id, note_id, due_at from reminder on conflict do nothing")
                .update();
    }
}
