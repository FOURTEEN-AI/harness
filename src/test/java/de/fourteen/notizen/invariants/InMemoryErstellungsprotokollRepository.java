package de.fourteen.notizen.invariants;

import de.fourteen.notizen.domain.Erstellungsprotokoll;
import de.fourteen.notizen.domain.ErstellungsprotokollId;
import de.fourteen.notizen.domain.ErstellungsprotokollRepository;
import de.fourteen.notizen.domain.ProtokollierteNotizen;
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
