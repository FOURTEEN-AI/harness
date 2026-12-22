package de.fourteen.notes.notizen.invariants;

import de.fourteen.notes.notizen.domain.Erstellungsprotokoll;
import de.fourteen.notes.notizen.domain.ErstellungsprotokollId;
import de.fourteen.notes.notizen.domain.ErstellungsprotokollRepository;
import de.fourteen.notes.notizen.domain.ProtokollierteNotizen;
import java.util.Set;

/** Like the database: a change of the aggregate that nobody saves is lost. */
public class InMemoryErstellungsprotokollRepository implements ErstellungsprotokollRepository {

    private Erstellungsprotokoll creationRecord =
            new Erstellungsprotokoll(
                    new ErstellungsprotokollId(1), new ProtokollierteNotizen(Set.of()));

    @Override
    public Erstellungsprotokoll current() {
        return new Erstellungsprotokoll(
                creationRecord.id(),
                new ProtokollierteNotizen(Set.copyOf(creationRecord.erstellteNotizen())));
    }

    @Override
    public void save(Erstellungsprotokoll creationRecord) {
        this.creationRecord = creationRecord;
    }
}
