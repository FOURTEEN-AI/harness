package de.fourteen.notes.erinnerungen.infrastructure;

import de.fourteen.notes.erinnerungen.domain.Erinnerung;
import de.fourteen.notes.erinnerungen.domain.ErinnerungId;
import de.fourteen.notes.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.notes.erinnerungen.domain.GeplanteErinnerungenSicht;
import de.fourteen.notes.erinnerungen.domain.NotizId;
import de.fourteen.notes.erinnerungen.domain.Zeitpunkt;
import de.fourteen.notes.erinnerungen.events.Erinnerung_geplant;
import de.fourteen.notes.erinnerungen.events.Erinnerung_verworfen;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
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
public class Geplante_Erinnerungen implements GeplanteErinnerungenSicht {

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

    @Override
    public List<Erinnerung> geplant() {
        return jdbc.sql(
                        "select reminder_id, note_id, due_at from planned_reminder"
                                + " order by due_at, reminder_id")
                .query(Geplante_Erinnerungen::toErinnerung)
                .list();
    }

    private static Erinnerung toErinnerung(ResultSet row, int rowNumber) throws SQLException {
        return new Erinnerung(
                new ErinnerungId(row.getLong("reminder_id")),
                new Erinnerungsziel(
                        new NotizId(row.getLong("note_id")),
                        new Zeitpunkt(row.getObject("due_at", OffsetDateTime.class).toInstant())));
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Erinnerung_geplant ereignis) {
        jdbc.sql(
                        "insert into planned_reminder (reminder_id, note_id, due_at)"
                                + " select id, note_id, due_at from reminder where id = :id"
                                + " on conflict do nothing")
                .param("id", ereignis.erinnerungId())
                .update();
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Erinnerung_verworfen ereignis) {
        jdbc.sql("delete from planned_reminder where reminder_id = :id")
                .param("id", ereignis.erinnerungId())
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
