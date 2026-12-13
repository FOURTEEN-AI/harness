package de.fourteen.fixture.erinnerungen.application;

import de.fourteen.fixture.erinnerungen.domain.Erinnerungsverwerfung;
import de.fourteen.fixture.erinnerungen.domain.NotizId;
import org.jmolecules.architecture.cqrs.CommandHandler;

public class ErinnerungenVerwerfen {

    private final Erinnerungsverwerfung verwerfung;
    private final DomainEvents ereignisse;

    public ErinnerungenVerwerfen(Erinnerungsverwerfung verwerfung, DomainEvents ereignisse) {
        this.verwerfung = verwerfung;
        this.ereignisse = ereignisse;
    }

    @CommandHandler
    public void Erinnerungen_verwerfen(NotizId notiz) {
        verwerfung.Erinnerungen_verwerfen(notiz).forEach(ereignisse::publish);
    }
}
