package de.fourteen.fixture.leistungsantrag.domain;

import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.Service;

@Service
public class Prüfung {

    private final AntragRepository anträge;
    private final DomainEvents ereignisse;

    public Prüfung(AntragRepository anträge, DomainEvents ereignisse) {
        this.anträge = anträge;
        this.ereignisse = ereignisse;
    }

    @CommandHandler
    public void Antrag_prüfen(Antragsnummer antragsnummer) {
        anträge.speichere(anträge.finde(antragsnummer));
        ereignisse.publish(new Antrag_geprüft(antragsnummer));
    }
}
