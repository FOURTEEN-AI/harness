package de.fourteen.notes.erinnerungen.domain;

import de.fourteen.notes.erinnerungen.events.Erinnerung_verworfen;
import java.util.List;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.Service;

@Service
public class Erinnerungsverwerfung {

    private final ErinnerungRepository erinnerungen;

    public Erinnerungsverwerfung(ErinnerungRepository erinnerungen) {
        this.erinnerungen = erinnerungen;
    }

    @CommandHandler
    public List<Erinnerung_verworfen> Erinnerungen_verwerfen(NotizId notiz) {
        return erinnerungen.removeOf(notiz).stream()
                .map(erinnerung -> new Erinnerung_verworfen(erinnerung.id().value()))
                .toList();
    }
}
