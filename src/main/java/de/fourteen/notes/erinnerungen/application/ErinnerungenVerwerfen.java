package de.fourteen.notes.erinnerungen.application;

import de.fourteen.notes.erinnerungen.domain.Erinnerungsverwerfung;
import de.fourteen.notes.erinnerungen.domain.NotizId;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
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
