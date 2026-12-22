package de.fourteen.notes.erinnerungen.invariants;

import de.fourteen.notes.erinnerungen.domain.Erinnerung;
import de.fourteen.notes.erinnerungen.domain.ErinnerungId;
import de.fourteen.notes.erinnerungen.domain.ErinnerungRepository;
import de.fourteen.notes.erinnerungen.domain.NotizId;
import java.util.ArrayList;
import java.util.List;

public class InMemoryErinnerungRepository implements ErinnerungRepository {

    final List<Erinnerung> erinnerungen = new ArrayList<>();
    private long nextId = 1;

    public List<Erinnerung> erinnerungen() {
        return erinnerungen;
    }

    @Override
    public ErinnerungId nextId() {
        return new ErinnerungId(nextId++);
    }

    @Override
    public void add(Erinnerung erinnerung) {
        erinnerungen.add(erinnerung);
    }

    @Override
    public List<Erinnerung> removeOf(NotizId notiz) {
        List<Erinnerung> removed =
                erinnerungen.stream().filter(e -> e.ziel().notiz().equals(notiz)).toList();
        erinnerungen.removeAll(removed);
        return removed;
    }
}
