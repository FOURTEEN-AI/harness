package de.fourteen.erinnerungen.domain;

import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.Service;

@Service
public class Erinnerungsverwerfung {

    private final ErinnerungRepository erinnerungen;
    private final DomainEvents ereignisse;

    public Erinnerungsverwerfung(ErinnerungRepository erinnerungen, DomainEvents ereignisse) {
        this.erinnerungen = erinnerungen;
        this.ereignisse = ereignisse;
    }

    @CommandHandler
    public void Erinnerungen_verwerfen(NotizId notiz) {
        for (Erinnerung erinnerung : erinnerungen.removeOf(notiz)) {
            ereignisse.publish(new Erinnerung_verworfen(erinnerung.id()));
        }
    }
}
