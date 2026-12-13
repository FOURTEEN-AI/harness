package de.fourteen.notes.invariants;

import de.fourteen.notes.domain.Erstellungsprotokoll;
import de.fourteen.notes.domain.ErstellungsprotokollId;
import de.fourteen.notes.domain.ErstellungsprotokollRepository;
import de.fourteen.notes.domain.ProtokollierteNotizen;
import java.util.Set;

public class InMemoryErstellungsprotokollRepository implements ErstellungsprotokollRepository {

    private Erstellungsprotokoll creationRecord =
            new Erstellungsprotokoll(
                    new ErstellungsprotokollId(1), new ProtokollierteNotizen(Set.of()));

    @Override
    public Erstellungsprotokoll current() {
        return creationRecord;
    }

    @Override
    public void save(Erstellungsprotokoll creationRecord) {
        this.creationRecord = creationRecord;
    }
}
