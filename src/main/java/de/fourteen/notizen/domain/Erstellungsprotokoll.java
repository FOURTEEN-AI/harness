package de.fourteen.notizen.domain;

import java.util.Collection;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

@AggregateRoot
public class Erstellungsprotokoll {

    @Identity private ErstellungsprotokollId id;
    private ProtokollierteNotizen protokollierteNotizen;

    public Erstellungsprotokoll(ErstellungsprotokollId id, ProtokollierteNotizen protokolliert) {
        this.id = id;
        this.protokollierteNotizen = protokolliert;
    }

    @CommandHandler
    public void Erstellung_protokollieren(NotizId notiz, DomainEvents events) {
        if (protokollierteNotizen.contains(notiz)) {
            return;
        }
        protokollierteNotizen = protokollierteNotizen.with(notiz);
        events.publish(new Erstellung_protokolliert(protokollierteNotizen.gesamt()));
    }

    public ErstellungsprotokollId id() {
        return id;
    }

    public Anzahl gesamtzahl() {
        return protokollierteNotizen.gesamt();
    }

    public Collection<NotizId> erstellteNotizen() {
        return protokollierteNotizen.notizen();
    }
}
