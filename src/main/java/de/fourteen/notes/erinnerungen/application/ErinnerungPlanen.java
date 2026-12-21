package de.fourteen.notes.erinnerungen.application;

import de.fourteen.notes.erinnerungen.domain.Erinnerung;
import de.fourteen.notes.erinnerungen.domain.ErinnerungRepository;
import de.fourteen.notes.erinnerungen.domain.Erinnerungsziel;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ErinnerungPlanen {

    private final ErinnerungRepository erinnerungen;
    private final DomainEvents ereignisse;

    public ErinnerungPlanen(ErinnerungRepository erinnerungen, DomainEvents ereignisse) {
        this.erinnerungen = erinnerungen;
        this.ereignisse = ereignisse;
    }

    @CommandHandler
    public void Erinnerung_planen(Erinnerungsziel ziel) {
        Erinnerung.Entscheidung entscheidung =
                Erinnerung.Erinnerung_planen(ziel, erinnerungen.nextId());
        erinnerungen.add(entscheidung.erinnerung());
        ereignisse.publish(entscheidung.ereignis());
    }
}
