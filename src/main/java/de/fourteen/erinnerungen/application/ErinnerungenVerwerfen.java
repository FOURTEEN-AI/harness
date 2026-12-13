package de.fourteen.erinnerungen.application;

import de.fourteen.erinnerungen.domain.Erinnerungsverwerfung;
import de.fourteen.erinnerungen.domain.NotizId;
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
