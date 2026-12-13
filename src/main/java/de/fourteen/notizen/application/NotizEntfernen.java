package de.fourteen.notizen.application;

import de.fourteen.notizen.domain.NotizId;
import de.fourteen.notizen.domain.Notizentfernung;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class NotizEntfernen {

    private final Notizentfernung removal;

    public NotizEntfernen(Notizentfernung removal) {
        this.removal = removal;
    }

    @CommandHandler
    public void Notiz_entfernen(NotizId id) {
        removal.Notiz_entfernen(id);
    }
}
