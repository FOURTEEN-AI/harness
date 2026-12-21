package de.fourteen.notes.notizen.domain;

import de.fourteen.notes.notizen.events.Notiz_erstellt;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

@AggregateRoot
public class Notiz {

    @Identity private NotizId id;
    private Notiztext text;
    private OffsetDateTime erstelltAm;

    public Notiz(NotizId id, Notiztext text, OffsetDateTime erstelltAm) {
        this.id = id;
        this.text = text;
        this.erstelltAm = erstelltAm;
    }

    /** The decision of the handler: the new aggregate and the event that says so. */
    public record Entscheidung(Notiz notiz, Notiz_erstellt ereignis) {}

    @CommandHandler
    public static Entscheidung Notiz_erstellen(Notiztext text, NotizId id) {
        return new Entscheidung(
                new Notiz(id, text, OffsetDateTime.now(ZoneOffset.UTC)),
                new Notiz_erstellt(id.value(), text.value()));
    }

    public NotizId id() {
        return id;
    }

    public Notiztext text() {
        return text;
    }

    public OffsetDateTime erstelltAm() {
        return erstelltAm;
    }
}
