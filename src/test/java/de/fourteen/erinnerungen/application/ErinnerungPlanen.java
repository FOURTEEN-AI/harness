package de.fourteen.erinnerungen.application;

import de.fourteen.erinnerungen.domain.DomainEvents;
import de.fourteen.erinnerungen.domain.Erinnerung;
import de.fourteen.erinnerungen.domain.ErinnerungRepository;
import de.fourteen.erinnerungen.domain.NotizId;
import de.fourteen.erinnerungen.domain.Zeitpunkt;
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
        erinnerungen.add(
                Erinnerung.Erinnerung_planen(notiz, zeitpunkt, erinnerungen.nextId(), ereignisse));
    }
}
