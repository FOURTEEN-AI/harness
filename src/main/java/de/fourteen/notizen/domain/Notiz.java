package de.fourteen.notizen.domain;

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

    @CommandHandler
    public static Notiz Notiz_erstellen(Notiztext text, NotizId id, DomainEvents events) {
        events.publish(new Notiz_erstellt(id, text));
        return new Notiz(id, text, OffsetDateTime.now(ZoneOffset.UTC));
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
