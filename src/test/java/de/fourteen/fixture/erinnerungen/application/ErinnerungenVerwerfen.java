package de.fourteen.fixture.erinnerungen.application;

import de.fourteen.fixture.erinnerungen.domain.Erinnerungsverwerfung;
import de.fourteen.fixture.erinnerungen.domain.NotizId;
import org.jmolecules.architecture.cqrs.CommandHandler;

public class ErinnerungenVerwerfen {

    private final Erinnerungsverwerfung verwerfung;

    public ErinnerungenVerwerfen(Erinnerungsverwerfung verwerfung) {
        this.verwerfung = verwerfung;
    }

    @CommandHandler
    public void Erinnerungen_verwerfen(NotizId notiz) {
        verwerfung.Erinnerungen_verwerfen(notiz);
    }
}
