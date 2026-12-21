package de.fourteen.notes.notizen.infrastructure;

import de.fourteen.notes.notizen.domain.Anzahl;
import de.fourteen.notes.notizen.domain.NotizenzahlSicht;
import de.fourteen.notes.notizen.events.Notiz_entfernt;
import de.fourteen.notes.notizen.events.Notiz_erstellt;
import org.jmolecules.architecture.cqrs.QueryModel;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Wie viele Notizen es gibt, in einer eigenen Tabelle. Die Projektion nimmt eine Notiz einmal auf
 * und ignoriert die Reihenfolge der Events: Sie prüft die Notiz selbst. {@link #rebuild()} baut
 * denselben Zustand allein aus den Notizen neu auf.
 */
@QueryModel
@Component
public class Notizenzahl implements NotizenzahlSicht {

    private final JdbcClient jdbc;

    public Notizenzahl(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long count() {
        return jdbc.sql("select count(*) from note_count_entry").query(Long.class).single();
    }

    @Override
    public Anzahl anzahl() {
        return new Anzahl(count());
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Notiz_erstellt event) {
        jdbc.sql(
                        "insert into note_count_entry (note_id) select id from note where id = :id"
                                + " on conflict do nothing")
                .param("id", event.notizId())
                .update();
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Notiz_entfernt event) {
        jdbc.sql("delete from note_count_entry where note_id = :id")
                .param("id", event.id())
                .update();
    }

    public void rebuild() {
        jdbc.sql("delete from note_count_entry").update();
        jdbc.sql("insert into note_count_entry (note_id) select id from note").update();
    }
}
