package de.fourteen.notes.notizen.domain;

import java.util.HashSet;
import java.util.Set;
import org.jmolecules.ddd.annotation.ValueObject;

@ValueObject
public record ProtokollierteNotizen(Set<NotizId> notizen) {

    public ProtokollierteNotizen {
        notizen = Set.copyOf(notizen);
    }

    public boolean contains(NotizId notiz) {
        return notizen.contains(notiz);
    }

    public ProtokollierteNotizen with(NotizId notiz) {
        Set<NotizId> all = new HashSet<>(notizen);
        all.add(notiz);
        return new ProtokollierteNotizen(all);
    }

    public Anzahl gesamt() {
        return new Anzahl(notizen.size());
    }
}
