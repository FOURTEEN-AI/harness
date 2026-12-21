package de.fourteen.notes.notizen.domain;

import de.fourteen.notes.notizen.events.Erstellung_protokolliert;
import java.util.Collection;
import java.util.Optional;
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
    public Optional<Erstellung_protokolliert> Erstellung_protokollieren(NotizId notiz) {
        if (protokollierteNotizen.contains(notiz)) {
            return Optional.empty();
        }
        protokollierteNotizen = protokollierteNotizen.with(notiz);
        return Optional.of(new Erstellung_protokolliert(protokollierteNotizen.gesamt().value()));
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
