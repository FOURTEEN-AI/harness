package de.fourteen.fixture.erinnerungen.application;

import de.fourteen.fixture.erinnerungen.domain.Erinnerung;
import de.fourteen.fixture.erinnerungen.domain.ErinnerungRepository;
import de.fourteen.fixture.erinnerungen.domain.NotizId;
import de.fourteen.fixture.erinnerungen.domain.Zeitpunkt;
import org.jmolecules.architecture.cqrs.CommandHandler;

public class ErinnerungPlanen {

    private final ErinnerungRepository erinnerungen;
    private final DomainEvents ereignisse;

    public ErinnerungPlanen(ErinnerungRepository erinnerungen, DomainEvents ereignisse) {
        this.erinnerungen = erinnerungen;
        this.ereignisse = ereignisse;
    }

    @CommandHandler
    public void Erinnerung_planen(NotizId notiz, Zeitpunkt zeitpunkt) {
        Erinnerung.Entscheidung entscheidung =
                Erinnerung.Erinnerung_planen(notiz, zeitpunkt, erinnerungen.nextId());
        erinnerungen.add(entscheidung.erinnerung());
        ereignisse.publish(entscheidung.ereignis());
    }
}
